package org.echno.feature.attendance

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.Stat
import org.echno.feature.attendance.domain.AttendanceDay
import org.echno.feature.attendance.domain.AttendanceRules
import org.echno.feature.attendance.domain.ClockEvent
import org.echno.feature.attendance.domain.ClockEventType
import org.echno.feature.attendance.domain.DeviceLocation
import org.echno.feature.attendance.ui.mark.AttendanceTab
import org.echno.feature.attendance.ui.mark.CameraAccess
import org.echno.feature.attendance.ui.mark.LocationState
import org.echno.feature.attendance.ui.mark.MarkAttendanceActions
import org.echno.feature.attendance.ui.mark.MarkAttendanceContent
import org.echno.feature.attendance.ui.mark.MarkAttendanceUiState
import org.echno.feature.attendance.ui.mark.MarkForm
import org.echno.feature.attendance.ui.mark.MarkSetup
import org.echno.feature.attendance.ui.mark.ProjectOption
import org.echno.feature.attendance.ui.mark.RequestForm
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkAttendanceContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val tabs = mutableListOf<AttendanceTab>()
    private val chosen = mutableListOf<ClockEventType>()
    private var saves = 0

    private val day = LocalDate.of(2026, 12, 23)
    private val ready =
        MarkAttendanceUiState(
            today = day,
            tab = AttendanceTab.Mark,
            setup = MarkSetup.Ready,
            access = PeopleAccess(5, 42, emptyMap()),
            projects = listOf(ProjectOption(7, "Riverside Housing Project")),
            location = LocationState.Found(DeviceLocation(10.217, 76.4195, 8.0, null), "Kakkanad, Kerala"),
            mark =
            MarkForm(
                projectId = 7,
                today = Stat.Ready(null),
                rules = AttendanceRules.Unknown.copy(photoOnCheckIn = true),
                action = ClockEventType.CheckIn
            ),
            request = RequestForm(date = day.minusDays(1))
        )

    private val checkedIn =
        AttendanceDay(
            id = 5,
            employeeId = 42,
            employeeName = "Asha Menon",
            date = day,
            projectId = 7,
            projectName = "Riverside Housing Project",
            status = null,
            events = listOf(ClockEvent(ClockEventType.CheckIn, day.atTime(9, 2), true, null, null, null, false)),
            workMinutes = null,
            breakMinutes = null,
            late = false,
            leftEarly = false,
            offSiteDecision = null
        )

    private fun show(uiState: MarkAttendanceUiState = ready) {
        composeRule.setContent {
            EchnoTheme {
                MarkAttendanceContent(
                    uiState = uiState,
                    actions =
                    MarkAttendanceActions.None.copy(
                        onSelectTab = { tabs += it },
                        onSelectAction = { chosen += it },
                        onSave = { saves++ }
                    ),
                    camera = CameraAccess.Fake
                )
            }
        }
    }

    @Test
    fun showsWhatTheCheckInWillCarry() {
        show()

        composeRule.onNodeWithText("Riverside Housing Project").assertIsDisplayed()
        composeRule.onNodeWithText("Check-in").assertIsDisplayed()
        composeRule.onNodeWithText("(Required)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Lat 10.2170, Lng 76.4195").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Geotagged").assertIsDisplayed()
        composeRule.onNodeWithText("Save Attendance").performScrollTo().performClick()

        assertEquals(1, saves)
    }

    @Test
    fun theTeamToggleIsOnlyForThoseWhoMayMarkForOthers() {
        show()
        assertTrue(composeRule.onAllNodesWithText("Team Member").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun aSupervisorCanChooseToMarkForTheTeam() {
        show(ready.copy(access = PeopleAccess(5, 42, mapOf(PeopleAccess.TEAM_CREATE to setOf(AccessScope.All)))))
        composeRule.onNodeWithText("Team Member").assertIsDisplayed()
    }

    @Test
    fun anOpenDayOffersABreakOrTheCheckOut() {
        show(ready.copy(mark = ready.mark.copy(today = Stat.Ready(checkedIn), action = null)))

        composeRule.onNodeWithText("Start Break").performClick()
        composeRule.onNodeWithText("Check-out").assertIsDisplayed()

        assertEquals(listOf(ClockEventType.BreakStart), chosen)
    }

    @Test
    fun theTabsSwitchToRequestAttendance() {
        show()
        composeRule.onNodeWithText("Request Attendance").performClick()
        assertEquals(listOf(AttendanceTab.Request), tabs)
    }
}
