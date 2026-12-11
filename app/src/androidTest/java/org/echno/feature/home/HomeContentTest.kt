package org.echno.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.AccountActions
import org.echno.core.ui.LayoutWidth
import org.echno.feature.home.domain.IssueCounts
import org.echno.feature.home.domain.PeriodCount
import org.echno.feature.home.domain.Portfolio
import org.echno.feature.home.domain.PortfolioProject
import org.echno.feature.home.domain.PortfolioScope
import org.echno.feature.home.domain.SiteAddress
import org.echno.feature.home.ui.HomeContent
import org.echno.feature.home.ui.HomeNavigation
import org.echno.feature.home.ui.HomeUiState
import org.echno.feature.home.ui.QuickAction
import org.echno.feature.home.ui.Stat
import org.echno.feature.home.ui.TimeRange
import org.echno.feature.profile.domain.Profile
import org.echno.feature.project.domain.ProjectStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val opened = mutableListOf<String>()
    private val quickActions = mutableListOf<QuickAction>()
    private val scopes = mutableListOf<PortfolioScope>()
    private val ranges = mutableListOf<TimeRange>()
    private var retries = 0

    private fun show(uiState: HomeUiState = loaded) {
        composeRule.setContent {
            EchnoTheme {
                HomeContent(
                    uiState = uiState,
                    account = AccountActions.None,
                    navigation =
                    HomeNavigation(
                        onOpenNotifications = { opened += "notifications" },
                        onOpenProjects = { opened += "projects" },
                        onOpenProject = { opened += "project $it" },
                        onOpenReports = { opened += "reports" },
                        onOpenApprovals = { opened += "approvals" },
                        onOpenAssets = { opened += "assets" },
                        onQuickAction = { quickActions += it }
                    ),
                    onRetry = { retries++ },
                    onRefresh = {},
                    onSelectScope = { scopes += it },
                    onSelectRange = { ranges += it },
                    layoutWidth = LayoutWidth.Compact
                )
            }
        }
    }

    @Test
    fun greetsTheUserAndShowsTheirFigures() {
        show()

        composeRule.onNodeWithText("Good Morning, Asha").assertIsDisplayed()
        composeRule.onNodeWithText("36").assertIsDisplayed()
        composeRule.onNodeWithText("4 blocked").assertIsDisplayed()
        composeRule.onNodeWithText("2 active").assertIsDisplayed()
        composeRule.onNodeWithText("Riverside Housing Project").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("14 leave requests pending your approval").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("186").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whatTheBackendCannotGiveIsComingSoonAndDoesNothing() {
        show()

        // Planned and Variance, the requisitions row, and three of the four activity cards.
        assertEquals(6, composeRule.onAllNodesWithText("Coming soon").fetchSemanticsNodes().size)
        // A queue with nothing in it isn't raised.
        assertTrue(composeRule.onAllNodesWithText("attendance record", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun eachPlaceLeadsWhereItSays() {
        show()

        composeRule.onNodeWithContentDescription("Notifications, 3 unread").performClick()
        composeRule.onNodeWithText("Riverside Housing Project").performScrollTo().performClick()
        composeRule.onNodeWithText("View All Projects").performScrollTo().performClick()
        composeRule.onNodeWithText("View Report").performScrollTo().performClick()
        composeRule.onNodeWithText("8 asset documents expired or expiring in 7 days").performScrollTo().performClick()
        // The tile shows its label over two lines; TalkBack, and so the test, reads it whole.
        composeRule.onNodeWithContentDescription("Raise Issue").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Last 30 days").performScrollTo().performClick()

        assertEquals(listOf("notifications", "project 1", "projects", "reports", "assets"), opened)
        assertEquals(listOf(QuickAction.RaiseIssue), quickActions)
        assertEquals(listOf(TimeRange.Month), ranges)
    }

    @Test
    fun narrowingToAProjectAsksWhichOne() {
        show()

        composeRule.onNodeWithText("All Projects").assertIsSelected()
        composeRule.onNodeWithText("By Project").performClick()
        composeRule.onNodeWithText("Choose a project").assertIsDisplayed()
        // The sheet's row, not the same project in the overview underneath.
        composeRule.onNode(hasText("SFS Lifestyle Residences") and isSelectable()).performClick()

        assertEquals(listOf<PortfolioScope>(PortfolioScope.OneProject(2)), scopes)
    }

    @Test
    fun aFailedPortfolioOffersRetryAndTheRestStillShows() {
        show(loaded.copy(portfolio = Stat.Failed(AppError.Network)))

        composeRule.onNodeWithText("Couldn't load your projects").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performScrollTo().performClick()
        composeRule.onNodeWithText("Quick Actions").performScrollTo().assertIsDisplayed()

        assertEquals(1, retries)
    }

    private val site = SiteAddress("12 Marina Road", "Kochi", "682001")

    private val loaded =
        HomeUiState(
            profile =
            Profile(
                id = 42,
                name = "Asha Menon",
                email = null,
                phone = null,
                role = null,
                gender = null,
                dateOfBirth = null,
                bloodGroup = null,
                address = null,
                emergencyContact = null,
                qualification = null,
                experienceYears = null,
                skills = emptyList(),
                certifications = emptyList(),
                memberSince = null,
                organization = null
            ),
            unreadNotifications = 3,
            portfolio =
            Stat.Ready(
                Portfolio(
                    listOf(
                        PortfolioProject(1, "Riverside Housing Project", ProjectStatus.Open, "Kochi", "Kerala", site, 72, 64),
                        PortfolioProject(2, "SFS Lifestyle Residences", ProjectStatus.Approved, "Kochi", "Kerala", site, 63, 41),
                        PortfolioProject(3, "Asset Homes – Phase II", ProjectStatus.OnHold, null, null, null, 58, null)
                    ),
                    totalCount = 3
                )
            ),
            issues = Stat.Ready(IssueCounts(open = 36, blocked = 4)),
            leaveApprovals = Stat.Ready(14),
            attendanceApprovals = Stat.Ready(0),
            expiringDocuments = Stat.Ready(8),
            grns = Stat.Ready(PeriodCount(186, 171))
        )
}
