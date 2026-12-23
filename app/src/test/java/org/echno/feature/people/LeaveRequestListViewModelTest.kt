package org.echno.feature.people

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.testing.MainDispatcherRule
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.ui.leave.LeaveListResults
import org.echno.feature.people.ui.leave.LeaveRequestListViewModel
import org.echno.feature.people.ui.leave.LeaveTab
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LeaveRequestListViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakePeopleRepository()

    @Test
    fun `an admin starts on everyone's requests and can switch`() = runTest {
        repository.access = ApiResult.Success(adminAccess)
        repository.leave[LeaveSource.Organization(5)] = leavePage(1, 2)
        repository.leave[LeaveSource.Mine(1)] = leavePage(3)

        val viewModel = LeaveRequestListViewModel(repository)
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(LeaveTab.entries, state.tabs)
        assertEquals(LeaveTab.Everyone, state.tab)
        assertEquals(listOf(leaveRequest(1), leaveRequest(2)), (state.results as LeaveListResults.Loaded).requests)

        viewModel.selectTab(LeaveTab.Mine)
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertEquals(LeaveTab.Mine, state.tab)
        assertEquals(listOf(leaveRequest(3)), (state.results as LeaveListResults.Loaded).requests)
    }

    @Test
    fun `with nothing waiting on them, an employee is moved to their own requests`() = runTest {
        repository.leave[LeaveSource.Mine(42)] = leavePage(7)

        val viewModel = LeaveRequestListViewModel(repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf(LeaveTab.AwaitingMe, LeaveTab.Mine), state.tabs)
        assertEquals(LeaveTab.Mine, state.tab)
        assertEquals(listOf(leaveRequest(7)), (state.results as LeaveListResults.Loaded).requests)
    }

    @Test
    fun `an empty queue the user chose stays chosen`() = runTest {
        repository.leave[LeaveSource.AwaitingMe] = leavePage(5)
        val viewModel = LeaveRequestListViewModel(repository)
        advanceUntilIdle()

        viewModel.selectTab(LeaveTab.Mine)
        advanceUntilIdle()
        repository.leave[LeaveSource.AwaitingMe] = leavePage()
        viewModel.selectTab(LeaveTab.AwaitingMe)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LeaveTab.AwaitingMe, state.tab)
        assertEquals(emptyList<Any>(), (state.results as LeaveListResults.Loaded).requests)
    }

    @Test
    fun `when it isn't known who the user is, Retry asks again`() = runTest {
        repository.access = ApiResult.Failure(AppError.Network)
        val viewModel = LeaveRequestListViewModel(repository)
        advanceUntilIdle()
        assertEquals(LeaveListResults.Error(AppError.Network), viewModel.uiState.value.results)

        repository.access = ApiResult.Success(employeeAccess)
        repository.leave[LeaveSource.AwaitingMe] = leavePage(5)
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(LeaveTab.AwaitingMe, viewModel.uiState.value.tab)
        assertEquals(listOf(leaveRequest(5)), (viewModel.uiState.value.results as LeaveListResults.Loaded).requests)
    }
}
