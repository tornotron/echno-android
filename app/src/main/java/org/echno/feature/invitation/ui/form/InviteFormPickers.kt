package org.echno.feature.invitation.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.echno.R
import org.echno.core.designsystem.component.OptionSheet
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.SearchField
import org.echno.core.designsystem.component.SheetOption
import org.echno.core.ui.Stat
import org.echno.core.ui.messageRes
import org.echno.feature.invitation.domain.Shift
import org.echno.feature.people.domain.Department
import org.echno.feature.people.domain.Employee
import org.echno.feature.people.ui.InitialsAvatar
import org.echno.feature.people.ui.jobText
import org.echno.feature.people.ui.labelRes
import org.echno.feature.roles.ui.MutedText

// What the invite form's fields open to choose from.

@Composable
internal fun DepartmentSheet(selected: Department?, onSelect: (Department) -> Unit, onDismiss: () -> Unit) {
    OptionSheet(
        title = stringResource(R.string.invite_department_choose),
        options = Department.forInvitations.map { SheetOption(it.ordinal.toLong(), stringResource(it.labelRes())) },
        selected = selected?.ordinal?.toLong(),
        onSelect = { onSelect(Department.entries[it.toInt()]) },
        onDismiss = onDismiss
    )
}

/** "No shift", then each shift with its hours. */
@Composable
internal fun ShiftSheet(shifts: List<Shift>, selected: Shift?, onSelect: (Shift?) -> Unit, onDismiss: () -> Unit) {
    OptionSheet(
        title = stringResource(R.string.invite_shift),
        options =
        listOf(SheetOption(NO_SHIFT, stringResource(R.string.invite_shift_none))) +
            shifts.map { SheetOption(it.id, it.name, shiftHours(it)) },
        selected = selected?.id ?: NO_SHIFT,
        onSelect = { id -> onSelect(shifts.firstOrNull { it.id == id }) },
        onDismiss = onDismiss
    )
}

@Composable
private fun shiftHours(shift: Shift): String? {
    val start = shift.start ?: return null
    val end = shift.end ?: return null
    return stringResource(R.string.invite_shift_hours, start.inWords(), end.inWords())
}

private fun LocalTime.inWords(): String = format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** Who the person will report to: a search by name over the organization's active employees. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManagerSheet(
    search: ManagerSearch,
    selected: Employee?,
    onQueryChange: (String) -> Unit,
    onRetry: () -> Unit,
    onSelect: (Employee) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        // A fixed height, so the sheet doesn't jump as the results change under the search.
        Column(
            Modifier.fillMaxHeight(0.85f).navigationBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.invite_manager_choose),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge
            )
            SearchField(search.query, onQueryChange, stringResource(R.string.people_employees_search))
            when (val results = search.results) {
                Stat.Loading ->
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                Stat.NoAccess -> MutedText(stringResource(R.string.people_employees_no_access_message))
                is Stat.Failed -> {
                    MutedText(stringResource(R.string.invite_manager_error, stringResource(results.error.messageRes())))
                    OutlineButton(stringResource(R.string.action_retry), onClick = onRetry, height = 48.dp)
                }
                is Stat.Ready ->
                    if (results.value.isEmpty()) {
                        MutedText(
                            stringResource(if (search.query.isBlank()) R.string.invite_manager_none else R.string.invite_manager_empty)
                        )
                    } else {
                        LazyColumn(Modifier.weight(1f).selectableGroup()) {
                            items(results.value, key = { it.id }) { employee ->
                                ManagerRow(employee, selected = employee.id == selected?.id, onSelect = { onSelect(employee) })
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun ManagerRow(employee: Employee, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 60.dp)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InitialsAvatar(employee.name, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text(employee.name, style = MaterialTheme.typography.bodyLarge)
            jobText(employee.designation, employee.department)?.let { MutedText(it) }
        }
        RadioButton(selected, onClick = null)
    }
}

/** Any day: people are invited before they start, or once they already have. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JoiningDatePicker(selected: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // The date picker counts days in UTC midnights.
    val state = rememberDatePickerState(initialSelectedDateMillis = selected.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val day = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    if (day != null) onPick(day) else onDismiss()
                }
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    ) {
        DatePicker(state)
    }
}

/** Stands for "No shift" among the shifts' ids, which start at 1. */
private const val NO_SHIFT = 0L
