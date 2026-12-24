package org.echno.feature.attendance.ui.approvals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.echno.R
import org.echno.core.designsystem.component.ChoiceTrack
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.FilledButton
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.component.formFieldColors
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.Stat
import org.echno.core.ui.messageRes
import org.echno.feature.attendance.domain.AttendanceDay
import org.echno.feature.attendance.domain.Correction
import org.echno.feature.attendance.ui.actionRes
import org.echno.feature.attendance.ui.distanceText
import org.echno.feature.attendance.ui.doneRes
import org.echno.feature.attendance.ui.explained
import org.echno.feature.attendance.ui.formatTime
import org.echno.feature.attendance.ui.mark.Banner
import org.echno.feature.attendance.ui.mark.BannerKind
import org.echno.feature.attendance.ui.mark.longDate

@Composable
fun AttendanceApprovalsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AttendanceApprovalsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AttendanceApprovalsContent(
        uiState = uiState,
        actions =
        ApprovalActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onSelectTab = viewModel::selectTab,
            onLoadMoreOffSite = viewModel::loadMoreOffSite,
            onLoadMoreCorrections = viewModel::loadMoreCorrections,
            onDecideOffSite = viewModel::decideOffSite,
            onDecideCorrection = viewModel::decideCorrection
        ),
        modifier = modifier
    )
}

data class ApprovalActions(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onSelectTab: (ApprovalTab) -> Unit,
    val onLoadMoreOffSite: () -> Unit,
    val onLoadMoreCorrections: () -> Unit,
    /** The day's id, whether it is approved, and any remarks. */
    val onDecideOffSite: (Long, Boolean, String?) -> Unit,
    /** The request's id, whether it is approved, and the reason when it isn't. */
    val onDecideCorrection: (Long, Boolean, String?) -> Unit
) {
    companion object {
        val None = ApprovalActions({}, {}, {}, {}, {}, { _, _, _ -> }, { _, _, _ -> })
    }
}

/** A decision being confirmed: for which item, approving or not, and on which queue. */
private data class PendingDecision(val id: Long, val approve: Boolean, val correction: Boolean)

/**
 * The approval queues: days held for a punch away from the site, each with where it was taken and why, and
 * (for a role that decides them) correction requests with the day, what is missing and the reason. Each has
 * Approve and Reject, confirmed in a dialog that takes remarks, or the reason for a rejected correction.
 */
@Composable
fun AttendanceApprovalsContent(uiState: AttendanceApprovalsUiState, actions: ApprovalActions, modifier: Modifier = Modifier) {
    var confirming by remember { mutableStateOf<PendingDecision?>(null) }
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.attendance_approvals_title),
                modifier = Modifier.widthIn(max = MaxWidth),
                subtitle = stringResource(R.string.attendance_approvals_subtitle),
                onBack = actions.onBack
            ) {
                if (uiState.canReviewCorrections) {
                    ChoiceTrack(
                        options = ApprovalTab.entries,
                        selected = uiState.tab,
                        onSelect = actions.onSelectTab,
                        label = {
                            stringResource(
                                if (it == ApprovalTab.OffSite) R.string.attendance_tab_off_site else R.string.attendance_tab_corrections
                            )
                        }
                    )
                }
                uiState.problem?.let { Banner(stringResource(R.string.attendance_decision_error, it.explained()), BannerKind.Problem) }
            }
            Box(Modifier.weight(1f).widthIn(max = MaxWidth)) {
                when (uiState.tab) {
                    ApprovalTab.OffSite ->
                        QueueList(
                            queue = uiState.offSite,
                            empty = stringResource(R.string.attendance_off_site_empty),
                            onRetry = actions.onRetry,
                            onLoadMore = actions.onLoadMoreOffSite,
                            key = { it.id }
                        ) { day ->
                            OffSiteCard(
                                day,
                                deciding = uiState.deciding == day.id,
                                onApprove = { confirming = PendingDecision(day.id, approve = true, correction = false) },
                                onReject = { confirming = PendingDecision(day.id, approve = false, correction = false) }
                            )
                        }
                    ApprovalTab.Corrections ->
                        QueueList(
                            queue = uiState.corrections,
                            empty = stringResource(R.string.attendance_corrections_empty),
                            onRetry = actions.onRetry,
                            onLoadMore = actions.onLoadMoreCorrections,
                            key = { it.id }
                        ) { correction ->
                            CorrectionCard(
                                correction,
                                deciding = uiState.deciding == correction.id,
                                onApprove = { confirming = PendingDecision(correction.id, approve = true, correction = true) },
                                onReject = { confirming = PendingDecision(correction.id, approve = false, correction = true) }
                            )
                        }
                }
            }
        }
    }
    confirming?.let { decision ->
        DecisionDialog(
            decision,
            onConfirm = { note ->
                if (decision.correction) {
                    actions.onDecideCorrection(decision.id, decision.approve, note)
                } else {
                    actions.onDecideOffSite(decision.id, decision.approve, note)
                }
                confirming = null
            },
            onDismiss = { confirming = null }
        )
    }
}

