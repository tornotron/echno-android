package org.echno.feature.roles.ui.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.ui.Stat
import org.echno.core.ui.after
import org.echno.feature.roles.data.RoleLoader
import org.echno.feature.roles.data.RolesRepository
import org.echno.feature.roles.domain.ACCESS_AREA
import org.echno.feature.roles.domain.Grant
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.PermissionSection
import org.echno.feature.roles.domain.RoleDetails
import org.echno.feature.roles.domain.RoleDirectory
import org.echno.feature.roles.domain.withViews

/**
 * What the form works from. [sections] are the permissions it offers; [grantableRoles] those its holders
 * could be let assign. The three flags say which parts of the role the user may change.
 */
data class RoleFormContext(
    val directory: RoleDirectory,
    val sections: List<PermissionSection>,
    val grantableRoles: List<OrgRole>,
    val canEditDetails: Boolean,
    val canEditGrants: Boolean,
    val canEditGrantableRoles: Boolean
)

data class RoleDraft(
    val name: String = "",
    val description: String = "",
    val grants: Set<Grant> = emptySet(),
    val grantableRoleIds: Set<String> = emptySet()
)

enum class RoleNameError { Required, NeedsLetter, Taken }

/**
 * [saved] is the role as the server has it, null until a new one has been made; [draft] is what the form
 * shows. [changedElsewhere] when someone else changed the role since it was loaded, so nothing was saved.
 */
data class RoleFormUiState(
    val creating: Boolean,
    val context: Stat<RoleFormContext> = Stat.Loading,
    val saved: OrgRole? = null,
    val draft: RoleDraft = RoleDraft(),
    val nameError: RoleNameError? = null,
    val saving: Boolean = false,
    val saveError: AppError? = null,
    val changedElsewhere: Boolean = false,
    val done: Boolean = false
) {
    val hasChanges: Boolean get() = draft != (saved?.toDraft() ?: RoleDraft())
}

internal fun OrgRole.toDraft() = RoleDraft(name, details.description.orEmpty(), grants, grantableRoleIds)

/**
 * The form for a new role ([roleId] null) or an existing one. The backend takes a role's name, permissions
 * and assignable roles in separate requests, so a save can stop part of the way: what went through is kept
 * as [RoleFormUiState.saved], and saving again sends only the rest.
 */
