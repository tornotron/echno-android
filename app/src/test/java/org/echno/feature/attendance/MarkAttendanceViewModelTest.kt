package org.echno.feature.attendance

import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.testing.MainDispatcherRule
import org.echno.core.ui.Stat
import org.echno.feature.attendance.device.LocationFix
import org.echno.feature.attendance.device.LocationProblem
import org.echno.feature.attendance.domain.AttendanceRules
import org.echno.feature.attendance.domain.ClockEventType
import org.echno.feature.attendance.domain.CorrectionRequest
import org.echno.feature.attendance.domain.PunchOutcome
import org.echno.feature.attendance.domain.TeamMember
import org.echno.feature.attendance.ui.mark.AttendanceTab
import org.echno.feature.attendance.ui.mark.LocationState
import org.echno.feature.attendance.ui.mark.MarkAttendanceViewModel
import org.echno.feature.attendance.ui.mark.MarkProblem
import org.echno.feature.attendance.ui.mark.MarkSetup
import org.echno.feature.attendance.ui.mark.RequestProblem
import org.echno.feature.people.FakePeopleRepository
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.people.employeeAccess
import org.echno.feature.project.FakeProjectRepository
import org.echno.feature.project.MutableClock
import org.echno.feature.project.domain.ProjectPage
import org.echno.feature.project.project
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MarkAttendanceViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAttendanceRepository()
    private val people = FakePeopleRepository()
    private val projects =
        FakeProjectRepository().apply {
            pages[0] = ApiResult.Success(ProjectPage(listOf(project(7), project(8)), isLast = true, totalCount = 2))
        }
    private val location = FakeLocationReader()

    // 2026-12-01 10:00 UTC; the fake clock keeps UTC as the device's zone.
    private val clock = MutableClock()
    private val today = LocalDate.of(2026, 12, 1)

    private fun viewModel(tab: AttendanceTab = AttendanceTab.Mark, requestDate: LocalDate? = null) =
        MarkAttendanceViewModel(tab, requestDate, repository, people, projects, location, clock)

    @Test
    fun `starts at the first project, ready to check in`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(MarkSetup.Ready, state.setup)
        assertEquals(listOf(7L, 8L), state.projects.map { it.id })
        assertEquals(7L, state.mark.projectId)
        assertEquals(Stat.Ready(null), state.mark.today)
        assertEquals(ClockEventType.CheckIn, state.mark.action)
        assertFalse(state.canMarkForOthers)
    }

    @Test
    fun `starts where the user is already checked in, offering a break or the check-out`() = runTest {
        val checkedIn = attendanceDay(id = 5, projectId = 8, events = listOf(event(ClockEventType.CheckIn)))
        repository.days[42] = ApiResult.Success(listOf(checkedIn))

        val viewModel = viewModel()
        advanceUntilIdle()

        val mark = viewModel.uiState.value.mark
        assertEquals(8L, mark.projectId)
        assertEquals(listOf(ClockEventType.BreakStart, ClockEventType.CheckOut), mark.available)
        assertEquals(ClockEventType.BreakStart, mark.action)
    }

    @Test
    fun `a day marked absent before anyone checked in still offers the check-in`() = runTest {
        repository.days[42] = ApiResult.Success(listOf(attendanceDay(projectId = 7)))

        val viewModel = viewModel()
        advanceUntilIdle()

        val mark = viewModel.uiState.value.mark
        assertEquals(listOf(ClockEventType.CheckIn), mark.available)
        assertEquals(ClockEventType.CheckIn, mark.action)
    }

    @Test
    fun `starts where the user is checked in, not where they were marked absent`() = runTest {
        val absent = attendanceDay(id = 4, projectId = 7)
        val checkedIn = attendanceDay(id = 5, projectId = 8, events = listOf(event(ClockEventType.CheckIn)))
        repository.days[42] = ApiResult.Success(listOf(absent, checkedIn))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(8L, viewModel.uiState.value.mark.projectId)
    }

    @Test
    fun `a project with one cycle offers no break`() = runTest {
        repository.days[42] = ApiResult.Success(listOf(attendanceDay(projectId = 7, events = listOf(event(ClockEventType.CheckIn)))))
        repository.rules[7] = AttendanceRules.Unknown.copy(breaksAllowed = false)

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(listOf(ClockEventType.CheckOut), viewModel.uiState.value.mark.available)
    }

    @Test
    fun `a required photo is asked for before anything is sent`() = runTest {
        repository.rules[7] = AttendanceRules.Unknown.copy(photoOnCheckIn = true)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        assertEquals(MarkProblem.PhotoMissing, viewModel.uiState.value.mark.problem)
        assertTrue(repository.punches.isEmpty())
    }

    @Test
    fun `a check-in carries the time, place and photo, then the day moves on to the check-out`() = runTest {
        repository.rules[7] = AttendanceRules.Unknown.copy(photoOnCheckIn = true, breaksAllowed = false)
        val photo = File.createTempFile("site", ".jpg")
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.locate()
        viewModel.setPhoto(photo)
        viewModel.setRemarks("Gate 2")
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        val sent = repository.punches.single()
        assertEquals(ClockEventType.CheckIn, sent.type)
        assertEquals(42L, sent.employeeId)
        assertEquals(7L, sent.projectId)
        assertNull(sent.attendanceId)
        assertEquals(today.atTime(10, 0), sent.time)
        assertEquals(10.217, sent.location!!.latitude, 0.0)
        assertEquals(photo, sent.photo)
        assertEquals("Gate 2", sent.remarks)
        val mark = viewModel.uiState.value.mark
        assertEquals(ClockEventType.CheckIn, mark.saved)
        assertEquals(LocalTime.of(10, 0), mark.savedAt)
        assertEquals(ClockEventType.CheckOut, mark.action)
        assertNull(mark.photo)
        assertEquals("", mark.remarks)
        // Sent photos are deleted from the cache.
        assertFalse(photo.exists())
    }

    @Test
    fun `away from the site, the reason is asked for and sent with the same punch`() = runTest {
        repository.punchAnswers += ApiResult.Success(PunchOutcome.ReasonNeeded(distanceMeters = 742.5, radiusMeters = 200))
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.locate()
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()
        assertEquals(PunchOutcome.ReasonNeeded(742.5, 200), viewModel.uiState.value.mark.offSite)

        viewModel.save()
        advanceUntilIdle()
        assertEquals(MarkProblem.ReasonMissing, viewModel.uiState.value.mark.problem)

        viewModel.setOffSiteReason("Client office")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(null, "Client office"), repository.punches.map { it.offSiteReason })
        assertNull(viewModel.uiState.value.mark.offSite)
        assertEquals(ClockEventType.CheckIn, viewModel.uiState.value.mark.saved)
    }

    @Test
    fun `a refusal keeps the form as it was`() = runTest {
        repository.punchAnswers += ApiResult.Failure(AppError.Validation("Clock event out of sequence"))
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.setRemarks("Gate 2")

        viewModel.save()
        advanceUntilIdle()

        val mark = viewModel.uiState.value.mark
        assertEquals(MarkProblem.Failed(AppError.Validation("Clock event out of sequence")), mark.problem)
        assertEquals("Gate 2", mark.remarks)
        assertFalse(mark.saving)
    }

    @Test
    fun `a supervisor marks someone on the project's team, without a photo`() = runTest {
        people.access = ApiResult.Success(PeopleAccess(5, 42, mapOf(PeopleAccess.TEAM_CREATE to setOf(AccessScope.AssignedProjects))))
        repository.teams[7] = ApiResult.Success(listOf(TeamMember(42, "Me", null), TeamMember(51, "Ravi", "Mason")))
        repository.rules[7] = AttendanceRules.Unknown.copy(photoOnCheckIn = true)
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canMarkForOthers)

        viewModel.setForTeam(true)
        advanceUntilIdle()
        // The supervisor isn't offered as their own team member.
        assertEquals(listOf(51L), (viewModel.uiState.value.mark.team as Stat.Ready).value.map { it.id })
        assertTrue(viewModel.uiState.value.mark.available.isEmpty())

        viewModel.selectMember(51)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.mark.photoRequired)
        viewModel.save()
        advanceUntilIdle()

        val sent = repository.punches.single()
        assertEquals(51L, sent.employeeId)
        assertNull(sent.photo)
    }

    @Test
    fun `without an employee record there is nothing to mark`() = runTest {
        people.access = ApiResult.Success(employeeAccess.copy(employeeId = null))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(MarkSetup.NoEmployee, viewModel.uiState.value.setup)
    }

    @Test
    fun `a location that can't be read says why`() = runTest {
        location.fix = LocationFix.Failed(LocationProblem.Unavailable)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.locate()
        advanceUntilIdle()

        assertEquals(LocationState.Failed(LocationProblem.Unavailable), viewModel.uiState.value.location)
    }

    @Test
    fun `a correction request needs a reason and a clock-out after the clock-in`() = runTest {
        val viewModel = viewModel(AttendanceTab.Request, requestDate = today.minusDays(3))
        advanceUntilIdle()
        assertEquals(today.minusDays(3), viewModel.uiState.value.request.date)

        viewModel.sendRequest()
        assertEquals(RequestProblem.ReasonMissing, viewModel.uiState.value.request.problem)

        viewModel.setReason("Forgot to check in")
        viewModel.setClockOut(LocalTime.of(8, 0))
        viewModel.sendRequest()
        assertEquals(RequestProblem.OutBeforeIn, viewModel.uiState.value.request.problem)

        viewModel.setClockOut(LocalTime.of(18, 0))
        viewModel.sendRequest()
        advanceUntilIdle()

        assertEquals(
            listOf(CorrectionRequest(42, 7, today.minusDays(3), LocalTime.of(9, 0), LocalTime.of(18, 0), "Forgot to check in")),
            repository.corrections
        )
        assertTrue(viewModel.uiState.value.request.sent)
        assertEquals("", viewModel.uiState.value.request.reason)
    }

    @Test
    fun `a future date can't be asked for`() = runTest {
        val viewModel = viewModel(AttendanceTab.Request, requestDate = today.plusDays(2))
        advanceUntilIdle()
        // A date from the future falls back to yesterday, and can't be picked either.
        assertEquals(today.minusDays(1), viewModel.uiState.value.request.date)

        viewModel.setRequestDate(today.plusDays(1))

        assertEquals(today.minusDays(1), viewModel.uiState.value.request.date)
    }
}
