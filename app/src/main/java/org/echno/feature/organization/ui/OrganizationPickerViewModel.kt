package org.echno.feature.organization.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.echno.core.auth.SessionManager
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.organization.data.OrganizationRepository
import org.echno.feature.organization.domain.Organization

sealed interface OrganizationPickerUiState {
    data object Loading : OrganizationPickerUiState

    data class Error(val error: AppError) : OrganizationPickerUiState

    /** Empty: signed in, but not in an organization: just registered, or no invitation accepted with this address. */
    data class Loaded(val organizations: List<Organization>) : OrganizationPickerUiState
}

@HiltViewModel
class OrganizationPickerViewModel @Inject constructor(
    private val repository: OrganizationRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val _uiState = MutableStateFlow<OrganizationPickerUiState>(OrganizationPickerUiState.Loading)
    val uiState: StateFlow<OrganizationPickerUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() {
        _uiState.value = OrganizationPickerUiState.Loading
        load()
    }

    /** Navigation follows the session: once an organization is selected, the project list replaces this screen. */
    fun select(organizationId: Long) {
        viewModelScope.launch { sessionManager.selectOrganization(organizationId) }
    }

    fun signOut() {
        viewModelScope.launch { sessionManager.signOut() }
    }

    private fun load() {
        viewModelScope.launch {
            val memberOf = sessionManager.memberOrganizationIds()
            when (val result = repository.getMyOrganizations(memberOf)) {
                is ApiResult.Success -> {
                    val organizations = result.data
                    // Nothing to choose between: go straight in, still showing progress. An inactive
                    // one is listed instead, disabled, as it would be among several.
                    if (organizations.size == 1 && organizations.single().isActive) {
                        sessionManager.selectOrganization(organizations.single().id)
                    } else {
                        // Joined one just now: get a token that lists it, which is what Switch Organization goes by
                        // until the server has answered. Failing that, the next refresh brings it.
                        if (organizations.size > 1 && organizations.any { it.id !in memberOf }) sessionManager.refreshMemberships()
                        _uiState.value = OrganizationPickerUiState.Loaded(organizations)
                    }
                }
                is ApiResult.Failure -> _uiState.value = OrganizationPickerUiState.Error(result.error)
            }
        }
    }
}
