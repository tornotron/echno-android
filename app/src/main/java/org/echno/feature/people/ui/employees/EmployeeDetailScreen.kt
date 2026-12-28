package org.echno.feature.people.ui.employees

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.echno.R
import org.echno.core.designsystem.component.DetailCard
import org.echno.core.designsystem.component.DetailRow
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.RowActionButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.SectionHeader
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.ContactLauncher
import org.echno.core.ui.messageRes
import org.echno.core.ui.rememberContactLauncher
import org.echno.feature.people.domain.Employee
import org.echno.feature.people.domain.EmployeeDetail
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.people.ui.InitialsAvatar
import org.echno.feature.people.ui.departmentText
import org.echno.feature.people.ui.jobText
import org.echno.feature.people.ui.labelRes
import org.echno.feature.people.ui.tone

@Composable
fun EmployeeDetailScreen(
    employeeId: Long,
    onBack: () -> Unit,
    onManageRoles: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EmployeeDetailViewModel =
        hiltViewModel<EmployeeDetailViewModel, EmployeeDetailViewModel.Factory>(creationCallback = { it.create(employeeId) })
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    EmployeeDetailContent(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::retry,
        onManageRoles = onManageRoles,
        modifier = modifier
    )
}

/**
 * One employee: who they are and their status, then their work, how to reach them (with Call and Email
 * where the device can), and about them. Only what is recorded is shown. Manage Roles is for those who may
 * open Roles & Permissions.
 */
@Composable
fun EmployeeDetailContent(
    uiState: EmployeeDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onManageRoles: () -> Unit,
    modifier: Modifier = Modifier,
    contacts: ContactLauncher = rememberContactLauncher()
) {
    val title = (uiState as? EmployeeDetailUiState.Loaded)?.detail?.employee?.name ?: stringResource(R.string.people_section_employees)
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(title, modifier = Modifier.widthIn(max = MaxWidth), onBack = onBack)
            Box(Modifier.weight(1f)) {
                when (uiState) {
                    EmployeeDetailUiState.Loading -> LoadingState()
                    is EmployeeDetailUiState.Error ->
                        ErrorState(
                            title = stringResource(R.string.people_employee_error_title),
                            message = stringResource(uiState.error.messageRes()),
                            onRetry = onRetry
                        )
                    is EmployeeDetailUiState.Loaded ->
                        EmployeeDetails(uiState.detail, contacts, onManageRoles.takeIf { uiState.canSeeRoles })
                }
            }
        }
    }
}

