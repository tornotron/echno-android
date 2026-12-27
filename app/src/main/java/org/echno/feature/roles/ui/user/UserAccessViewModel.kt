package org.echno.feature.roles.ui.user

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
import org.echno.core.network.map
import org.echno.core.ui.Stat
import org.echno.core.ui.after
import org.echno.feature.roles.data.RoleLoader
import org.echno.feature.roles.data.RolesRepository
import org.echno.feature.roles.domain.AccessUser
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.ProjectName
import org.echno.feature.roles.domain.RoleDirectory

data class UserAccessView(
    val directory: RoleDirectory,
    val user: AccessUser,
    /** Null when projects couldn't be read. */
    val projects: List<ProjectName>?
) {
    val isSelf: Boolean get() = user.employeeId == directory.access.employeeId

    /** Nobody changes their own roles. */
    val canEdit: Boolean get() = directory.access.canEditRoles && !isSelf

    /** The roles the user may give this person. */
    val assignableRoles: List<OrgRole> get() = if (canEdit) directory.roles.filter(directory::canAssign) else emptyList()

    /** A role that has since gone, or that the user may not assign, stays as it is. */
    fun canRemove(held: HeldRole): Boolean = canEdit && directory.role(held.roleId)?.let(directory::canAssign) == true
}

/** [roles] is what the screen shows, sent when saved. [changedElsewhere] as on the role form. */
data class UserAccessUiState(
    val content: Stat<UserAccessView> = Stat.Loading,
    val roles: List<HeldRole> = emptyList(),
    val saving: Boolean = false,
    val saveError: AppError? = null,
    val changedElsewhere: Boolean = false,
    val done: Boolean = false
) {
    val hasChanges: Boolean get() = (content as? Stat.Ready)?.value?.let { it.user.roles.toSet() != roles.toSet() } == true
}

/** One person's roles, changed on screen and sent together: the backend replaces the whole set. */
@HiltViewModel(assistedFactory = UserAccessViewModel.Factory::class)
class UserAccessViewModel @AssistedInject constructor(
    @Assisted private val employeeId: Long,
    private val repository: RolesRepository,
    private val loader: RoleLoader
) : ViewModel() {
    private val _uiState = MutableStateFlow(UserAccessUiState())
    val uiState: StateFlow<UserAccessUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    /** Starts over from what the server has. */
    fun reload() {
        _uiState.value = UserAccessUiState()
        load()
    }

    /** Gives a role on one project or, with none, across the organization. Giving it twice changes nothing. */
    fun add(roleId: String, projectId: Long?) = edit { it.copy(roles = (it.roles + HeldRole(roleId, projectId)).distinct()) }

    fun remove(held: HeldRole) = edit { it.copy(roles = it.roles - held) }

    fun dismissChangedElsewhere() = _uiState.update { it.copy(changedElsewhere = false) }

    fun save() {
        val state = _uiState.value
        val view = (state.content as? Stat.Ready)?.value ?: return
        if (state.saving || state.done || !state.hasChanges) return
        _uiState.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            // Saving replaces the whole set, so another admin's change made meanwhile would be lost without this.
            val latest = repository.getUser(employeeId)
            if (latest is ApiResult.Success && latest.data.roles.toSet() != view.user.roles.toSet()) {
                _uiState.update { it.copy(saving = false, changedElsewhere = true) }
                return@launch
            }
            val result = if (latest is ApiResult.Failure) latest else repository.replaceUserRoles(employeeId, state.roles)
            _uiState.update {
                when (result) {
                    is ApiResult.Failure -> it.copy(saving = false, saveError = result.error)
                    is ApiResult.Success -> it.copy(saving = false, done = true)
                }
            }
        }
    }

    private fun edit(change: (UserAccessUiState) -> UserAccessUiState) =
        _uiState.update { if (it.saving) it else change(it).copy(saveError = null) }

    private fun load() {
        job?.cancel()
        job =
            viewModelScope.launch {
                val result = fetch()
                _uiState.update {
                    it.copy(
                        content = it.content.after(result, keep = false),
                        roles = (result as? ApiResult.Success)?.data?.user?.roles.orEmpty()
                    )
                }
            }
    }

    private suspend fun fetch(): ApiResult<UserAccessView> = coroutineScope {
        val userCall = async { repository.getUser(employeeId) }
        val projectsCall = async { loader.projects() }
        when (val directory = loader.directory()) {
            is ApiResult.Success -> {
                val projects = projectsCall.await()
                userCall.await().map { UserAccessView(directory.data, it, projects) }
            }
            is ApiResult.Failure -> {
                userCall.cancel()
                projectsCall.cancel()
                directory
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(employeeId: Long): UserAccessViewModel
    }
}
