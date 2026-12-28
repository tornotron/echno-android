package org.echno.feature.people

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.testing.MainDispatcherRule
import org.echno.feature.people.FakePeopleRepository.EmployeeQuery
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.people.ui.employees.EmployeeListViewModel
import org.echno.feature.people.ui.employees.EmployeeResults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EmployeeListViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakePeopleRepository()

    @Test
    fun `loads the first page, then the next on request`() = runTest {
        repository.employeePages[0] = employeePage(1, 2, isLast = false, total = 3)
        repository.employeePages[1] = employeePage(2, 3, total = 3)

        val viewModel = EmployeeListViewModel(repository)
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        val results = viewModel.uiState.value.results as EmployeeResults.Loaded
        // The repeat of employee 2 (someone joined between pages) is shown once.
        assertEquals(listOf(employee(1), employee(2), employee(3)), results.employees)
        assertEquals(3L, results.totalCount)
        assertFalse(results.canLoadMore)
    }

    @Test
    fun `a search goes out once typing pauses, and starts the list over`() = runTest {
        repository.employeePages[0] = employeePage(1)
        val viewModel = EmployeeListViewModel(repository)
        advanceUntilIdle()

        viewModel.setQuery("Ar")
        advanceTimeBy(100)
        viewModel.setQuery("Arj")
        advanceTimeBy(EmployeeListViewModel.SEARCH_DELAY_MS - 1)
        runCurrent()
        // Still typing: nothing asked yet, and the list waits for the answer.
        assertEquals(listOf(EmployeeQuery(0, "", null)), repository.employeeRequests)
        assertEquals(EmployeeResults.Loading, viewModel.uiState.value.results)

        advanceUntilIdle()
        assertEquals(listOf(EmployeeQuery(0, "", null), EmployeeQuery(0, "Arj", null)), repository.employeeRequests)
    }

    @Test
    fun `a status filters at once`() = runTest {
        repository.employeePages[0] = employeePage(1)
        val viewModel = EmployeeListViewModel(repository)
        advanceUntilIdle()

        viewModel.setStatus(EmployeeStatus.Probation)
        runCurrent()

        assertEquals(EmployeeQuery(0, "", EmployeeStatus.Probation), repository.employeeRequests.last())
        assertEquals(EmployeeStatus.Probation, viewModel.uiState.value.status)
    }

    @Test
    fun `a role without the directory is told so, not offered a retry`() = runTest {
        repository.employeePages[0] = ApiResult.Failure(AppError.Forbidden(null))

        val viewModel = EmployeeListViewModel(repository)
        advanceUntilIdle()

        assertEquals(EmployeeResults.NoAccess, viewModel.uiState.value.results)
    }

    @Test
    fun `invitations are offered only to those who can invite`() = runTest {
        repository.employeePages[0] = employeePage(1)
        val employee = EmployeeListViewModel(repository)
        advanceUntilIdle()
        assertFalse(employee.uiState.value.canInvite)

        repository.access = ApiResult.Success(adminAccess)
        val admin = EmployeeListViewModel(repository)
        advanceUntilIdle()
        assertTrue(admin.uiState.value.canInvite)
    }

    @Test
    fun `a failed refresh keeps the list`() = runTest {
        repository.employeePages[0] = employeePage(1, 2)
        val viewModel = EmployeeListViewModel(repository)
        advanceUntilIdle()

        repository.employeePages[0] = ApiResult.Failure(AppError.Network)
        viewModel.refresh()
        advanceUntilIdle()

        val results = viewModel.uiState.value.results as EmployeeResults.Loaded
        assertEquals(listOf(employee(1), employee(2)), results.employees)
        assertFalse(results.refreshing)
    }
}