@HiltViewModel(assistedFactory = RoleFormViewModel.Factory::class)
class RoleFormViewModel @AssistedInject constructor(
    @Assisted roleId: String?,
    private val repository: RolesRepository,
    private val loader: RoleLoader
) : ViewModel() {
    /** The role being changed: null for a new one, until it has been made. */
    private var roleId: String? = roleId

    private val _uiState = MutableStateFlow(RoleFormUiState(creating = roleId == null))
    val uiState: StateFlow<RoleFormUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    /** Starts over from what the server has: after a failed load, or to take in someone else's changes. */
    fun reload() {
        _uiState.value = RoleFormUiState(creating = roleId == null)
        load()
    }

    fun setName(name: String) = edit { it.copy(draft = it.draft.copy(name = name.take(NAME_MAX)), nameError = null) }

    fun setDescription(description: String) = edit { it.copy(draft = it.draft.copy(description = description.take(DESCRIPTION_MAX))) }

    fun setGrants(grants: Set<Grant>) = edit { it.copy(draft = it.draft.copy(grants = grants)) }

    fun setGrantable(roleId: String, grantable: Boolean) = edit {
        val ids = it.draft.grantableRoleIds
        it.copy(draft = it.draft.copy(grantableRoleIds = if (grantable) ids + roleId else ids - roleId))
    }

    fun dismissChangedElsewhere() = _uiState.update { it.copy(changedElsewhere = false) }

    fun save() {
        val state = _uiState.value
        val context = (state.context as? Stat.Ready)?.value ?: return
        if (state.saving || state.done) return
        val nameError = if (context.canEditDetails) nameError(state, context.directory) else null
        if (nameError != null) {
            _uiState.update { it.copy(nameError = nameError) }
            return
        }
        _uiState.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            val outcome = send(state.saved, state.draft, context)
            _uiState.update {
                when (outcome) {
                    Outcome.Done -> it.copy(saving = false, done = true)
                    Outcome.ChangedElsewhere -> it.copy(saving = false, changedElsewhere = true)
                    Outcome.NameTaken -> it.copy(saving = false, nameError = RoleNameError.Taken)
                    is Outcome.Failed -> it.copy(saving = false, saveError = outcome.error)
                }
            }
        }
    }

    private fun edit(change: (RoleFormUiState) -> RoleFormUiState) =
        _uiState.update { if (it.saving) it else change(it).copy(saveError = null) }

    private fun nameError(state: RoleFormUiState, directory: RoleDirectory): RoleNameError? {
        val name = state.draft.name.trim()
        return when {
            name.isEmpty() -> RoleNameError.Required
            // The backend makes the role's permanent id from these.
            name.none { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' } -> RoleNameError.NeedsLetter
            directory.roles.any { it.id != state.saved?.id && it.name.equals(name, ignoreCase = true) } -> RoleNameError.Taken
            else -> null
        }
    }

    private suspend fun send(saved: OrgRole?, draft: RoleDraft, context: RoleFormContext): Outcome {
        val details = RoleDetails(draft.name.trim(), saved?.details?.subtitle, draft.description.trim().ifEmpty { null })
        var role = saved
        if (role == null) {
            role =
                when (val created = repository.createRole(details)) {
                    is ApiResult.Success -> newRole(created.data, details).also { roleId = it.id }
                    is ApiResult.Failure -> return created.error.whileNaming()
                }
            keep(role)
        } else {
            // Saving replaces whole sets, so another admin's change made meanwhile would be lost without this.
            when (val latest = repository.getRole(role.id)) {
                is ApiResult.Success -> if (!latest.data.sameSettingsAs(role)) return Outcome.ChangedElsewhere
                is ApiResult.Failure -> return Outcome.Failed(latest.error)
            }
            if (context.canEditDetails && details != role.details) {
                val result = repository.updateRole(role.id, details)
                if (result is ApiResult.Failure) return result.error.whileNaming()
                role = role.copy(details = details)
                keep(role)
            }
        }
        if (context.canEditGrants && draft.grants != role.grants) {
            val grants = draft.grants.withViews()
            val result = repository.replaceGrants(role.id, grants)
            if (result is ApiResult.Failure) return Outcome.Failed(result.error)
            role = role.copy(grants = grants)
            keep(role)
        }
        if (context.canEditGrantableRoles && draft.grantableRoleIds != role.grantableRoleIds) {
            val result = repository.replaceGrantableRoles(role.id, draft.grantableRoleIds)
            if (result is ApiResult.Failure) return Outcome.Failed(result.error)
            keep(role.copy(grantableRoleIds = draft.grantableRoleIds))
        }
        return Outcome.Done
    }

    /** Remembers what the server now has, so a save that stops later isn't sent again from the start. */
    private fun keep(role: OrgRole) = _uiState.update { it.copy(saved = role) }

    private fun AppError.whileNaming(): Outcome = if (this is AppError.Conflict && !retryable) Outcome.NameTaken else Outcome.Failed(this)

    private fun load() {
        job?.cancel()
        job =
            viewModelScope.launch {
                val loaded = fetch()
                _uiState.update { state ->
                    val role = (loaded as? ApiResult.Success)?.data?.directory?.role(roleId.orEmpty())
                    state.copy(
                        context = state.context.after(loaded, keep = false),
                        saved = role,
                        draft = role?.toDraft() ?: RoleDraft()
                    )
                }
            }
    }

    private suspend fun fetch(): ApiResult<RoleFormContext> = coroutineScope {
        val sectionsCall = async { repository.getPermissionSections() }
        when (val directory = loader.directory()) {
            is ApiResult.Success ->
                when (val sections = sectionsCall.await()) {
                    is ApiResult.Success -> contextFrom(directory.data, sections.data)
                    is ApiResult.Failure -> sections
                }
            is ApiResult.Failure -> {
                sectionsCall.cancel()
                directory
            }
        }
    }

    private fun contextFrom(directory: RoleDirectory, sections: List<PermissionSection>): ApiResult<RoleFormContext> {
        val id = roleId
        val creating = id == null
        val role = id?.let { directory.role(it) ?: return ApiResult.Failure(AppError.NotFound(null)) }
        val allowed = if (role != null) directory.canEdit(role) else directory.access.canEditRoles
        if (!allowed) return ApiResult.Failure(AppError.Forbidden(null))
        return ApiResult.Success(
            RoleFormContext(
                directory = directory,
                // Nobody may give everyone access to this screen, so the baseline role isn't offered it.
                sections = if (role?.baseline == true) sections.withoutArea(ACCESS_AREA) else sections,
                // A role the user can't assign shows only if this one's holders already can.
                grantableRoles = directory.roles.filter { directory.canAssign(it) || it.id in role?.grantableRoleIds.orEmpty() },
                canEditDetails = creating || (role != null && directory.canEditDetails(role)),
                canEditGrants = creating || (role != null && directory.canEditGrants(role)),
                canEditGrantableRoles = creating || (role != null && directory.canEditGrantableRoles(role))
            )
        )
    }

    private fun List<PermissionSection>.withoutArea(id: String): List<PermissionSection> =
        map { section -> section.copy(areas = section.areas.filterNot { it.id == id }) }.filter { it.areas.isNotEmpty() }

    private fun newRole(id: String, details: RoleDetails) = OrgRole(
        id = id,
        details = details,
        system = false,
        baseline = false,
        carriedOver = false,
        organizationWideOnly = false,
        grants = emptySet(),
        assignments = emptyList(),
        grantableRoleIds = emptySet()
    )

    /** Who holds the role is changed elsewhere and doesn't matter to this form. */
    private fun OrgRole.sameSettingsAs(other: OrgRole): Boolean = details == other.details &&
        grants == other.grants &&
        grantableRoleIds == other.grantableRoleIds &&
        hasUnreadableGrants == other.hasUnreadableGrants

    private sealed interface Outcome {
        data object Done : Outcome

        data object ChangedElsewhere : Outcome

        data object NameTaken : Outcome

        data class Failed(val error: AppError) : Outcome
    }

    @AssistedFactory
    interface Factory {
        fun create(roleId: String?): RoleFormViewModel
    }

    companion object {
        /** The backend's limits. */
        const val NAME_MAX = 120
        const val DESCRIPTION_MAX = 2000
    }
}
