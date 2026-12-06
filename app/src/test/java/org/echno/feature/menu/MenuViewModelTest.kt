package org.echno.feature.menu

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.session.SelectedOrganization
import org.echno.core.testing.MainDispatcherRule
import org.echno.feature.menu.ui.MenuUiState
import org.echno.feature.menu.ui.MenuViewModel
import org.echno.feature.profile.FakeProfileRepository
import org.echno.feature.profile.asha
import org.echno.feature.project.FakeProjectRepository
import org.echno.feature.project.domain.ProjectPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MenuViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val profiles = FakeProfileRepository()
    private val projects = FakeProjectRepository()
    private val selectedOrganization = SelectedOrganization().apply { select(5) }

    @Test
    fun `loads the profile and the organization's project count`() = runTest {
        projects.pages[0] = ApiResult.Success(ProjectPage(emptyList(), isLast = false, totalCount = 12))

        val viewModel = MenuViewModel(profiles, projects, selectedOrganization)
        advanceUntilIdle()

        assertEquals(listOf<Long?>(5), profiles.requests)
        assertEquals(listOf(0), projects.requests)
        assertEquals(MenuUiState(profile = asha, projectCount = 12), viewModel.uiState.value)
    }

    @Test
    fun `what fails to load stays unknown, and the rest still shows`() = runTest {
        profiles.result = ApiResult.Failure(AppError.Network)
        projects.pages[0] = ApiResult.Success(ProjectPage(emptyList(), isLast = true, totalCount = 3))

        val viewModel = MenuViewModel(profiles, projects, selectedOrganization)
        advanceUntilIdle()

        assertEquals(MenuUiState(profile = null, projectCount = 3), viewModel.uiState.value)
    }
}
