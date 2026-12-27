package org.echno.feature.people

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.AccountActions
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.Attendance
import org.echno.feature.people.domain.AttendanceDay
import org.echno.feature.people.domain.DashboardScope
import org.echno.feature.people.domain.Headcount
import org.echno.feature.people.domain.LeaveBalance
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.LeaveStatus
import org.echno.feature.people.domain.OnSite
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.people.domain.PeopleDashboard
import org.echno.feature.people.ui.LeaveFeed
import org.echno.feature.people.ui.PeopleContent
import org.echno.feature.people.ui.PeopleNavigation
import org.echno.feature.people.ui.PeopleSection
import org.echno.feature.people.ui.PeopleUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PeopleContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val sections = mutableListOf<PeopleSection>()
    private var invites = 0
    private var retries = 0

    private val day = LocalDate.of(2026, 12, 23)
    private val dashboard =
        PeopleDashboard(
            date = day,
            workingDay = true,
            scope = DashboardScope.Organization,
            headcount = Headcount(total = 214, active = 196, probation = 14, onLeaveStatus = 4, onLeave = 12, onHalfDayLeave = 2),
            onSite = OnSite(onSite = 181, present = 187, outsideGeofence = 3),
            attendance =
            Attendance(
                today = AttendanceDay(day, 92.6, present = 187, expected = 202),
                lastWeek = AttendanceDay(day.minusDays(7), 89.6, present = 181, expected = 202),
                changeVsLastWeek = 3.0,
                trend = listOf(AttendanceDay(day, 92.6, present = 187, expected = 202))
            ),
            pendingLeaveApprovals = 0
        )
    private val admin =
        PeopleAccess(
            organizationId = 5,
            employeeId = 1,
            grants = mapOf(PeopleAccess.TEAM_INVITE to setOf(AccessScope.All), PeopleAccess.ACCESS_READ to setOf(AccessScope.All))
        )
    private val loaded =
        PeopleUiState(
            dashboard = Stat.Ready(dashboard),
            access = Stat.Ready(admin),
            leaveRequests =
            Stat.Ready(
                LeaveFeed(
                    LeaveSource.Organization(5),
                    listOf(
                        LeaveRequest(
                            id = 1,
                            employeeName = "Rakesh Kumar",
                            leaveType = "Annual Leave",
                            startDate = day,
                            endDate = day.plusDays(2),
                            startHalf = false,
                            endHalf = false,
                            totalDays = 3.0,
                            status = LeaveStatus.Pending,
                            approverName = null
                        )
                    )
                )
            ),
            leaveBalances = Stat.Ready(listOf(LeaveBalance("Annual Leave", "AL", used = 18.0, pending = 0.0, entitled = 24.0)))
        )

    private fun show(uiState: PeopleUiState = loaded) {
        composeRule.setContent {
            EchnoTheme {
                PeopleContent(
                    uiState = uiState,
                    account = AccountActions.None,
                    navigation = PeopleNavigation(onOpenSection = { sections += it }, onAddEmployee = { invites++ }),
                    onRetry = { retries++ },
                    onRefresh = {},
                    layoutWidth = LayoutWidth.Compact
                )
            }
        }
    }

    @Test
    fun showsTodaysFigures() {
        show()

        composeRule.onNodeWithText("214").assertIsDisplayed()
        composeRule.onNodeWithText("181").assertIsDisplayed()
        composeRule.onNodeWithText("3 off site").assertIsDisplayed()
        // Expected less present: 202 - 187.
        composeRule.onNodeWithText("15").assertIsDisplayed()
        composeRule.onNodeWithText("12").assertIsDisplayed()
        composeRule.onNodeWithText("92.6%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Present (187 / 202)").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Up 3 percentage points on the same day last week").assertIsDisplayed()
    }

    @Test
    fun leaveShowsWhoWhatAndWhereItStands() {
        show()

        composeRule.onNodeWithText("Rakesh Kumar").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pending").assertIsDisplayed()
        composeRule.onNodeWithText("18 / 24 days").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whatTheBackendCannotGiveIsComingSoon() {
        show()

        // The four workforce categories.
        assertEquals(4, composeRule.onAllNodesWithText("Coming soon").fetchSemanticsNodes().size)
    }

    @Test
    fun addEmployeeIsOnlyForThoseWhoCanInvite() {
        show(loaded.copy(access = Stat.Ready(admin.copy(grants = emptyMap()))))

        assertTrue(composeRule.onAllNodesWithText("Add Employee").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun rolesAreListedOnlyForThoseWhoCanReadThem() {
        show(loaded.copy(access = Stat.Ready(admin.copy(grants = emptyMap()))))

        composeRule.onNodeWithContentDescription("Employees, choose a section").performClick()

        composeRule.onNodeWithText("Leaves").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Roles & Permissions").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun eachPlaceLeadsWhereItSays() {
        show()

        composeRule.onNodeWithText("Add Employee").performClick()
        composeRule.onNodeWithContentDescription("Employees, choose a section").performClick()
        composeRule.onNodeWithText("Roles & Permissions").performClick()
        // The tiles show their label; TalkBack, and so the test, reads each by it.
        composeRule.onNodeWithContentDescription("Attendance").performScrollTo().performClick()
        composeRule.onNodeWithText("View All").performScrollTo().performClick()
        composeRule.onNodeWithText("Total Employees").performClick()

        assertEquals(1, invites)
        assertEquals(
            listOf(PeopleSection.RolesPermissions, PeopleSection.Attendance, PeopleSection.Leaves, PeopleSection.Employees),
            sections
        )
    }

    @Test
    fun aProjectManagerSeesTheirProjectsWithoutHeadcount() {
        show(loaded.copy(dashboard = Stat.Ready(dashboard.copy(scope = DashboardScope.AssignedProjects, headcount = null))))

        composeRule.onNodeWithText("On site and attendance cover the projects you manage.").assertIsDisplayed()
        assertEquals(2, composeRule.onAllNodesWithText("No access").fetchSemanticsNodes().size)
    }

    @Test
    fun failedFiguresOfferRetry() {
        show(PeopleUiState(dashboard = Stat.Failed(AppError.Network)))

        composeRule.onNodeWithText("Couldn't load today's figures").assertIsDisplayed()
        composeRule.onNodeWithText("Try Again").performClick()

        assertEquals(1, retries)
    }
}
