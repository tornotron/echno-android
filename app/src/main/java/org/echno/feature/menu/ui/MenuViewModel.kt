package org.echno.feature.menu.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.session.SelectedOrganization
import org.echno.feature.profile.data.ProfileRepository
import org.echno.feature.profile.domain.Profile
import org.echno.feature.project.data.ProjectRepository

/**
 * What the menu's two cards show about you and your organization. Each is null until it loads, and
 * stays null if it can't: the cards then show their plain labels, and the screen each card opens
 * says what went wrong.
 */
data class MenuUiState(val profile: Profile? = null, val projectCount: Long? = null)

/**
 * Loads who you are and how many projects your organization has, once. Leaving the Menu section pops
 * it, so a new ViewModel loads afresh when you come back.
 */
@HiltViewModel
class MenuViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val projectRepository: ProjectRepository,
    private val selectedOrganization: SelectedOrganization
) : ViewModel() {
    private val _uiState = MutableStateFlow(MenuUiState())
    val uiState: StateFlow<MenuUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val result = profileRepository.getMyProfile(selectedOrganization.id.value)
            if (result is ApiResult.Success) _uiState.update { it.copy(profile = result.data) }
        }
        viewModelScope.launch {
            // One project is enough: the page carries the total.
            val result = projectRepository.getProjects(page = 0, pageSize = 1)
            if (result is ApiResult.Success) _uiState.update { it.copy(projectCount = result.data.totalCount) }
        }
    }
}
