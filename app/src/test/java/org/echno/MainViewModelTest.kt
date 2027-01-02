package org.echno

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.echno.core.auth.FakeSessionStore
import org.echno.core.auth.FakeTokenService
import org.echno.core.auth.SessionManager
import org.echno.core.auth.SessionState
import org.echno.core.auth.StoredSession
import org.echno.core.auth.accessTokenWithGroups
import org.echno.core.auth.tokens
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.session.SelectedOrganization
import org.echno.core.testing.MainDispatcherRule
import org.echno.feature.organization.data.OrganizationRepository
import org.echno.feature.organization.domain.Organization
import org.echno.feature.project.MutableClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MainViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeMemberships()
    private val clock = MutableClock()
    private val store = FakeSessionStore(StoredSession(tokens(accessTokenWithGroups("/org-5")), organizationId = 5))
    private lateinit var session: SessionManager

    private fun TestScope.viewModel(): MainViewModel {
        session = SessionManager(store, FakeTokenService(), SelectedOrganization(), clock, backgroundScope)
        return MainViewModel(session, repository, clock).also { runCurrent() }
    }

    @Test
    fun `an organization the user was removed from is left for the picker`() = runTest {
        repository.answerWith(7)

        viewModel()

        assertEquals(SessionState.SignedIn(null), session.state.value)
        assertEquals(null, store.stored.organizationId)
    }

    @Test
    fun `an organization the user still belongs to stays`() = runTest {
        repository.answerWith(5)

        viewModel()

        assertEquals(SessionState.SignedIn(5), session.state.value)
    }

    @Test
    fun `offline, the user stays where they were`() = runTest {
        repository.result = ApiResult.Failure(AppError.Network)

        viewModel()

        assertEquals(SessionState.SignedIn(5), session.state.value)
    }

    @Test
    fun `being removed while the app is away is noticed on coming back`() = runTest {
        repository.answerWith(5)
        val viewModel = viewModel()
        repository.answerWith(7)

        // Back at once: too soon to ask again.
        viewModel.onAppStarted()
        runCurrent()
        assertEquals(1, repository.requests)

        clock.advanceBy(MainViewModel.CHECK_AGAIN_AFTER_MS)
        viewModel.onAppStarted()
        runCurrent()

        assertEquals(SessionState.SignedIn(null), session.state.value)
    }

    @Test
    fun `launching asks once, though the app also comes to the front then`() = runTest {
        repository.answerWith(5)
        val answer = CompletableDeferred<ApiResult<List<Organization>>>()
        repository.pending = answer
        session = SessionManager(store, FakeTokenService(), SelectedOrganization(), clock, backgroundScope)
        val viewModel = MainViewModel(session, repository, clock)

        viewModel.onAppStarted() // before the stored session is read
        runCurrent()
        viewModel.onAppStarted() // while the answer is awaited
        runCurrent()

        assertEquals(1, repository.requests)
    }

    @Test
    fun `a check that failed is repeated on coming back, however soon`() = runTest {
        repository.result = ApiResult.Failure(AppError.Network)
        val viewModel = viewModel()
        repository.answerWith(7)

        viewModel.onAppStarted()
        runCurrent()

        assertEquals(SessionState.SignedIn(null), session.state.value)
    }

    @Test
    fun `an answer about an organization already left changes nothing`() = runTest {
        repository.answerWith(5)
        val viewModel = viewModel()
        val late = CompletableDeferred<ApiResult<List<Organization>>>()
        repository.pending = late
        clock.advanceBy(MainViewModel.CHECK_AGAIN_AFTER_MS)
        viewModel.onAppStarted()
        runCurrent()

        repository.answerWith(5, 7)
        session.selectOrganization(7)
        runCurrent()
        late.complete(ApiResult.Success(listOf(organization(5))))
        runCurrent()

        assertEquals(SessionState.SignedIn(7), session.state.value)
        assertTrue(viewModel.canSwitchOrganization.value)
    }

    @Test
    fun `switching is offered when the server lists several, whatever the token says`() = runTest {
        repository.answerWith(5, 7)

        assertTrue(viewModel().canSwitchOrganization.value)
    }

    @Test
    fun `switching isn't offered when the others are inactive`() = runTest {
        repository.result = ApiResult.Success(listOf(organization(5), organization(7, isActive = false)))

        assertFalse(viewModel().canSwitchOrganization.value)
    }

    @Test
    fun `switching is offered out of an organization that became inactive`() = runTest {
        repository.result = ApiResult.Success(listOf(organization(5, isActive = false), organization(7)))

        assertTrue(viewModel().canSwitchOrganization.value)
    }

    @Test
    fun `switching isn't offered for a membership only the token still lists`() = runTest {
        store.stored = StoredSession(tokens(accessTokenWithGroups("/org-5", "/org-7")), organizationId = 5)
        repository.answerWith(5)

        assertFalse(viewModel().canSwitchOrganization.value)
    }

    @Test
    fun `until the server answers, the token decides whether switching is offered`() = runTest {
        store.stored = StoredSession(tokens(accessTokenWithGroups("/org-5", "/org-7")), organizationId = 5)
        repository.result = ApiResult.Failure(AppError.Network)

        assertTrue(viewModel().canSwitchOrganization.value)
    }

    @Test
    fun `signing out forgets the organizations`() = runTest {
        repository.answerWith(5, 7)
        val viewModel = viewModel()

        viewModel.signOut()
        runCurrent()

        assertFalse(viewModel.canSwitchOrganization.value)
    }
}

private fun organization(id: Long, isActive: Boolean = true) = Organization(id, "Organization $id", address = null, isActive = isActive)

private class FakeMemberships : OrganizationRepository {
    var result: ApiResult<List<Organization>> = ApiResult.Success(emptyList())

    /** Set to hold the next request in flight until completed. */
    var pending: CompletableDeferred<ApiResult<List<Organization>>>? = null
    var requests = 0

    fun answerWith(vararg ids: Long) {
        result = ApiResult.Success(ids.map { organization(it) })
    }

    override suspend fun getMyOrganizations(memberOf: List<Long>): ApiResult<List<Organization>> {
        requests++
        val held = pending
        pending = null
        return held?.await() ?: result
    }
}
