package org.echno.feature.attendance

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.testing.MainDispatcherRule
import org.echno.core.ui.Stat
import org.echno.feature.attendance.domain.Correction
import org.echno.feature.attendance.ui.approvals.AttendanceApprovalsViewModel
import org.echno.feature.attendance.ui.approvals.Queue
import org.echno.feature.people.FakePeopleRepository
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class AttendanceApprovalsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAttendanceRepository()
    private val people = FakePeopleRepository()

    private fun viewModel() = AttendanceApprovalsViewModel(repository, people)

    private fun AttendanceApprovalsViewModel.offSite() = uiState.value.offSite.queue()

    private fun AttendanceApprovalsViewModel.corrections() = uiState.value.corrections.queue()

    private fun <T> Stat<Queue<T>>.queue() = (this as Stat.Ready).value

    @Test
    fun `showing more after deciding some leaves nobody out`() = runTest {
        repository.offSiteQueue += (1L..45L).map { attendanceDay(id = it) }
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals((1L..20L).toList(), viewModel.offSite().items.map { it.id })

        listOf(1L, 2L).forEach {
            viewModel.decideOffSite(it, approve = true, remarks = null)
            advanceUntilIdle()
        }
        repeat(3) {
            viewModel.loadMoreOffSite()
            advanceUntilIdle()
        }

        assertEquals((3L..45L).toList(), viewModel.offSite().items.map { it.id })
        assertFalse(viewModel.offSite().canLoadMore)
    }

    @Test
    fun `deciding everything shown brings the next ones`() = runTest {
        repository.offSiteQueue += (1L..22L).map { attendanceDay(id = it) }
        val viewModel = viewModel()
        advanceUntilIdle()

        (1L..20L).forEach {
            viewModel.decideOffSite(it, approve = true, remarks = null)
            advanceUntilIdle()
        }

        assertEquals(listOf(21L, 22L), viewModel.offSite().items.map { it.id })
        assertFalse(viewModel.offSite().canLoadMore)
    }

    @Test
    fun `a new day ahead of the ones shown doesn't stop it from showing more`() = runTest {
        repository.offSiteQueue += (1L..65L).map { attendanceDay(id = it) }
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.loadMoreOffSite()
        advanceUntilIdle()
        viewModel.decideOffSite(1, approve = true, remarks = null)
        advanceUntilIdle()
        // Takes the decided day's place, so the second page again holds only days already shown.
        repository.offSiteQueue.add(0, attendanceDay(id = 100))

        viewModel.loadMoreOffSite()
        advanceUntilIdle()

        assertEquals((2L..60L).toList(), viewModel.offSite().items.map { it.id })
    }

    @Test
    fun `corrections carry on past the first page too`() = runTest {
        people.access =
            ApiResult.Success(PeopleAccess(5, 1, mapOf(PeopleAccess.REGULARISATION_EDIT to setOf(AccessScope.All))))
        repository.correctionQueue += (1L..25L).map { Correction(it, null, null, null, emptyList(), null) }
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.decideCorrection(1, approve = true, reason = null)
        advanceUntilIdle()
        repeat(2) {
            viewModel.loadMoreCorrections()
            advanceUntilIdle()
        }

        assertEquals((2L..25L).toList(), viewModel.corrections().items.map { it.id })
        assertFalse(viewModel.corrections().canLoadMore)
    }
}
