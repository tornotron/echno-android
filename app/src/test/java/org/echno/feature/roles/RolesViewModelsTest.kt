package org.echno.feature.roles

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.testing.MainDispatcherRule
import org.echno.core.ui.Stat
import org.echno.feature.people.FakePeopleRepository
import org.echno.feature.project.FakeProjectRepository
import org.echno.feature.roles.data.RoleLoader
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.domain.RoleDetails
import org.echno.feature.roles.ui.detail.RoleDetailViewModel
import org.echno.feature.roles.ui.form.RoleFormViewModel
import org.echno.feature.roles.ui.form.RoleNameError
import org.echno.feature.roles.ui.list.RolesTab
import org.echno.feature.roles.ui.list.RolesViewModel
import org.echno.feature.roles.ui.list.matching
import org.echno.feature.roles.ui.list.usersMatching
import org.echno.feature.roles.ui.user.UserAccessViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RolesViewModelsTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val clerk = role("clerk", "Clerk", grants = setOf(grant("finance:read")))
    private val repository =
        FakeRolesRepository(
            roles = listOf(adminRole("clerk", FakeRolesRepository.NEW_ROLE), clerk),
            users = listOf(user(ME, "Asha", listOf(HeldRole("admin", null))), user(7, "Arjun"))
        )
    private val people = FakePeopleRepository().apply { access = ApiResult.Success(rolesAdmin) }
    private val loader = RoleLoader(repository, people, FakeProjectRepository())

    private fun form(roleId: String?) = RoleFormViewModel(roleId, repository, loader)

    private fun userAccess(employeeId: Long) = UserAccessViewModel(employeeId, repository, loader)

    // The list

    @Test
    fun `lists roles and people, and searches each`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = RolesViewModel(repository, loader)
        advanceUntilIdle()

        val overview = (viewModel.uiState.value.content as Stat.Ready).value
        assertTrue(viewModel.uiState.value.canCreate)
        assertEquals(listOf("clerk"), overview.directory.roles.matching("CLE").map { it.id })
        assertEquals(listOf(ME), overview.usersMatching("system admin").map { it.employeeId })
    }

    @Test
    fun `changing tab clears the search`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = RolesViewModel(repository, loader)
        viewModel.setQuery("clerk")
        viewModel.selectTab(RolesTab.Users)

        assertEquals("", viewModel.uiState.value.query)
    }

    @Test
    fun `without access the list says so`() = runTest(mainDispatcher.dispatcher) {
        repository.readError = AppError.Forbidden(null)
        val viewModel = RolesViewModel(repository, loader)
        advanceUntilIdle()

        assertEquals(Stat.NoAccess, viewModel.uiState.value.content)
        assertFalse(viewModel.uiState.value.canCreate)
    }

    // One role

    @Test
    fun `deletes a role`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = RoleDetailViewModel("clerk", repository, loader)
        advanceUntilIdle()
        viewModel.delete()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.deleted)
        assertEquals(listOf("delete"), repository.writes)
    }

    @Test
    fun `a role that couldn't be deleted stays, with the reason`() = runTest(mainDispatcher.dispatcher) {
        repository.writeErrors["delete"] = AppError.Validation("Held by 1 person")
        val viewModel = RoleDetailViewModel("clerk", repository, loader)
        advanceUntilIdle()
        viewModel.delete()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.deleted)
        assertEquals(AppError.Validation("Held by 1 person"), viewModel.uiState.value.deleteError)
    }

    // The form

    @Test
    fun `makes a role, then gives it its permissions`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = form(null)
        advanceUntilIdle()
        viewModel.setName(" Surveyor ")
        viewModel.setGrants(setOf(grant("wbs:edit")))
        viewModel.save()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.done)
        assertEquals(listOf("create", "grants"), repository.writes)
        val made = repository.roles.last()
        assertEquals(RoleDetails("Surveyor", null, null), made.details)
        assertEquals(setOf(grant("wbs:read"), grant("wbs:edit")), made.grants)
    }

    @Test
    fun `saving again after a new role was made carries on with the same one`() = runTest(mainDispatcher.dispatcher) {
        repository.writeErrors["grants"] = AppError.Network
        val viewModel = form(null)
        advanceUntilIdle()
        viewModel.setName("Surveyor")
        viewModel.setGrants(setOf(grant("wbs:read")))
        viewModel.save()
        advanceUntilIdle()

        assertEquals(AppError.Network, viewModel.uiState.value.saveError)
        assertFalse(viewModel.uiState.value.done)

        repository.writeErrors.clear()
        viewModel.save()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.done)
        assertEquals(listOf("create", "grants", "grants"), repository.writes)
    }

    @Test
    fun `sends only what changed`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = form("clerk")
        advanceUntilIdle()
        viewModel.setDescription("Keeps the books")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf("details"), repository.writes)
    }

    @Test
    fun `a name is needed, and can't be another role's`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = form(null)
        advanceUntilIdle()

        viewModel.save()
        assertEquals(RoleNameError.Required, viewModel.uiState.value.nameError)
        viewModel.setName("---")
        assertNull(viewModel.uiState.value.nameError)
        viewModel.save()
        assertEquals(RoleNameError.NeedsLetter, viewModel.uiState.value.nameError)
        viewModel.setName("clerk")
        viewModel.save()
        assertEquals(RoleNameError.Taken, viewModel.uiState.value.nameError)
        assertTrue(repository.writes.isEmpty())
    }

    @Test
    fun `doesn't save over someone else's change`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = form("clerk")
        advanceUntilIdle()
        viewModel.setName("Accounts Clerk")
        repository.roles = repository.roles.map { if (it.id == "clerk") it.copy(grants = emptySet()) else it }
        viewModel.save()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.changedElsewhere)
        assertTrue(repository.writes.isEmpty())
    }

    @Test
    fun `a role the user can't change has no form`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = form("admin")
        advanceUntilIdle()

        assertEquals(Stat.NoAccess, viewModel.uiState.value.context)
    }

    // One person

    @Test
    fun `gives a role on a project and saves the whole set`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = userAccess(7)
        advanceUntilIdle()
        viewModel.add("clerk", 3)
        viewModel.add("clerk", 3)
        assertTrue(viewModel.uiState.value.hasChanges)
        viewModel.save()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.done)
        assertEquals(listOf(HeldRole("clerk", 3)), repository.users.last().roles)
    }

    @Test
    fun `giving a role and taking it back leaves nothing to save`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = userAccess(7)
        advanceUntilIdle()
        viewModel.add("clerk", null)
        viewModel.remove(HeldRole("clerk", null))
        viewModel.save()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hasChanges)
        assertTrue(repository.writes.isEmpty())
    }

    @Test
    fun `nobody changes their own roles`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = userAccess(ME)
        advanceUntilIdle()

        val view = (viewModel.uiState.value.content as Stat.Ready).value
        assertTrue(view.isSelf)
        assertTrue(view.assignableRoles.isEmpty())
        assertFalse(view.canRemove(HeldRole("admin", null)))
    }

    @Test
    fun `a person's roles changed meanwhile aren't overwritten`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = userAccess(7)
        advanceUntilIdle()
        viewModel.add("clerk", null)
        repository.users = listOf(user(7, "Arjun", listOf(HeldRole("admin", null))))
        viewModel.save()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.changedElsewhere)
        assertTrue(repository.writes.isEmpty())
    }
}
