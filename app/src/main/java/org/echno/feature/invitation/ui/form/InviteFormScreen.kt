package org.echno.feature.invitation.ui.form

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.echno.R
import org.echno.core.designsystem.component.Banner
import org.echno.core.designsystem.component.BannerKind
import org.echno.core.designsystem.component.ChoiceTrack
import org.echno.core.designsystem.component.FormField
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.PageHeader
import org.echno.core.designsystem.component.PrimaryButton
import org.echno.core.designsystem.component.SectionHeader
import org.echno.core.designsystem.component.SelectField
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.core.ui.currentLayoutWidth
import org.echno.core.ui.explained
import org.echno.core.ui.messageRes
import org.echno.feature.invitation.domain.Shift
import org.echno.feature.people.domain.Department
import org.echno.feature.people.domain.Employee
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.people.ui.labelRes
import org.echno.feature.roles.domain.AssignableRole
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.ui.AddRoleSheet
import org.echno.feature.roles.ui.DiscardDialog
import org.echno.feature.roles.ui.HeldRoleCard
import org.echno.feature.roles.ui.MutedText
import org.echno.feature.roles.ui.placeText

data class InviteFormActions(
    val onClose: () -> Unit = {},
    val onSend: () -> Unit = {},
    val onEmailChange: (String) -> Unit = {},
    val onDesignationChange: (String) -> Unit = {},
    val onDepartmentChange: (Department) -> Unit = {},
    val onManagerChange: (Employee) -> Unit = {},
    val onSearchManagers: (String) -> Unit = {},
    val onRetryManagers: () -> Unit = {},
    /** A role's id and the project to give it on, null for the whole organization. */
    val onAddRole: (String, Long?) -> Unit = { _, _ -> },
    val onRemoveRole: (HeldRole) -> Unit = {},
    val onRetryRoles: () -> Unit = {},
    val onJoiningDateChange: (LocalDate) -> Unit = {},
    val onEmployeeCodeChange: (String) -> Unit = {},
    val onShiftChange: (Shift?) -> Unit = {},
    val onRetryShifts: () -> Unit = {},
    val onStatusChange: (EmployeeStatus) -> Unit = {},
    val onSalaryChange: (String) -> Unit = {}
)

/** [onClose] leaves without inviting anyone; [onSent] once the invitation is recorded. */
@Composable
fun InviteFormScreen(
    onClose: () -> Unit,
    onSent: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InviteFormViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnSent by rememberUpdatedState(onSent)
    LaunchedEffect(uiState.done) { if (uiState.done) currentOnSent() }
    InviteFormContent(
        uiState = uiState,
        actions =
        InviteFormActions(
            onClose = onClose,
            onSend = viewModel::send,
            onEmailChange = viewModel::setEmail,
            onDesignationChange = viewModel::setDesignation,
            onDepartmentChange = viewModel::setDepartment,
            onManagerChange = viewModel::setManager,
            onSearchManagers = viewModel::searchManagers,
            onRetryManagers = viewModel::retryManagers,
            onAddRole = viewModel::addRole,
            onRemoveRole = viewModel::removeRole,
            onRetryRoles = viewModel::retryRoles,
            onJoiningDateChange = viewModel::setJoiningDate,
            onEmployeeCodeChange = viewModel::setEmployeeCode,
            onShiftChange = viewModel::setShift,
            onRetryShifts = viewModel::retryShifts,
            onStatusChange = viewModel::setStatus,
            onSalaryChange = viewModel::setSalary
        ),
        modifier = modifier
    )
}

/**
 * Add Employee: who to invite and the job they will have, the roles to give them, and the rest of the job
 * folded away under More Details. Send Invitation and Cancel stay along the bottom. Leaving with something
 * filled in asks first.
 */
@Composable
fun InviteFormContent(
    uiState: InviteFormUiState,
    actions: InviteFormActions,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    var confirmDiscard by remember { mutableStateOf(false) }
    val leave: () -> Unit = {
        when {
            uiState.sending -> Unit
            uiState.hasChanges -> confirmDiscard = true
            else -> actions.onClose()
        }
    }
    BackHandler(enabled = uiState.sending || uiState.hasChanges, onBack = leave)

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        // The header pads itself below the status bar; the bottom bar handles the keyboard and navigation bar.
        contentWindowInsets = WindowInsets(0),
        topBar = {
            PageHeader(
                title = stringResource(R.string.people_add_employee),
                backLabel = stringResource(R.string.action_cancel),
                backIcon = painterResource(R.drawable.ic_close),
                onBack = leave,
                compact = layoutWidth != LayoutWidth.Expanded,
                subtitle = stringResource(R.string.invite_subtitle)
            )
        },
        bottomBar = { SendBar(uiState, onSend = actions.onSend, onCancel = leave) }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            Form(uiState, actions)
        }
    }
    if (confirmDiscard) {
        DiscardDialog(
            onDiscard = {
                confirmDiscard = false
                actions.onClose()
            },
            onDismiss = { confirmDiscard = false }
        )
    }
}

