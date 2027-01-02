package org.echno.core.auth

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.io.IOException
import java.security.ProviderException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.core.session.SelectedOrganization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionManagerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = Instant.parse("2026-10-17T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val selectedOrganization = SelectedOrganization()
    private val tokenService = FakeTokenService()

    private fun TestScope.manager(store: SessionStore): SessionManager {
        val manager = SessionManager(store, tokenService, selectedOrganization, clock, backgroundScope)
        runCurrent() // let the stored session be read (advanceUntilIdle skips backgroundScope work)
        return manager
    }

    @Test
    fun `nothing stored means signed out`() = runTest {
        assertEquals(SessionState.SignedOut(), manager(FakeSessionStore()).state.value)
    }

    @Test
    fun `a stored session is restored with its organization`() = runTest {
        val manager = manager(FakeSessionStore(StoredSession(tokens("a1"), organizationId = 5)))

        assertEquals(SessionState.SignedIn(5), manager.state.value)
        assertEquals(5L, selectedOrganization.id.value)
        assertEquals("a1", manager.accessToken())
    }

    @Test
    fun `signing in starts without an organization`() = runTest {
        val store = FakeSessionStore(StoredSession(null, organizationId = 9))
        val manager = manager(store)

        manager.signIn(tokens("a1"))

        assertEquals(SessionState.SignedIn(null), manager.state.value)
        assertEquals(StoredSession(tokens("a1"), null), store.stored)
    }

    @Test
    fun `selecting an organization is saved and sent`() = runTest {
        val store = FakeSessionStore(StoredSession(tokens("a1"), null))
        val manager = manager(store)

        manager.selectOrganization(7)

        assertEquals(SessionState.SignedIn(7), manager.state.value)
        assertEquals(7L, store.stored.organizationId)
        assertEquals(7L, selectedOrganization.id.value)
    }

    @Test
    fun `leaving an organization doesn't undo a switch that was still being saved`() = runTest {
        val stored = FakeSessionStore(StoredSession(tokens("a1"), 5))
        val saving = CompletableDeferred<Unit>()
        val store =
            object : SessionStore by stored {
                override suspend fun saveOrganization(organizationId: Long?) {
                    saving.await()
                    stored.saveOrganization(organizationId)
                }
            }
        val manager = manager(store)

        launch { manager.selectOrganization(7) }
        runCurrent()
        launch { manager.clearOrganizationIf(5) }
        runCurrent()
        saving.complete(Unit)
        runCurrent()

        assertEquals(SessionState.SignedIn(7), manager.state.value)
        assertEquals(7L, stored.stored.organizationId)
    }

    @Test
    fun `leaving the selected organization goes back to the picker`() = runTest {
        val store = FakeSessionStore(StoredSession(tokens("a1"), 5))
        val manager = manager(store)

        manager.clearOrganizationIf(5)

        assertEquals(SessionState.SignedIn(null), manager.state.value)
        assertNull(store.stored.organizationId)
    }

    @Test
    fun `an expired access token is refreshed before use and the new one saved`() = runTest {
        val store = FakeSessionStore(StoredSession(tokens("old", expiresAt = now.epochSecond), 5))
        tokenService.refreshResult = TokenResult.Success(tokens("new"))
        val manager = manager(store)

        assertEquals("new", manager.accessToken())
        assertEquals(listOf("refresh-old"), tokenService.refreshedWith)
        assertEquals("new", store.stored.tokens?.accessToken)
    }

    @Test
    fun `refreshing memberships gets a new token even though the current one is still valid`() = runTest {
        val store = FakeSessionStore(StoredSession(tokens("a1"), null))
        tokenService.refreshResult = TokenResult.Success(tokens("a2"))
        val manager = manager(store)

        assertTrue(manager.refreshMemberships())
        assertEquals("a2", manager.accessToken())
        assertEquals("a2", store.stored.tokens?.accessToken)
    }

    @Test
    fun `refreshing memberships offline keeps the session and says so`() = runTest {
        tokenService.refreshResult = TokenResult.Failed(AppError.Network)
        val manager = manager(FakeSessionStore(StoredSession(tokens("a1"), null)))

        assertFalse(manager.refreshMemberships())
        assertEquals(SessionState.SignedIn(null), manager.state.value)
        assertEquals("a1", manager.accessToken())
    }

    @Test
    fun `clearing an expired session never erases a sign-in that came after it`() = runTest {
        val store = FakeSessionStore(StoredSession(tokens("old"), 5))
        tokenService.refreshResult = TokenResult.Rejected
        val manager = manager(store)

        manager.refreshAccessToken("old") // expired: the clear is queued, not run yet
        manager.signIn(tokens("a2"))
        runCurrent() // now the queued clear runs

        assertEquals(SessionState.SignedIn(null), manager.state.value)
        assertEquals("a2", store.stored.tokens?.accessToken)
    }

    @Test
    fun `a token another request already refreshed is reused`() = runTest {
        tokenService.refreshResult = TokenResult.Success(tokens("new"))
        val manager = manager(FakeSessionStore(StoredSession(tokens("old"), 5)))

        manager.refreshAccessToken("old")
        val second = manager.refreshAccessToken("old")

        assertEquals("new", second)
        assertEquals(1, tokenService.refreshedWith.size)
    }

    @Test
    fun `a refused refresh token ends the session`() = runTest {
        val store = FakeSessionStore(StoredSession(tokens("old"), 5))
        tokenService.refreshResult = TokenResult.Rejected
        val manager = manager(store)

        assertNull(manager.refreshAccessToken("old"))
        runCurrent()

        assertEquals(SessionState.SignedOut(sessionExpired = true), manager.state.value)
        assertNull(selectedOrganization.id.value)
        assertEquals(StoredSession(null, null), store.stored)
    }

    @Test
    fun `an unreachable Keycloak keeps the session`() = runTest {
        tokenService.refreshResult = TokenResult.Failed(AppError.Network)
        val manager = manager(FakeSessionStore(StoredSession(tokens("old"), 5)))

        assertNull(manager.refreshAccessToken("old"))

        assertEquals(SessionState.SignedIn(5), manager.state.value)
    }

    @Test
    fun `signing out clears the device and ends the Keycloak session`() = runTest {
        val store = FakeSessionStore(StoredSession(tokens("a1"), 5))
        val manager = manager(store)

        manager.signOut()
        runCurrent()

        assertEquals(SessionState.SignedOut(), manager.state.value)
        assertNull(manager.accessToken())
        assertEquals(StoredSession(null, null), store.stored)
        assertEquals(listOf("refresh-a1"), tokenService.revoked)
    }

    @Test
    fun `a full disk doesn't stop signing in, choosing an organization or signing out`() = runTest {
        val store = FakeSessionStore().apply { writeError = IOException("No space left on device") }
        val manager = manager(store)

        manager.signIn(tokens("a1"))
        assertEquals(SessionState.SignedIn(null), manager.state.value)
        assertEquals("a1", manager.accessToken())

        manager.selectOrganization(7)
        assertEquals(SessionState.SignedIn(7), manager.state.value)
        assertEquals(7L, selectedOrganization.id.value)

        manager.signOut()
        runCurrent()
        assertEquals(SessionState.SignedOut(), manager.state.value)
        assertEquals(listOf("refresh-a1"), tokenService.revoked)
    }

    @Test
    fun `a sign-out on a full disk still holds after a restart`() = runTest {
        val file = File(folder.root, "session.preferences_pb")
        val dataStore = UnreliableDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }))
        val store = EncryptedSessionStore(dataStore, FakeTokenCipher(), NetworkJson)
        val manager = manager(store)
        manager.signIn(tokens("a1"))
        manager.selectOrganization(5)

        dataStore.failWrites = true
        manager.signOut()

        val restarted = manager(store)
        assertEquals(SessionState.SignedOut(), restarted.state.value)
        assertNull(restarted.accessToken())
    }

    @Test
    fun `a session that expired on a full disk stays ended after a restart`() = runTest {
        val file = File(folder.root, "session.preferences_pb")
        val dataStore = UnreliableDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }))
        val store = EncryptedSessionStore(dataStore, FakeTokenCipher(), NetworkJson)
        val manager = manager(store)
        manager.signIn(tokens("a1"))
        tokenService.refreshResult = TokenResult.Rejected

        dataStore.failWrites = true
        assertNull(manager.refreshAccessToken("a1"))
        runCurrent()

        val restarted = manager(store)
        assertEquals(SessionState.SignedOut(), restarted.state.value)
    }

    @Test
    fun `a refreshed token is used even when the Keystore can't seal it`() = runTest {
        val store = FakeSessionStore(StoredSession(tokens("old"), 5)).apply { writeError = ProviderException("Keystore operation failed") }
        tokenService.refreshResult = TokenResult.Success(tokens("new"))
        val manager = manager(store)

        assertEquals("new", manager.refreshAccessToken("old"))
        assertEquals("new", manager.accessToken())
    }

    @Test
    fun `a failure that isn't about storage isn't hidden`() = runTest {
        val manager = manager(FakeSessionStore().apply { writeError = IllegalStateException("a bug") })

        val thrown = runCatching { manager.signIn(tokens("a1")) }.exceptionOrNull()

        assertTrue(thrown is IllegalStateException)
    }

    @Test
    fun `an expired session ends even when the disk is full`() = runTest {
        val store = FakeSessionStore(StoredSession(tokens("old"), 5)).apply { writeError = IOException("No space left on device") }
        tokenService.refreshResult = TokenResult.Rejected
        val manager = manager(store)

        assertNull(manager.refreshAccessToken("old"))
        runCurrent()

        assertEquals(SessionState.SignedOut(sessionExpired = true), manager.state.value)
    }
}
