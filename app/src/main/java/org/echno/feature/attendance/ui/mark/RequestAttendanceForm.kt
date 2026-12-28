package org.echno.feature.attendance.ui.mark

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.echno.R
import org.echno.core.designsystem.component.Banner
import org.echno.core.designsystem.component.BannerKind
import org.echno.core.designsystem.component.OptionSheet
import org.echno.core.designsystem.component.PrimaryButton
import org.echno.core.designsystem.component.SheetOption
import org.echno.core.ui.explained
import org.echno.feature.attendance.ui.formatTime

/**
 * Asking to correct a past day: the day (today or before), the project, when the user arrived and, if
 * known, left, and why the day needs correcting. A manager decides; the times reach the record only then.
 */
@Composable
internal fun RequestFormContent(uiState: MarkAttendanceUiState, actions: MarkAttendanceActions) {
    val form = uiState.request
    var picking by rememberSaveable { mutableStateOf<RequestPicker?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.attendance_date))
        PickerField(
            form.date.format(longDate()),
            R.drawable.ic_calendar,
            onClick = { picking = RequestPicker.Date },
            enabled = !form.sending
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.attendance_project))
        PickerField(
            uiState.projects.firstOrNull { it.id == form.projectId }?.name ?: stringResource(R.string.attendance_project_choose),
            R.drawable.ic_projects,
            onClick = { picking = RequestPicker.Project },
            enabled = !form.sending
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel(stringResource(R.string.attendance_request_in))
            PickerField(
                formatTime(form.clockIn),
                R.drawable.ic_check_in,
                onClick = { picking = RequestPicker.ClockIn },
                enabled = !form.sending
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel(stringResource(R.string.attendance_request_out))
            PickerField(
                form.clockOut?.let { formatTime(it) } ?: stringResource(R.string.attendance_request_out_none),
                R.drawable.ic_sign_out,
                onClick = { picking = RequestPicker.ClockOut },
                enabled = !form.sending
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.attendance_request_reason), stringResource(R.string.attendance_required))
        TextArea(
            value = form.reason,
            onValueChange = actions.onReason,
            label = stringResource(R.string.attendance_request_reason),
            hint = stringResource(R.string.attendance_request_reason_hint),
            max = MarkAttendanceViewModel.REQUEST_REASON_MAX
        )
    }
    form.problem?.let { Banner(requestProblemText(it), BannerKind.Problem, icon = R.drawable.ic_warning) }
    if (form.sent) Banner(stringResource(R.string.attendance_request_sent), BannerKind.Good, icon = R.drawable.ic_approvals)
    PrimaryButton(
        stringResource(R.string.attendance_request_send),
        onClick = actions.onSendRequest,
        modifier = Modifier.fillMaxWidth(),
        enabled = form.projectId != null,
        loading = form.sending
    )

    when (picking) {
        RequestPicker.Date ->
            PastDatePicker(
                selected = form.date,
                today = uiState.today,
                onPick = {
                    actions.onRequestDate(it)
                    picking = null
                },
                onDismiss = { picking = null }
            )
        RequestPicker.Project ->
            OptionSheet(
                title = stringResource(R.string.attendance_project_choose),
                options = uiState.projects.map { SheetOption(it.id, it.name) },
                selected = form.projectId,
                onSelect = {
                    actions.onRequestProject(it)
                    picking = null
                },
                onDismiss = { picking = null }
            )
        RequestPicker.ClockIn ->
            TimePickerDialog(
                initial = form.clockIn,
                onPick = {
                    actions.onClockIn(it)
                    picking = null
                },
                onClear = null,
                onDismiss = { picking = null }
            )
        RequestPicker.ClockOut ->
            TimePickerDialog(
                initial = form.clockOut ?: form.clockIn.plusHours(8),
                onPick = {
                    actions.onClockOut(it)
                    picking = null
                },
                onClear = {
                    actions.onClockOut(null)
                    picking = null
                },
                onDismiss = { picking = null }
            )
        null -> Unit
    }
}

private enum class RequestPicker { Date, Project, ClockIn, ClockOut }

@Composable
private fun requestProblemText(problem: RequestProblem): String = when (problem) {
    RequestProblem.ReasonMissing -> stringResource(R.string.attendance_request_reason_missing)
    RequestProblem.OutBeforeIn -> stringResource(R.string.attendance_request_out_before_in)
    is RequestProblem.Failed -> stringResource(R.string.attendance_request_error, problem.error.explained())
}

/** The calendar, with only today and the days before it selectable. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDatePicker(selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val lastMillis = today.toUtcMillis()
    val state =
        rememberDatePickerState(
            initialSelectedDateMillis = selected.toUtcMillis(),
            selectableDates =
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= lastMillis

                override fun isSelectableYear(year: Int): Boolean = year <= today.year
            }
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
            }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    ) {
        DatePicker(state)
    }
}

/** The date picker counts days in UTC midnights. */
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** A clock face in a dialog, in the device's 12- or 24-hour style. [onClear] adds Clear, for a time that may be unknown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(initial: LocalTime, onPick: (LocalTime) -> Unit, onClear: (() -> Unit)?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state =
        rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onClear != null) TextButton(onClick = onClear) { Text(stringResource(R.string.attendance_clear)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
        text = { TimePicker(state) }
    )
}
