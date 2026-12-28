package org.echno.feature.invitation

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.testing.MainDispatcherRule
import org.echno.core.ui.Stat
import org.echno.feature.invitation.domain.Invitation
import org.echno.feature.invitation.domain.InvitationStatus
import org.echno.feature.invitation.ui.list.InvitationListViewModel
import org.echno.feature.invitation.ui.list.InvitationNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InvitationListViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeInvitationRepository().apply { pages[0] = invitationPage("a", "b") }

    private fun TestScope.list() = InvitationListViewModel(repository).also { advanceUntilIdle() }

    private fun InvitationListViewModel.shown(): List<Invitation> = (uiState.value.content as Stat.Ready).value

    @Test
    fun `without access it says so`() = runTest(mainDispatcher.dispatcher) {
        repository.pages[0] = ApiResult.Failure(AppError.Forbidden(null))

        assertEquals(Stat.NoAccess, list().uiState.value.content)
    }

    @Test
    fun `older invitations go under the newer, each once`() = runTest(mainDispatcher.dispatcher) {
        repository.pages[0] = invitationPage("a", "b", isLast = false)
        repository.pages[1] = invitationPage("b", "c")
        val viewModel = list()
        assertTrue(viewModel.uiState.value.canLoadMore)
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "c"), viewModel.shown().map { it.id })
        assertFalse(viewModel.uiState.value.canLoadMore)
    }

    @Test
    fun `coming back shows a new invitation and keeps the older ones`() = runTest(mainDispatcher.dispatcher) {
        repository.pages[0] = invitationPage("a", "b", isLast = false)
        repository.pages[1] = invitationPage("c")
        val viewModel = list()
        viewModel.loadMore()
        advanceUntilIdle()
        repository.pages[0] = invitationPage("new", "a", isLast = false)
        viewModel.onShown()
        advanceUntilIdle()

        assertEquals(listOf("new", "a", "b", "c"), viewModel.shown().map { it.id })
        assertFalse(viewModel.uiState.value.canLoadMore)
    }

    @Test
    fun `a failed refresh keeps the list`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = list()
        repository.pages.clear()
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(2, viewModel.shown().size)
        assertFalse(viewModel.uiState.value.refreshing)
    }

    @Test
    fun `a revoked invitation changes in place`() = runTest(mainDispatcher.dispatcher) {
        repository.revokeResult = ApiResult.Success(invitation("b", InvitationStatus.Revoked))
        val viewModel = list()
        viewModel.revoke(viewModel.shown()[1])
        assertEquals("b", viewModel.uiState.value.busyId)
        advanceUntilIdle()

        assertEquals(listOf(InvitationStatus.Pending, InvitationStatus.Revoked), viewModel.shown().map { it.status })
        assertEquals(InvitationNotice.Revoked("b@example.com"), viewModel.uiState.value.notice)
        assertNull(viewModel.uiState.value.busyId)
    }

    @Test
    fun `one accepted meanwhile can't be sent again, and the list catches up`() = runTest(mainDispatcher.dispatcher) {
        val refused = AppError.Validation("This invitation is ACCEPTED and cannot be resent")
        repository.resendResult = ApiResult.Failure(refused)
        val viewModel = list()
        repository.pages[0] = invitationPage("b")
        viewModel.resend(viewModel.shown()[0])
        advanceUntilIdle()

        assertEquals(InvitationNotice.Failed(refused), viewModel.uiState.value.notice)
        assertEquals(listOf("b"), viewModel.shown().map { it.id })
    }
}