@Composable
private fun EmployeeDetails(detail: EmployeeDetail, contacts: ContactLauncher, onManageRoles: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = MaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            IdentityCard(detail.employee)
            if (onManageRoles != null) {
                OutlineButton(
                    stringResource(R.string.people_employee_manage_roles),
                    onClick = onManageRoles,
                    modifier = Modifier.fillMaxWidth(),
                    height = 52.dp,
                    icon = painterResource(R.drawable.ic_shield)
                )
            }
            val employee = detail.employee
            val work =
                listOfNotNull(
                    employee.code?.let { InfoRow(stringResource(R.string.people_employee_code), it) },
                    employee.designation?.let { InfoRow(stringResource(R.string.people_employee_designation), it) },
                    employee.department?.let { InfoRow(stringResource(R.string.people_employee_department), departmentText(it)) },
                    detail.joiningDate?.let { InfoRow(stringResource(R.string.people_employee_joined), it.format(joinedFormat())) },
                    detail.managerName?.let { InfoRow(stringResource(R.string.people_employee_manager), it) }
                )
            val contact =
                listOfNotNull(
                    detail.email?.let { email ->
                        InfoRow(
                            stringResource(R.string.people_employee_email),
                            email,
                            action = stringResource(R.string.people_employee_email_action).takeIf { contacts.canEmail },
                            actionDescription = stringResource(R.string.people_employee_email_description, email),
                            onAction = { contacts.email(email) }
                        )
                    },
                    detail.phone?.let { phone ->
                        InfoRow(
                            stringResource(R.string.people_employee_phone),
                            phone,
                            action = stringResource(R.string.people_employee_call).takeIf { contacts.canDial },
                            actionDescription = stringResource(R.string.people_employee_call_description, phone),
                            onAction = { contacts.dial(phone) }
                        )
                    }
                )
            val about =
                listOfNotNull(
                    detail.gender?.let { InfoRow(stringResource(R.string.people_employee_gender), it.asWord()) },
                    detail.bloodGroup?.let { InfoRow(stringResource(R.string.people_employee_blood_group), it) },
                    detail.qualification?.let { InfoRow(stringResource(R.string.people_employee_qualification), it) },
                    detail.experienceYears?.let {
                        InfoRow(
                            stringResource(R.string.people_employee_experience),
                            pluralStringResource(R.plurals.people_employee_experience_years, it, it)
                        )
                    },
                    detail.skills.takeIf { it.isNotEmpty() }?.let {
                        InfoRow(stringResource(R.string.people_employee_skills), it.joinToString(", "))
                    }
                )
            DetailSection(stringResource(R.string.people_employee_section_work), work)
            DetailSection(stringResource(R.string.people_employee_section_contact), contact)
            DetailSection(stringResource(R.string.people_employee_section_about), about)
            if (work.isEmpty() && contact.isEmpty() && about.isEmpty()) {
                Text(
                    stringResource(R.string.people_employee_nothing_more),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** A label and its value, with an optional action on the right ("Call"). A null [action] offers none. */
private data class InfoRow(
    val label: String,
    val value: String,
    val action: String? = null,
    val actionDescription: String? = null,
    val onAction: () -> Unit = {}
)

/** A section's title over a card of its rows; nothing when it has none. */
@Composable
private fun DetailSection(title: String, rows: List<InfoRow>) {
    if (rows.isEmpty()) return
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title)
        DetailCard {
            rows.forEachIndexed { index, row ->
                val action = row.action
                DetailRow(
                    row.label,
                    row.value,
                    showRule = index < rows.lastIndex,
                    action =
                    if (action != null) {
                        { RowActionButton(action, row.actionDescription.orEmpty(), row.onAction) }
                    } else {
                        null
                    }
                )
            }
        }
    }
}

/** Initials, the name, the job and department, and the status, in a white card. */
@Composable
private fun IdentityCard(employee: Employee) {
    Surface(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InitialsAvatar(employee.name, size = 56.dp, style = MaterialTheme.typography.titleMedium)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(employee.name, style = MaterialTheme.typography.titleLarge)
                jobText(employee.designation, employee.department)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                employee.status?.let { Tag(stringResource(it.labelRes()), Modifier.padding(top = 4.dp), tone = it.tone()) }
            }
        }
    }
}

/** "MALE" as "Male": the backend keeps some choices in capitals. */
private fun String.asWord(): String = lowercase(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }

private fun joinedFormat(): DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

private val MaxWidth = 640.dp

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmployeeDetailPreview() {
    EchnoTheme {
        EmployeeDetailContent(
            EmployeeDetailUiState.Loaded(
                EmployeeDetail(
                    employee = Employee(1, "Arjun Joseph", "EMP-001", "Site Engineer", "Civil", EmployeeStatus.Active, null),
                    email = "arjun.joseph@example.com",
                    phone = "9847012345",
                    joiningDate = LocalDate.of(2024, 6, 3),
                    managerId = 7,
                    managerName = "Asha Menon",
                    gender = "MALE",
                    bloodGroup = "O+",
                    qualification = "B.Tech Civil",
                    experienceYears = 6,
                    skills = listOf("AutoCAD", "Estimation")
                ),
                canSeeRoles = true
            ),
            onBack = {},
            onRetry = {},
            onManageRoles = {}
        )
    }
}
