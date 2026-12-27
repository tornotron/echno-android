package org.echno.feature.roles.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.map
import org.echno.core.ui.Stat
import org.echno.core.ui.after
import org.echno.feature.roles.data.RoleLoader
import org.echno.feature.roles.data.RolesRepository
import org.echno.feature.roles.domain.AccessUser
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.RoleDirectory

enum class RolesTab { Roles, Users }

/** The organization's roles and people, loaded together: each names the other. */
data class RolesOverview(val directory: RoleDirectory, val users: List<AccessUser>)

/** [query] narrows the tab in view. [refreshing] during a pull to refresh. */
data class RolesUiState(
    val tab: RolesTab = RolesTab.Roles,
    val query: String = "",
    val content: Stat<RolesOverview> = Stat.Loading,
    val refreshing: Boolean = false
) {
    val canCreate: Boolean get() = (content as? Stat.Ready)?.value?.directory?.access?.canEditRoles == true
}

/** Roles whose name, subtitle or description has every word of [query]. */
fun List<OrgRole>.matching(query: String): List<OrgRole> =
    filter { hasAllWords(query, it.name, it.details.subtitle, it.details.description) }

/** People whose name, email, job or one of whose roles has every word of [query]. */
fun RolesOverview.usersMatching(query: String): List<AccessUser> = users.filter { user ->
    val roleNames = user.roles.map { directory.role(it.roleId)?.name }
    hasAllWords(query, user.name, user.email, user.designation, *roleNames.toTypedArray())
}

private fun hasAllWords(query: String, vararg texts: String?): Boolean {
    val text = texts.filterNotNull().joinToString(" ")
    return query.split(' ').filter { it.isNotBlank() }.all { text.contains(it, ignoreCase = true) }
}

/**
 * Roles & Permissions: the roles and who holds them. The backend sends both whole, so searching happens
 * here. The screen stays on the back stack under a role or a person being changed, so it reloads quietly
 * each time it comes back into view.
 */
@HiltViewModel
class RolesViewModel @Inject constructor(private val repository: RolesRepository, private val loader: RoleLoader) : ViewModel() {
    private val _uiState = MutableStateFlow(RolesUiState())
    val uiState: StateFlow<RolesUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        load(keep = false)
    }

    /** The search is for one tab, so changing tab clears it. */
    fun selectTab(tab: RolesTab) {
        if (tab != _uiState.value.tab) _uiState.update { it.copy(tab = tab, query = "") }
    }

    fun setQuery(query: String) = _uiState.update { it.copy(query = query) }

    fun retry() {
        _uiState.update { it.copy(content = Stat.Loading) }
        load(keep = false)
    }

    fun refresh() {
        _uiState.update { it.copy(refreshing = true) }
        load(keep = true)
    }

    /** The screen came into view: reload what it already shows. */
    fun onShown() {
        if (job?.isActive != true && _uiState.value.content is Stat.Ready) load(keep = true)
    }

    private fun load(keep: Boolean) {
        job?.cancel()
        job =
            viewModelScope.launch {
                val result = fetch()
                _uiState.update { it.copy(content = it.content.after(result, keep), refreshing = false) }
            }
    }

    private suspend fun fetch(): ApiResult<RolesOverview> = coroutineScope {
        val users = async { repository.getUsers() }
        when (val directory = loader.directory()) {
            is ApiResult.Success -> users.await().map { RolesOverview(directory.data, it) }
            is ApiResult.Failure -> {
                users.cancel()
                directory
            }
        }
    }
}