@Composable
private fun <T> QueueList(
    queue: Stat<Queue<T>>,
    empty: String,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    key: (T) -> Any,
    card: @Composable (T) -> Unit
) {
    when (queue) {
        Stat.Loading -> LoadingState()
        Stat.NoAccess ->
            EmptyState(title = stringResource(R.string.attendance_no_access), modifier = Modifier.navigationBarsPadding())
        is Stat.Failed -> ErrorState(message = stringResource(queue.error.messageRes()), onRetry = onRetry)
        is Stat.Ready ->
            if (queue.value.items.isEmpty() && queue.value.loadingMore) {
                LoadingState()
            } else if (queue.value.items.isEmpty() && !queue.value.canLoadMore) {
                EmptyState(title = empty, modifier = Modifier.navigationBarsPadding())
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(queue.value.items, key = key) { card(it) }
                    if (queue.value.canLoadMore) {
                        item(contentType = "more") {
                            Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                                TextButton(onClick = onLoadMore, enabled = !queue.value.loadingMore) {
                                    Text(stringResource(R.string.attendance_show_more))
                                }
                            }
                        }
                    }
                }
            }
    }
}

/** Who, which day and project, each punch taken away from the site with its distance and reason. */
@Composable
private fun OffSiteCard(day: AttendanceDay, deciding: Boolean, onApprove: () -> Unit, onReject: () -> Unit) {
    DecisionCard(deciding, onApprove, onReject) {
        Text(day.employeeName, style = MaterialTheme.typography.titleMedium)
        Muted(listOfNotNull(day.date?.format(longDate()), day.projectName).joinToString(" · "))
        day.events.filter { it.withinSite == false || it.offSiteReason != null }.forEach { event ->
            val head =
                listOfNotNull(
                    event.time?.let { stringResource(R.string.attendance_event_at, stringResource(event.type.doneRes()), formatTime(it)) },
                    event.distanceMeters?.let { stringResource(R.string.attendance_off_site_distance, distanceText(it)) }
                ).joinToString(" · ")
            Text(head, style = MaterialTheme.typography.bodyMedium)
            event.offSiteReason?.let { Text("“$it”", style = MaterialTheme.typography.bodyMedium, color = EchnoTheme.colors.amberText) }
        }
    }
}

/** Who asked, for which day and project, what is missing, and why. */
@Composable
private fun CorrectionCard(correction: Correction, deciding: Boolean, onApprove: () -> Unit, onReject: () -> Unit) {
    DecisionCard(deciding, onApprove, onReject) {
        Text(correction.day?.employeeName ?: correction.requestedBy.orEmpty(), style = MaterialTheme.typography.titleMedium)
        val day = correction.day
        if (day != null) Muted(listOfNotNull(day.date?.format(longDate()), day.projectName).joinToString(" · "))
        if (correction.missing.isNotEmpty()) {
            val missing = correction.missing.map { stringResource(it.actionRes()) }.joinToString(", ")
            Text(stringResource(R.string.attendance_correction_missing, missing), style = MaterialTheme.typography.bodyMedium)
        }
        correction.reason?.let { Text("“$it”", style = MaterialTheme.typography.bodyMedium) }
        correction.requestedBy?.let { Muted(stringResource(R.string.attendance_correction_by, it)) }
    }
}

@Composable
private fun DecisionCard(deciding: Boolean, onApprove: () -> Unit, onReject: () -> Unit, content: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = cardBorder()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlineButton(
                    stringResource(R.string.attendance_reject),
                    onClick = onReject,
                    modifier = Modifier.weight(1f),
                    enabled = !deciding,
                    height = 44.dp,
                    contentColor = EchnoTheme.colors.danger
                )
                FilledButton(
                    stringResource(R.string.attendance_approve),
                    onClick = onApprove,
                    modifier = Modifier.weight(1f),
                    enabled = !deciding,
                    loading = deciding,
                    height = 44.dp
                )
            }
        }
    }
}

/** Confirms a decision. Remarks are optional, except the reason for rejecting a correction. */
@Composable
private fun DecisionDialog(decision: PendingDecision, onConfirm: (String?) -> Unit, onDismiss: () -> Unit) {
    var note by remember { mutableStateOf("") }
    val reasonRequired = decision.correction && !decision.approve
    val label = stringResource(if (reasonRequired) R.string.attendance_decision_reason else R.string.attendance_decision_remarks)
    val title =
        when {
            decision.correction && decision.approve -> R.string.attendance_correction_approve_title
            decision.correction -> R.string.attendance_correction_reject_title
            decision.approve -> R.string.attendance_approve_title
            else -> R.string.attendance_reject_title
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(NOTE_MAX) },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                label = { Text(label) },
                colors = formFieldColors()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(note.trim().ifEmpty { null }) }, enabled = !reasonRequired || note.isNotBlank()) {
                Text(stringResource(if (decision.approve) R.string.attendance_approve else R.string.attendance_reject))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
private fun Muted(text: String) {
    if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val MaxWidth = 640.dp

private const val NOTE_MAX = 500
