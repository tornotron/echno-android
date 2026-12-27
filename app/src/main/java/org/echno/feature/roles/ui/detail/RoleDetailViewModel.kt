package org.echno.feature.roles.ui.detail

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
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.PermissionSection
import org.echno.feature.roles.domain.ProjectName
import org.echno.feature.roles.domain.RoleDirectory

/** A person holding the role, and the projects they hold it on; none when it is across the organization. */
data class RoleHolder(val user: AccessUser, val acrossOrganization: Boolean, val projectIds: List<Long>)

data class RoleView(
    val directory: RoleDirectory,
    val role: OrgRole,
    val sections: List<PermissionSection>,
    val holders: List<RoleHolder>,
    /** Null when projects couldn't be read. */
    val projects: List<ProjectName>?
)

/** [deleting] while the role is being deleted, [deleteError] when it couldn't be, [deleted] once it is. */
data class RoleDetailUiState(
    val content: Stat<RoleView> = Stat.Loading,
    val deleting: Boolean = false,
    val deleteError: AppError? = null,
    val deleted: Boolean = false
)

/** One role: what it allows and who holds it. Reloads quietly when the screen returns from editing it. */
@HiltViewModel(assistedFactory = RoleDetailViewModel.Factory::class)
class RoleDetailViewModel @AssistedInject constructor(
    @Assisted private val roleId: String,
    private val repository: RolesRepository,
    private val loader: RoleLoader
) : ViewModel() {
    private val _uiState = MutableStateFlow(RoleDetailUiState())
    val uiState: StateFlow<RoleDetailUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        load(keep = false)
    }

    fun retry() {
        _uiState.update { it.copy(content = Stat.Loading) }
        load(keep = false)
    }

    /** The screen came into view: reload what it already shows. */
    fun onShown() {
        val state = _uiState.value
        if (job?.isActive != true && state.content is Stat.Ready && !state.deleting && !state.deleted) load(keep = true)
    }

    fun delete() {
        if (_uiState.value.deleting) return
        job?.cancel()
        _uiState.update { it.copy(deleting = true, deleteError = null) }
        viewModelScope.launch {
            val result = repository.deleteRole(roleId)
            _uiState.update {
                when (result) {
                    is ApiResult.Success -> it.copy(deleting = false, deleted = true)
                    is ApiResult.Failure -> it.copy(deleting = false, deleteError = result.error)
                }
            }
        }
    }

    private fun load(keep: Boolean) {
        job?.cancel()
        job =
            viewModelScope.launch {
                val result = fetch()
                _uiState.update { it.copy(content = it.content.after(result, keep)) }
            }
    }

    private suspend fun fetch(): ApiResult<RoleView> = coroutineScope {
        val sectionsCall = async { repository.getPermissionSections() }
        val usersCall = async { repository.getUsers() }
        val projectsCall = async { loader.projects() }
        val directory = loader.directory()
        val sections = sectionsCall.await()
        val users = usersCall.await()
        val projects = projectsCall.await()
        when (directory) {
            is ApiResult.Failure -> directory
            is ApiResult.Success ->
                when (sections) {
                    is ApiResult.Failure -> sections
                    is ApiResult.Success -> users.map { viewOf(directory.data, sections.data, it, projects) }.orNotFound()
                }
        }
    }

    /** Null when the organization has no such role any more. */
    private fun viewOf(
        directory: RoleDirectory,
        sections: List<PermissionSection>,
        users: List<AccessUser>,
        projects: List<ProjectName>?
    ): RoleView? = directory.role(roleId)?.let { RoleView(directory, it, sections, holdersOf(it, users), projects) }

    private fun ApiResult<RoleView?>.orNotFound(): ApiResult<RoleView> = when (this) {
        is ApiResult.Failure -> this
        is ApiResult.Success -> data?.let { ApiResult.Success(it) } ?: ApiResult.Failure(AppError.NotFound(null))
    }

    private fun holdersOf(role: OrgRole, users: List<AccessUser>): List<RoleHolder> {
        val held = role.assignments.groupBy({ it.employeeId }, { it.projectId })
        return users.mapNotNull { user ->
            held[user.employeeId]?.let { RoleHolder(user, acrossOrganization = null in it, projectIds = it.filterNotNull()) }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(roleId: String): RoleDetailViewModel
    }
}
