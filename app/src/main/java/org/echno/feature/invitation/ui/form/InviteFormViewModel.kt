package org.echno.feature.invitation.ui.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.map
import org.echno.core.ui.Stat
import org.echno.core.ui.after
import org.echno.feature.invitation.data.InvitationRepository
import org.echno.feature.invitation.domain.NewInvitation
import org.echno.feature.invitation.domain.Shift
import org.echno.feature.people.data.PeopleRepository
import org.echno.feature.people.domain.Department
import org.echno.feature.people.domain.Employee
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.roles.data.RoleLoader
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.ProjectName

/** What the form holds. [salary] as typed. */
data class InviteDraft(
    val joiningDate: LocalDate,
    val email: String = "",
    val designation: String = "",
    val department: Department? = null,
    val manager: Employee? = null,
    val employeeCode: String = "",
    val shift: Shift? = null,
    val status: EmployeeStatus = EmployeeStatus.Active,
    val salary: String = "",
    val roles: List<HeldRole> = emptyList()
)

enum class InviteField { Email, Designation, Department, Manager, Salary }

enum class InviteFieldError { Required, EmailFormat, TooShort, Amount }

/** The roles the user may give, and the projects to give them on (null when those couldn't be read). */
data class InviteRoles(val assignable: List<OrgRole>, val projects: List<ProjectName>?)

/** Looking for the person to report to: what is typed, and the active employees it finds. */
data class ManagerSearch(val query: String = "", val results: Stat<List<Employee>> = Stat.Loading)

/**
 * The invite form. [roles] is [Stat.NoAccess] for someone who may invite but not read roles (an HR Admin, as the
 * backend sets that role up). [managerRequired] until it turns out nobody is there to report to. [done] once
 * the invitation is recorded.
 */
data class InviteFormUiState(
    val initial: InviteDraft,
    val draft: InviteDraft = initial,
    val errors: Map<InviteField, InviteFieldError> = emptyMap(),
    val managers: ManagerSearch = ManagerSearch(),
    val managerRequired: Boolean = true,
    val roles: Stat<InviteRoles> = Stat.Loading,
    val shifts: Stat<List<Shift>> = Stat.Loading,
    val sending: Boolean = false,
    val sendError: AppError? = null,
    val done: Boolean = false
) {
    val hasChanges: Boolean get() = draft != initial
}

/**
 * Add Employee: an invitation by email, with the job and roles the person gets once they accept. What the
 * pickers offer loads on its own, so shifts or roles that fail don't hold up the invitation.
 */
