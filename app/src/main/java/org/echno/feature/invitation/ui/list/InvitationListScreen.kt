package org.echno.feature.invitation.ui.list

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.echno.R
import org.echno.core.designsystem.component.Banner
import org.echno.core.designsystem.component.BannerKind
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.HeaderPillButton
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.RowActionButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.TagTone
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.core.ui.currentLayoutWidth
import org.echno.core.ui.explained
import org.echno.core.ui.messageRes
import org.echno.feature.invitation.domain.Invitation
import org.echno.feature.invitation.domain.InvitationStatus
import org.echno.feature.people.ui.InitialsAvatar
import org.echno.feature.people.ui.jobText
import org.echno.feature.roles.ui.ConfirmDialog
import org.echno.feature.roles.ui.MutedText

data class InvitationListActions(
    val onBack: () -> Unit = {},
    val onInvite: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onResend: (Invitation) -> Unit = {},
    val onRevoke: (Invitation) -> Unit = {}
)

@Composable
fun InvitationListScreen(
    onBack: () -> Unit,
    onInvite: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InvitationListViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.onShown() }
    }
    InvitationListContent(
        uiState = uiState,
        actions =
        InvitationListActions(
            onBack = onBack,
            onInvite = onInvite,
            onRetry = viewModel::retry,
            onRefresh = viewModel::refresh,
            onLoadMore = viewModel::loadMore,
            onResend = viewModel::resend,
            onRevoke = viewModel::revoke
        ),
        modifier = modifier
    )
}

/**
 * The invitations sent, newest first: who to, for what job, and where each stands. A pending one can be sent
 * again or revoked (which asks first), an expired one sent again with a new link.
 */
@Composable
fun InvitationListContent(
    uiState: InvitationListUiState,
    actions: InvitationListActions,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    val maxWidth = if (layoutWidth == LayoutWidth.Expanded) 840.dp else 640.dp
    var revoking by remember { mutableStateOf<Invitation?>(null) }
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.invitations_title),
                modifier = Modifier.widthIn(max = maxWidth),
                subtitle = stringResource(R.string.invitations_subtitle),
                onBack = actions.onBack,
                actions = {
                    if (uiState.content is Stat.Ready) {
                        HeaderPillButton(stringResource(R.string.people_add_employee), painterResource(R.drawable.ic_add), actions.onInvite)
                    }
                }
            ) {
                uiState.notice?.let { Notice(it) }
            }
            Box(Modifier.weight(1f).widthIn(max = maxWidth)) {
                when (val content = uiState.content) {
                    Stat.Loading -> LoadingState()
                    Stat.NoAccess ->
                        EmptyState(
                            title = stringResource(R.string.invitations_no_access_title),
                            message = stringResource(R.string.invitations_no_access_message),
                            modifier = Modifier.navigationBarsPadding()
                        )
                    is Stat.Failed ->
                        ErrorState(
                            title = stringResource(R.string.invitations_error_title),
                            message = stringResource(content.error.messageRes()),
                            onRetry = actions.onRetry
                        )
                    is Stat.Ready -> Invitations(content.value, uiState, actions, onRevoke = { revoking = it })
                }
            }
        }
    }
    revoking?.let { invitation ->
        ConfirmDialog(
            title = stringResource(R.string.invitations_revoke_title),
            message = stringResource(R.string.invitations_revoke_message, invitation.email),
            confirm = stringResource(R.string.invitations_revoke),
            dismiss = stringResource(R.string.action_cancel),
            onConfirm = {
                revoking = null
                actions.onRevoke(invitation)
            },
            onDismiss = { revoking = null }
        )
    }
}