/** What is being chosen, in a sheet or dialog over the form. */
private enum class Picking { Department, Manager, Role, JoiningDate, Shift }

@Composable
private fun Form(uiState: InviteFormUiState, actions: InviteFormActions) {
    var picking by rememberSaveable { mutableStateOf<Picking?>(null) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    val salaryWrong = InviteField.Salary in uiState.errors
    // A mistake in a folded part would leave Send doing nothing for no visible reason.
    LaunchedEffect(salaryWrong) { if (salaryWrong) moreOpen = true }

    Column(
        Modifier
            .widthIn(max = 640.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        JobFields(uiState, actions, onPick = { picking = it })
        RolesPart(uiState, actions, onAdd = { picking = Picking.Role })
        OutlineButton(
            stringResource(if (moreOpen) R.string.invite_more_hide else R.string.invite_more_show),
            onClick = { moreOpen = !moreOpen },
            modifier = Modifier.fillMaxWidth(),
            height = 48.dp
        )
        if (moreOpen) MoreFields(uiState, actions, onPick = { picking = it })
    }
    picking?.let { Picker(it, uiState, actions, onDone = { picking = null }) }
}

/** What every invitation needs. */
@Composable
private fun JobFields(uiState: InviteFormUiState, actions: InviteFormActions, onPick: (Picking) -> Unit) {
    val draft = uiState.draft
    val enabled = !uiState.sending
    FormField(
        value = draft.email,
        onValueChange = actions.onEmailChange,
        label = stringResource(R.string.invite_email),
        error = uiState.errorText(InviteField.Email),
        hint = stringResource(R.string.invite_email_hint),
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false)
    )
    FormField(
        value = draft.designation,
        onValueChange = actions.onDesignationChange,
        label = stringResource(R.string.invite_designation),
        error = uiState.errorText(InviteField.Designation),
        enabled = enabled,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
    )
    SelectField(
        value = stringResource(draft.department?.labelRes() ?: R.string.invite_department_choose),
        label = stringResource(R.string.invite_department),
        onClick = { onPick(Picking.Department) },
        error = uiState.errorText(InviteField.Department),
        enabled = enabled
    )
    SelectField(
        value = draft.manager?.name ?: stringResource(R.string.invite_manager_choose),
        label = stringResource(R.string.invite_manager),
        onClick = { onPick(Picking.Manager) },
        error = uiState.errorText(InviteField.Manager),
        hint = if (uiState.managerRequired) null else stringResource(R.string.invite_manager_none),
        enabled = enabled
    )
}

/** The roles to give, or why none can be given from here: the invitation goes out either way. */
@Composable
private fun RolesPart(uiState: InviteFormUiState, actions: InviteFormActions, onAdd: () -> Unit) {
    val enabled = !uiState.sending
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(stringResource(R.string.invite_roles_title), Modifier.padding(top = 4.dp))
        when (val roles = uiState.roles) {
            Stat.Loading -> CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
            Stat.NoAccess -> MutedText(stringResource(R.string.invite_roles_none_assignable))
            is Stat.Failed -> {
                MutedText(stringResource(R.string.invite_roles_error, stringResource(roles.error.messageRes())))
                OutlineButton(stringResource(R.string.action_retry), onClick = actions.onRetryRoles, height = 48.dp)
            }
            is Stat.Ready ->
                if (roles.value.assignable.isEmpty()) {
                    MutedText(stringResource(R.string.invite_roles_none_assignable))
                } else {
                    MutedText(stringResource(R.string.invite_roles_hint))
                    uiState.draft.roles.forEach { held ->
                        HeldRoleCard(
                            name = roles.value.assignable.firstOrNull { it.id == held.roleId }?.name ?: stringResource(R.string.roles_role),
                            place = placeText(held.projectId, roles.value.projects),
                            onRemove = { actions.onRemoveRole(held) }.takeIf { enabled }
                        )
                    }
                    OutlineButton(
                        stringResource(R.string.roles_add),
                        onClick = onAdd,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = enabled,
                        height = 52.dp,
                        icon = painterResource(R.drawable.ic_add)
                    )
                }
        }
    }
}

