package org.echno.feature.project

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.LayoutWidth
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectAttachment
import org.echno.feature.project.domain.ProjectDetail
import org.echno.feature.project.domain.ProjectStatus
import org.echno.feature.project.domain.ProjectTask
import org.echno.feature.project.domain.ProjectType
import org.echno.feature.project.domain.TaskStatus
import org.echno.feature.project.domain.TeamMember
import org.echno.feature.project.ui.ProjectDetailContent
import org.echno.feature.project.ui.ProjectDetailUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProjectDetailContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var retries = 0
    private var backs = 0
    private val openedLinks = mutableListOf<String>()

    private val tower =
        ProjectDetail(
            project =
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
            ),
            description = "Twelve-storey residential tower.",
            address = "12 Marina Road, Mylapore",
            postalCode = "600004",
            completedManually = false,
            createdOn = null,
            updatedOn = null,
            team = listOf(TeamMember(7, "Ravi Kumar", "Site Engineer", phone = null)),
            tasks = listOf(ProjectTask(108, "Pour foundation slab", TaskStatus.OnGoing, 50, startDate = null, endDate = null)),
            attachments = listOf(ProjectAttachment(88, "site-plan.pdf", "https://files.example/plan", "application/pdf", 2048))
        )

    // The layout is pinned, so the tests behave the same on a phone and a tablet emulator.
    private fun show(state: ProjectDetailUiState, layoutWidth: LayoutWidth = LayoutWidth.Compact) {
        composeRule.setContent {
            EchnoTheme {
                ProjectDetailContent(
                    uiState = state,
                    onRetry = { retries++ },
                    onBack = { backs++ },
                    layoutWidth = layoutWidth,
                    onOpenLink = { openedLinks += it }
                )
            }
        }
    }

    @Test
    fun loaded_showsTheProjectsDetails() {
        show(ProjectDetailUiState.Loaded(tower))

        composeRule.onNodeWithText("Tower B, Riverside Residences").assertIsDisplayed()
        composeRule.onNodeWithText("Mixed Use · Chennai, Tamil Nadu").assertIsDisplayed()
        composeRule.onNodeWithText("On Hold").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("35% Complete").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Twelve-storey residential tower.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("12 Marina Road, Mylapore").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Ravi Kumar", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pour foundation slab", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("site-plan.pdf", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anAttachment_opensItsLink() {
        show(ProjectDetailUiState.Loaded(tower))

        composeRule.onNodeWithContentDescription("Open site-plan.pdf").performScrollTo().performClick()

        assertEquals(listOf("https://files.example/plan"), openedLinks)
    }

    @Test
    fun emptyParts_areLeftOut() {
        show(ProjectDetailUiState.Loaded(tower.copy(team = emptyList(), tasks = emptyList(), attachments = emptyList())))

        composeRule.onNodeWithText("Team").assertDoesNotExist()
        composeRule.onNodeWithText("Tasks").assertDoesNotExist()
        composeRule.onNodeWithText("Attachments").assertDoesNotExist()
    }

    @Test
    fun back_goesBack() {
        show(ProjectDetailUiState.Loading)

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun error_offersRetry() {
        show(ProjectDetailUiState.Error(AppError.Network))

        composeRule.onNodeWithText("Can't reach Echno. Check your internet connection.").assertIsDisplayed()
        composeRule.onNodeWithText("Try Again").performClick()

        assertEquals(1, retries)
    }

    @Test
    fun onATablet_showsTheProject() {
        show(ProjectDetailUiState.Loaded(tower), LayoutWidth.Expanded)

        composeRule.onNodeWithText("Tower B, Riverside Residences").assertIsDisplayed()
        composeRule.onNodeWithText("Ravi Kumar", substring = true).performScrollTo().assertIsDisplayed()
    }
}