@Composable
private fun Notice(notice: InvitationNotice) = when (notice) {
    is InvitationNotice.Resent -> Banner(stringResource(R.string.invitations_notice_resent, notice.email), BannerKind.Good)
    is InvitationNotice.Revoked -> Banner(stringResource(R.string.invitations_notice_revoked, notice.email), BannerKind.Good)
    is InvitationNotice.Failed -> Banner(stringResource(R.string.invitations_notice_failed, notice.error.explained()), BannerKind.Problem)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Invitations(
    invitations: List<Invitation>,
    uiState: InvitationListUiState,
    actions: InvitationListActions,
    onRevoke: (Invitation) -> Unit
) {
    PullToRefreshBox(isRefreshing = uiState.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.fillMaxSize()) {
        if (invitations.isEmpty()) {
            // Scrolls, so pulling it down refreshes too.
            EmptyState(
                title = stringResource(R.string.invitations_empty_title),
                message = stringResource(R.string.invitations_empty_message),
                modifier = Modifier.navigationBarsPadding()
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(invitations, key = { it.id }, contentType = { "invitation" }) { invitation ->
                    InvitationCard(
                        invitation,
                        busy = uiState.busyId == invitation.id,
                        onResend = { actions.onResend(invitation) },
                        onRevoke = { onRevoke(invitation) }
                    )
                }
                if (uiState.loadingMore || uiState.canLoadMore) {
                    item(contentType = "footer") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (uiState.loadingMore) {
                                CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.primary)
                            } else {
                                OutlineButton(stringResource(R.string.invitations_load_more), onClick = actions.onLoadMore, height = 48.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InvitationCard(invitation: Invitation, busy: Boolean, onResend: () -> Unit, onRevoke: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InitialsAvatar(invitation.email, size = 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(invitation.email, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    jobText(invitation.designation, invitation.department)?.let { MutedText(it) }
                }
                invitation.status?.let { Tag(stringResource(it.labelRes()), tone = it.tone()) }
            }
            standing(invitation)?.let { MutedText(it) }
            when {
                busy -> CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
                invitation.canResend || invitation.canRevoke ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (invitation.canResend) {
                            RowActionButton(
                                stringResource(R.string.invitations_resend),
                                stringResource(R.string.invitations_resend_description, invitation.email),
                                onResend
                            )
                        }
                        if (invitation.canRevoke) {
                            RowActionButton(
                                stringResource(R.string.invitations_revoke),
                                stringResource(R.string.invitations_revoke_description, invitation.email),
                                onRevoke
                            )
                        }
                    }
            }
        }
    }
}

/** What happened to it and when, in a sentence. Null when there is nothing more to say than its status. */
@Composable
private fun standing(invitation: Invitation): String? = when (invitation.status) {
    InvitationStatus.Pending ->
        when {
            invitation.emailFailed -> stringResource(R.string.invitations_email_failed)
            invitation.sentAt == null -> stringResource(R.string.invitations_not_sent)
            invitation.expiresAt == null -> null
            else -> stringResource(R.string.invitations_sent, invitation.sentAt.asDay(), invitation.expiresAt.asDay())
        }
    InvitationStatus.Accepted -> invitation.acceptedAt?.let { stringResource(R.string.invitations_joined, it.asDay()) }
    InvitationStatus.AcceptedByAnotherAddress -> stringResource(R.string.invitations_other_address)
    InvitationStatus.Expired -> invitation.expiresAt?.let { stringResource(R.string.invitations_expired, it.asDay()) }
    InvitationStatus.Revoked -> stringResource(R.string.invitations_revoked)
    null -> null
}

/** The day it was where the user is: "29 Dec 2026". */
private fun Instant.asDay(): String =
    atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@StringRes
private fun InvitationStatus.labelRes(): Int = when (this) {
    InvitationStatus.Pending -> R.string.invitations_status_pending
    InvitationStatus.Accepted -> R.string.invitations_status_accepted
    InvitationStatus.AcceptedByAnotherAddress -> R.string.invitations_status_other_address
    InvitationStatus.Expired -> R.string.invitations_status_expired
    InvitationStatus.Revoked -> R.string.invitations_status_revoked
}

/** Waiting (amber), joined (green), gone wrong (red), or out of the way (grey). */
private fun InvitationStatus.tone(): TagTone = when (this) {
    InvitationStatus.Pending -> TagTone.Warning
    InvitationStatus.Accepted -> TagTone.Success
    InvitationStatus.AcceptedByAnotherAddress -> TagTone.Danger
    InvitationStatus.Expired, InvitationStatus.Revoked -> TagTone.Neutral
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InvitationListPreview() {
    val sent = Instant.parse("2026-12-29T09:00:00Z")
    val pending =
        Invitation(
            id = "1",
            email = "ravi.kumar@example.com",
            status = InvitationStatus.Pending,
            designation = "Site Engineer",
            department = "construction",
            expiresAt = sent.plusSeconds(7 * 24 * 3600),
            sentAt = sent,
            acceptedAt = null,
            emailFailed = false
        )
    EchnoTheme {
        InvitationListContent(
            InvitationListUiState(
                Stat.Ready(
                    listOf(
                        pending,
                        pending.copy(id = "2", email = "sneha@example.com", status = InvitationStatus.Accepted, acceptedAt = sent),
                        pending.copy(id = "3", email = "arjun@example.com", status = InvitationStatus.Expired)
                    )
                )
            ),
            InvitationListActions()
        )
    }
}
