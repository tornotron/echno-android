package org.echno.feature.invitation

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.testing.MainDispatcherRule
import org.echno.core.ui.Stat
import org.echno.feature.invitation.ui.form.InviteField
import org.echno.feature.invitation.ui.form.InviteFieldError
import org.echno.feature.invitation.ui.form.InviteFormViewModel
import org.echno.feature.people.FakePeopleRepository
import org.echno.feature.people.domain.Department
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.people.employee
import org.echno.feature.people.employeePage
import org.echno.feature.project.FakeProjectRepository
import org.echno.feature.roles.FakeRolesRepository
import org.echno.feature.roles.access
import org.echno.feature.roles.adminRole
import org.echno.feature.roles.data.RoleLoader
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InviteFormViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val invitations = FakeInvitationRepository()

    // Reads roles but doesn't edit them: enough to invite with the roles their own may give.
    private val people =
        FakePeopleRepository().apply {
            access = ApiResult.Success(access("team:invite", "access:read"))
            employeePages[0] = employeePage(5, 6)
        }
    private val roles =
        FakeRolesRepository(roles = listOf(role("everyone", baseline = true), adminRole("clerk", "everyone"), role("clerk"), role("other")))

    private fun TestScope.form(): InviteFormViewModel =
        InviteFormViewModel(invitations, people, RoleLoader(roles, people, FakeProjectRepository())).also { advanceUntilIdle() }

    private fun InviteFormViewModel.fillIn() {
        setEmail(" ravi@example.com ")
        setDesignation("Site Engineer")
        setDepartment(Department.Construction)
        setManager(employee(5))
    }

    @Test
    fun `sends the invitation`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = form()
        viewModel.fillIn()
        viewModel.setSalary("65,000.50")
        viewModel.addRole("clerk", null)
        viewModel.addRole("clerk", null)
        viewModel.send()
        advanceUntilIdle()

        val sent = invitations.invited.single()
        assertEquals("ravi@example.com", sent.email)
        assertEquals("construction", sent.department)
        assertEquals(5L, sent.managerId)
        assertEquals(EmployeeStatus.Active, sent.status)
        assertEquals(65000.5, sent.salary)
        assertEquals(null, sent.employeeCode)
        assertEquals(listOf(HeldRole("clerk", null)), sent.roles)
        assertTrue(viewModel.uiState.value.done)
    }

    @Test
    fun `asks for what is missing and sends nothing`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = form()
        viewModel.setEmail("ravi")
        viewModel.setDesignation("PM")
        viewModel.setSalary("1.2.3")
        viewModel.send()
        advanceUntilIdle()

        assertEquals(
            mapOf(
                InviteField.Email to InviteFieldError.EmailFormat,
                InviteField.Designation to InviteFieldError.TooShort,
                InviteField.Department to InviteFieldError.Required,
                InviteField.Manager to InviteFieldError.Required,
                InviteField.Salary to InviteFieldError.Amount
            ),
            viewModel.uiState.value.errors
        )
        assertTrue(invitations.invited.isEmpty())

        viewModel.setEmail("ravi@example.com")
        assertFalse(InviteField.Email in viewModel.uiState.value.errors)
    }

    @Test
    fun `the first employee needs no manager`() = runTest(mainDispatcher.dispatcher) {
        people.employeePages[0] = employeePage()
        val viewModel = form()
        viewModel.setEmail("ravi@example.com")
        viewModel.setDesignation("Director")
        viewModel.setDepartment(Department.Operations)
        viewModel.send()
        advanceUntilIdle()

        assertEquals(null, invitations.invited.single().managerId)
    }

    @Test
    fun `a search that finds nobody still needs a manager`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = form()
        people.employeePages[0] = employeePage()
        viewModel.searchManagers("zz")
        advanceUntilIdle()

        assertEquals("zz", people.employeeRequests.last().search)
        assertEquals(EmployeeStatus.Active, people.employeeRequests.last().status)
        assertTrue(viewModel.uiState.value.managerRequired)
    }

    @Test
    fun `offers only the roles the user may give`() = runTest(mainDispatcher.dispatcher) {
        val offered = form().uiState.value.roles

        assertEquals(listOf("clerk"), (offered as Stat.Ready).value.assignable.map { it.id })
    }

    @Test
    fun `without access to roles it still sends, with none`() = runTest(mainDispatcher.dispatcher) {
        roles.readError = AppError.Forbidden(null)
        val viewModel = form()
        assertEquals(Stat.NoAccess, viewModel.uiState.value.roles)
        viewModel.fillIn()
        viewModel.send()
        advanceUntilIdle()

        assertTrue(invitations.invited.single().roles.isEmpty())
    }

    @Test
    fun `a refusal keeps what was filled in`() = runTest(mainDispatcher.dispatcher) {
        val conflict = AppError.Conflict("This address already has an open invitation to the organization")
        invitations.inviteResult = ApiResult.Failure(conflict)
        val viewModel = form()
        viewModel.fillIn()
        viewModel.send()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(conflict, state.sendError)
        assertFalse(state.done)
        assertFalse(state.sending)
        assertEquals("Site Engineer", state.draft.designation)
    }
}