@HiltViewModel
class InviteFormViewModel @Inject constructor(
    private val invitations: InvitationRepository,
    private val people: PeopleRepository,
    private val roleLoader: RoleLoader
) : ViewModel() {
    private val _uiState = MutableStateFlow(InviteFormUiState(InviteDraft(joiningDate = LocalDate.now())))
    val uiState: StateFlow<InviteFormUiState> = _uiState.asStateFlow()

    private var managerJob: Job? = null

    init {
        loadManagers(delayFirst = false)
        loadRoles()
        loadShifts()
    }

    fun setEmail(email: String) = edit(InviteField.Email) { it.copy(email = email.take(EMAIL_MAX)) }

    fun setDesignation(designation: String) = edit(InviteField.Designation) { it.copy(designation = designation.take(DESIGNATION_MAX)) }

    fun setDepartment(department: Department) = edit(InviteField.Department) { it.copy(department = department) }

    fun setManager(manager: Employee) = edit(InviteField.Manager) { it.copy(manager = manager) }

    fun setJoiningDate(date: LocalDate) = edit { it.copy(joiningDate = date) }

    fun setEmployeeCode(code: String) = edit { it.copy(employeeCode = code.take(CODE_MAX)) }

    fun setShift(shift: Shift?) = edit { it.copy(shift = shift) }

    fun setStatus(status: EmployeeStatus) = edit { it.copy(status = status) }

    fun setSalary(salary: String) =
        edit(InviteField.Salary) { it.copy(salary = salary.filter { char -> char in '0'..'9' || char == '.' }.take(SALARY_MAX)) }

    /** Gives a role on one project or, with none, across the organization. Giving it twice changes nothing. */
    fun addRole(roleId: String, projectId: Long?) = edit { it.copy(roles = (it.roles + HeldRole(roleId, projectId)).distinct()) }

    fun removeRole(held: HeldRole) = edit { it.copy(roles = it.roles - held) }

    fun searchManagers(query: String) {
        val searchChanged = query.trim() != _uiState.value.managers.query.trim()
        _uiState.update { it.copy(managers = it.managers.copy(query = query)) }
        if (searchChanged) loadManagers(delayFirst = true)
    }

    fun retryManagers() = loadManagers(delayFirst = false)

    fun retryRoles() {
        _uiState.update { it.copy(roles = Stat.Loading) }
        loadRoles()
    }

    fun retryShifts() {
        _uiState.update { it.copy(shifts = Stat.Loading) }
        loadShifts()
    }

    fun send() {
        val state = _uiState.value
        if (state.sending || state.done) return
        val errors = state.draft.errors(state.managerRequired)
        _uiState.update { it.copy(errors = errors, sendError = null, sending = errors.isEmpty()) }
        if (errors.isNotEmpty()) return
        viewModelScope.launch {
            val result = invitations.invite(state.draft.toInvitation())
            _uiState.update {
                when (result) {
                    is ApiResult.Success -> it.copy(sending = false, done = true)
                    is ApiResult.Failure -> it.copy(sending = false, sendError = result.error)
                }
            }
        }
    }

    /** Changes the draft, and clears the error of the [field] changed. */
    private fun edit(field: InviteField? = null, change: (InviteDraft) -> InviteDraft) = _uiState.update { state ->
        if (state.sending) {
            state
        } else {
            state.copy(draft = change(state.draft), errors = state.errors.filterKeys { it != field }, sendError = null)
        }
    }

    /** The first active employees by name, or those the search finds. [delayFirst] waits for typing to pause. */
    private fun loadManagers(delayFirst: Boolean) {
        managerJob?.cancel()
        _uiState.update { it.copy(managers = it.managers.copy(results = Stat.Loading)) }
        managerJob =
            viewModelScope.launch {
                if (delayFirst) delay(SEARCH_DELAY_MS)
                val query = _uiState.value.managers.query.trim()
                val result = people.getEmployees(page = 0, pageSize = MANAGER_COUNT, search = query, status = EmployeeStatus.Active)
                _uiState.update { state ->
                    // The backend takes someone without a manager only while there is no active employee at all.
                    val nobody = query.isEmpty() && result is ApiResult.Success && result.data.employees.isEmpty()
                    state.copy(
                        managers = state.managers.copy(results = Stat.Loading.after(result.map { it.employees }, keep = false)),
                        managerRequired = state.managerRequired && !nobody
                    )
                }
            }
    }

    private fun loadRoles() {
        viewModelScope.launch {
            val result = fetchRoles()
            _uiState.update { it.copy(roles = it.roles.after(result, keep = false)) }
        }
    }

    private suspend fun fetchRoles(): ApiResult<InviteRoles> = coroutineScope {
        val projects = async { roleLoader.projects() }
        when (val directory = roleLoader.directory()) {
            is ApiResult.Success -> directory.map { InviteRoles(it.roles.filter(it::canInviteWith), projects.await()) }
            is ApiResult.Failure -> {
                projects.cancel()
                directory
            }
        }
    }

    private fun loadShifts() {
        viewModelScope.launch {
            val result = invitations.getShifts()
            _uiState.update { it.copy(shifts = it.shifts.after(result, keep = false)) }
        }
    }

    companion object {
        /** The backend's limits, for the fields it limits. */
        const val EMAIL_MAX = 320
        const val DESIGNATION_MIN = 3
        const val DESIGNATION_MAX = 50
        const val CODE_MAX = 50
        const val SALARY_MAX = 15

        const val MANAGER_COUNT = 50

        /** How long typing has to pause before the search goes out. */
        const val SEARCH_DELAY_MS = 350L
    }
}

private val emailPattern = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

private fun InviteDraft.errors(managerRequired: Boolean): Map<InviteField, InviteFieldError> = buildMap {
    val address = email.trim()
    when {
        address.isEmpty() -> put(InviteField.Email, InviteFieldError.Required)
        !emailPattern.matches(address) -> put(InviteField.Email, InviteFieldError.EmailFormat)
    }
    val job = designation.trim()
    when {
        job.isEmpty() -> put(InviteField.Designation, InviteFieldError.Required)
        job.length < InviteFormViewModel.DESIGNATION_MIN -> put(InviteField.Designation, InviteFieldError.TooShort)
    }
    if (department == null) put(InviteField.Department, InviteFieldError.Required)
    if (manager == null && managerRequired) put(InviteField.Manager, InviteFieldError.Required)
    if (salary.isNotEmpty() && salary.toDoubleOrNull() == null) put(InviteField.Salary, InviteFieldError.Amount)
}

private fun InviteDraft.toInvitation() = NewInvitation(
    email = email.trim(),
    designation = designation.trim(),
    department = department?.apiValue.orEmpty(),
    managerId = manager?.id,
    joiningDate = joiningDate,
    employeeCode = employeeCode.trim().ifEmpty { null },
    shiftId = shift?.id,
    status = status,
    salary = salary.toDoubleOrNull(),
    roles = roles
)
