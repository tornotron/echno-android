package org.echno.feature.project

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.AccountActions
import org.echno.core.ui.LayoutWidth
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectStatus
import org.echno.feature.project.domain.ProjectType
import org.echno.feature.project.ui.ProjectListContent
import org.echno.feature.project.ui.ProjectListUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProjectListContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var retries = 0
    private var loadMores = 0
    private var refreshes = 0
    private var profileOpens = 0
    private val openedProjects = mutableListOf<Long>()

    private val tower =
        Project(
            id = 42,
            name = "Tower B, Riverside Residences",
            status = ProjectStatus.OnHold,
            type = ProjectType.MixedUse,
            city = "Chennai",
            state = "Tamil Nadu",
            progress = 35,
            startDate = LocalDate.of(2026, 9, 1),
            endDate = null
        )

    private val account = AccountActions.None.copy(onOpenProfile = { profileOpens++ })

    // The layout is pinned, so the tests behave the same on a phone and a tablet emulator.
    private fun show(state: ProjectListUiState, layoutWidth: LayoutWidth = LayoutWidth.Compact) {
        composeRule.setContent {
            EchnoTheme {
                ProjectListContent(
                    uiState = state,
                    onRetry = { retries++ },
                    onLoadMore = { loadMores++ },
                    onRefresh = { refreshes++ },
                    onOpenProject = { openedProjects += it },
                    account = account,
                    layoutWidth = layoutWidth
                )
            }
        }
    }

    @Test
    fun loaded_showsEachProjectsDetails() {
        show(ProjectListUiState.Loaded(listOf(tower), canLoadMore = false))

        composeRule.onNodeWithText("Tower B, Riverside Residences").assertIsDisplayed()
        composeRule.onNodeWithText("Mixed Use · Chennai, Tamil Nadu").assertIsDisplayed()
        composeRule.onNodeWithText("On Hold").assertIsDisplayed()
        composeRule.onNodeWithText("35%").assertIsDisplayed()
        composeRule.onNodeWithText("From", substring = true).assertIsDisplayed()
        assertEquals(0, loadMores)
    }

    @Test
    fun tappingAProject_opensIt() {
        show(ProjectListUiState.Loaded(listOf(tower), canLoadMore = false))

        composeRule.onNodeWithText("Tower B, Riverside Residences").performClick()

        assertEquals(listOf(42L), openedProjects)
    }

    @Test
    fun nearTheEnd_asksForTheNextPage() {
        show(ProjectListUiState.Loaded(listOf(tower), canLoadMore = true))

        composeRule.waitForIdle()

        assertEquals(1, loadMores)
    }

    @Test
    fun aFailedPage_keepsTheList_andOffersRetry() {
        show(ProjectListUiState.Loaded(listOf(tower), canLoadMore = true, loadMoreError = AppError.Network))

        composeRule.onNodeWithText("Tower B, Riverside Residences").assertIsDisplayed()
        composeRule.onNodeWithText("Couldn't load more projects.", substring = true).assertIsDisplayed()
        // A failed page doesn't retry by itself, only from the button.
        assertEquals(0, loadMores)
        composeRule.onNodeWithText("Try Again").performClick()

        assertEquals(1, loadMores)
    }

    @Test
    fun empty_saysSo() {
        show(ProjectListUiState.Loaded(emptyList(), canLoadMore = false))

        composeRule.onNodeWithText("No projects yet").assertIsDisplayed()
    }

    @Test
    fun error_offersRetry() {
        show(ProjectListUiState.Error(AppError.Network))

        composeRule.onNodeWithText("Can't reach Echno. Check your internet connection.").assertIsDisplayed()
        composeRule.onNodeWithText("Try Again").performClick()

        assertEquals(1, retries)
    }

    @Test
    fun accountMenu_opensTheProfile() {
        show(ProjectListUiState.Loaded(listOf(tower), canLoadMore = false))

        composeRule.onNodeWithContentDescription("Account").performClick()
        composeRule.onNodeWithText("Profile").performClick()

        assertEquals(1, profileOpens)
    }

    @Test
    fun onATablet_showsTheProjects() {
        val projects = listOf(tower, tower.copy(id = 43, name = "Malabar Mall"))
        show(ProjectListUiState.Loaded(projects, canLoadMore = false), LayoutWidth.Expanded)

        composeRule.onNodeWithText("Tower B, Riverside Residences").assertIsDisplayed()
        composeRule.onNodeWithText("Malabar Mall").assertIsDisplayed()
    }

    @Test
    fun changedProjects_askForARefresh() {
        show(ProjectListUiState.Loaded(listOf(tower), canLoadMore = false, updatesAvailable = true))

        composeRule.onNodeWithText("Projects have changed since this list was loaded.").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh").performClick()

        assertEquals(1, refreshes)
    }

    @Test
    fun aFailedRefresh_keepsTheList_andOffersRetry() {
        show(ProjectListUiState.Loaded(listOf(tower), canLoadMore = false, refreshError = AppError.Network))

        composeRule.onNodeWithText("Tower B, Riverside Residences").assertIsDisplayed()
        composeRule.onNodeWithText("Couldn't refresh the projects.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Try Again").performClick()

        assertEquals(1, refreshes)
    }

    @Test
    fun upToDate_showsNoNotice() {
        show(ProjectListUiState.Loaded(listOf(tower), canLoadMore = false))

        composeRule.onNodeWithText("Refresh").assertDoesNotExist()
    }
}
