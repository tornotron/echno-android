package org.echno.feature.people

import java.time.LocalDate
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.testing.MainDispatcherRule
import org.echno.core.ui.Stat
import org.echno.feature.people.domain.Attendance
import org.echno.feature.people.domain.AttendanceDay
import org.echno.feature.people.domain.DashboardScope
import org.echno.feature.people.domain.Headcount
import org.echno.feature.people.domain.LeaveBalance
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.OnSite
import org.echno.feature.people.domain.PeopleDashboard
import org.echno.feature.people.ui.LeaveFeed
import org.echno.feature.people.ui.PeopleViewModel
import org.echno.feature.project.MutableClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PeopleViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakePeopleRepository()

    // 2026-12-01 10:00 UTC; the fake clock keeps UTC as the device's zone.
    private val clock = MutableClock()

    private val today = LocalDate.of(2026, 12, 1)
    private val dashboard =
        PeopleDashboard(
            date = today,
            workingDay = true,
            scope = DashboardScope.Organization,
            headcount = Headcount(total = 120, active = 104, probation = 12, onLeaveStatus = 4, onLeave = 7, onHalfDayLeave = 2),
            onSite = OnSite(onSite = 86, present = 95, outsideGeofence = 3),
            attendance = Attendance(AttendanceDay(today, 84.2, 96, 114), lastWeek = null, changeVsLastWeek = null, trend = emptyList()),
            pendingLeaveApprovals = 0
        )

    private fun viewModel() = PeopleViewModel(repository, clock)

    @Test
    fun `an admin sees today's figures, everyone's newest leave and their own balance`() = runTest {
        repository.dashboard = ApiResult.Success(dashboard)
        repository.access = ApiResult.Success(adminAccess)
        repository.leave[LeaveSource.Organization(5)] = leavePage(1, 2, 3)
        val balances = listOf(LeaveBalance("Annual Leave", "AL", used = 4.0, pending = 0.0, entitled = 24.0))
        repository.balances = ApiResult.Success(balances)

        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(Stat.Ready(dashboard), state.dashboard)
        assertEquals(Stat.Ready(adminAccess), state.access)
        val newest = listOf(leaveRequest(1), leaveRequest(2), leaveRequest(3))
        assertEquals(Stat.Ready(LeaveFeed(LeaveSource.Organization(5), newest)), state.leaveRequests)
        assertEquals(listOf<Pair<LeaveSource, Int>>(LeaveSource.Organization(5) to 0), repository.leaveRequests)
        assertEquals(Stat.Ready(balances), state.leaveBalances)
        assertEquals(listOf(1L to 2026), repository.balanceRequests)
        assertFalse(state.refreshing)
    }

    @Test
    fun `someone with requests waiting on them sees those`() = runTest {
        repository.leave[LeaveSource.AwaitingMe] = leavePage(9)

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(Stat.Ready(LeaveFeed(LeaveSource.AwaitingMe, listOf(leaveRequest(9)))), viewModel.uiState.value.leaveRequests)
        assertEquals(listOf<Pair<LeaveSource, Int>>(LeaveSource.AwaitingMe to 0), repository.leaveRequests)
    }

    @Test
    fun `with nothing waiting on them, an employee sees their own requests`() = runTest {
        repository.leave[LeaveSource.Mine(42)] = leavePage(4)

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(Stat.Ready(LeaveFeed(LeaveSource.Mine(42), listOf(leaveRequest(4)))), viewModel.uiState.value.leaveRequests)
        assertEquals(listOf(LeaveSource.AwaitingMe to 0, LeaveSource.Mine(42) to 0), repository.leaveRequests)
    }

    @Test
    fun `without an employee record there is no balance to ask for`() = runTest {
        repository.access = ApiResult.Success(employeeAccess.copy(employeeId = null))

        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(Stat.NoAccess, state.leaveBalances)
        assertTrue(repository.balanceRequests.isEmpty())
        // Their (empty) queue still shows; there is no "own" list to fall back to.
        assertEquals(Stat.Ready(LeaveFeed(LeaveSource.AwaitingMe, emptyList())), state.leaveRequests)
    }

    @Test
    fun `when it isn't known who the user is, leave fails with it and the figures stand`() = runTest {
        repository.dashboard = ApiResult.Success(dashboard)
        repository.access = ApiResult.Failure(AppError.Timeout)

        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(Stat.Ready(dashboard), state.dashboard)
        assertEquals(Stat.Failed(AppError.Timeout), state.leaveRequests)
        assertEquals(Stat.Failed(AppError.Timeout), state.leaveBalances)
        assertTrue(repository.leaveRequests.isEmpty())
    }

    @Test
    fun `a refresh that fails keeps the figures and says so`() = runTest {
        repository.dashboard = ApiResult.Success(dashboard)
        val viewModel = viewModel()
        advanceUntilIdle()

        repository.dashboard = ApiResult.Failure(AppError.Network)
        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(Stat.Ready(dashboard), state.dashboard)
        assertTrue(state.refreshFailed)
        assertFalse(state.refreshing)
    }

    @Test
    fun `back in view, figures reload only once they are a minute old`() = runTest {
        repository.dashboard = ApiResult.Success(dashboard)
        val viewModel = viewModel()
        advanceUntilIdle()

        clock.advanceBy(PeopleViewModel.STALE_AFTER_MS - 1)
        viewModel.refreshIfStale()
        advanceUntilIdle()
        assertEquals(1, repository.dashboardRequests)

        clock.advanceBy(1)
        viewModel.refreshIfStale()
        advanceUntilIdle()
        assertEquals(2, repository.dashboardRequests)
    }
}