/** The rest of the job: all optional, or already set to what most people need. */
@Composable
private fun MoreFields(uiState: InviteFormUiState, actions: InviteFormActions, onPick: (Picking) -> Unit) {
    val draft = uiState.draft
    val enabled = !uiState.sending
    SelectField(
        value = draft.joiningDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
        label = stringResource(R.string.invite_joining_date),
        onClick = { onPick(Picking.JoiningDate) },
        enabled = enabled,
        icon = R.drawable.ic_calendar
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.invite_status), style = MaterialTheme.typography.labelMedium)
        ChoiceTrack(
            options = listOf(EmployeeStatus.Active, EmployeeStatus.Probation),
            selected = draft.status,
            onSelect = actions.onStatusChange,
            label = { stringResource(it.labelRes()) },
            enabled = enabled
        )
    }
    ShiftField(uiState, actions.onRetryShifts, onPick = { onPick(Picking.Shift) })
    FormField(
        value = draft.employeeCode,
        onValueChange = actions.onEmployeeCodeChange,
        label = stringResource(R.string.invite_employee_code),
        enabled = enabled,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false)
    )
    FormField(
        value = draft.salary,
        onValueChange = actions.onSalaryChange,
        label = stringResource(R.string.invite_salary),
        error = uiState.errorText(InviteField.Salary),
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    )
}

@Composable
private fun ShiftField(uiState: InviteFormUiState, onRetry: () -> Unit, onPick: () -> Unit) {
    val shifts = uiState.shifts
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectField(
            value = uiState.draft.shift?.name ?: stringResource(R.string.invite_shift_none),
            label = stringResource(R.string.invite_shift),
            onClick = onPick,
            hint =
            when (shifts) {
                Stat.NoAccess -> stringResource(R.string.invite_shift_no_access)
                is Stat.Failed -> stringResource(R.string.invite_shift_error, stringResource(shifts.error.messageRes()))
                else -> null
            },
            enabled = !uiState.sending && shifts is Stat.Ready
        )
        if (shifts is Stat.Failed) OutlineButton(stringResource(R.string.action_retry), onClick = onRetry, height = 48.dp)
    }
}

@Composable
private fun Picker(picking: Picking, uiState: InviteFormUiState, actions: InviteFormActions, onDone: () -> Unit) {
    when (picking) {
        Picking.Department ->
            DepartmentSheet(
                selected = uiState.draft.department,
                onSelect = {
                    actions.onDepartmentChange(it)
                    onDone()
                },
                onDismiss = onDone
            )
        Picking.Manager ->
            ManagerSheet(
                search = uiState.managers,
                selected = uiState.draft.manager,
                onQueryChange = actions.onSearchManagers,
                onRetry = actions.onRetryManagers,
                onSelect = {
                    actions.onManagerChange(it)
                    onDone()
                },
                onDismiss = onDone
            )
        Picking.Role -> {
            val roles = (uiState.roles as? Stat.Ready)?.value ?: return
            AddRoleSheet(
                roles = roles.assignable,
                projects = roles.projects,
                held = uiState.draft.roles,
                onAdd = { roleId, projectId ->
                    actions.onAddRole(roleId, projectId)
                    onDone()
                },
                onDismiss = onDone
            )
        }
        Picking.JoiningDate ->
            JoiningDatePicker(
                selected = uiState.draft.joiningDate,
                onPick = {
                    actions.onJoiningDateChange(it)
                    onDone()
                },
                onDismiss = onDone
            )
        Picking.Shift ->
            ShiftSheet(
                shifts = (uiState.shifts as? Stat.Ready)?.value.orEmpty(),
                selected = uiState.draft.shift,
                onSelect = {
                    actions.onShiftChange(it)
                    onDone()
                },
                onDismiss = onDone
            )
    }
}

/** Send Invitation and Cancel, above the keyboard, with what went wrong over them. */
@Composable
private fun SendBar(uiState: InviteFormUiState, onSend: () -> Unit, onCancel: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                Modifier.widthIn(max = 640.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                uiState.sendError?.let { Banner(stringResource(R.string.invite_send_error, it.explained()), BannerKind.Problem) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(
                        stringResource(R.string.action_cancel),
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.sending,
                        height = 52.dp
                    )
                    PrimaryButton(
                        stringResource(R.string.invite_send),
                        onClick = onSend,
                        modifier = Modifier.weight(1.4f),
                        loading = uiState.sending,
                        height = 52.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun InviteFormUiState.errorText(field: InviteField): String? = errors[field]?.let { stringResource(it.messageRes()) }

@StringRes
private fun InviteFieldError.messageRes(): Int = when (this) {
    InviteFieldError.Required -> R.string.field_error_required
    InviteFieldError.EmailFormat -> R.string.field_error_email
    InviteFieldError.TooShort -> R.string.invite_error_too_short
    InviteFieldError.Amount -> R.string.invite_error_amount
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InviteFormPreview() {
    EchnoTheme {
        InviteFormContent(
            InviteFormUiState(
                initial = InviteDraft(LocalDate.of(2026, 12, 29)),
                draft =
                InviteDraft(
                    LocalDate.of(2026, 12, 29),
                    email = "ravi.kumar@example.com",
                    designation = "Site Engineer",
                    department = Department.Construction
                ),
                errors = mapOf(InviteField.Manager to InviteFieldError.Required),
                roles = Stat.Ready(InviteRoles(listOf(AssignableRole("clerk", "Clerk", null, false)), emptyList()))
            ),
            InviteFormActions()
        )
    }
}
