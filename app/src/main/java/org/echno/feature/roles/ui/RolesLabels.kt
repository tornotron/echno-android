package org.echno.feature.roles.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale
import org.echno.R
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.TagTone
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.roles.domain.CommonAction
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.ProjectName
import org.echno.feature.roles.domain.RoleLock

// Words and small pieces the roles screens share.

@StringRes
internal fun AccessScope.labelRes(): Int = when (this) {
    AccessScope.All -> R.string.roles_scope_all
    AccessScope.AssignedProjects -> R.string.roles_scope_projects
    AccessScope.Related -> R.string.roles_scope_related
    AccessScope.Own -> R.string.roles_scope_own
}

/** "View", "Create": a column of the permission table. Any other action goes by its own name. */
@Composable
internal fun actionLabel(action: String): String = when (action) {
    CommonAction.VIEW -> stringResource(R.string.roles_action_view)
    CommonAction.CREATE -> stringResource(R.string.roles_action_create)
    CommonAction.EDIT -> stringResource(R.string.roles_action_edit)
    CommonAction.DELETE -> stringResource(R.string.roles_action_delete)
    CommonAction.APPROVE -> stringResource(R.string.roles_action_approve)
    else -> action.asWords()
}

/** "report-corrective-action" as "Report corrective action": the backend gives these no other name. */
internal fun String.asWords(): String = replace('-', ' ').replaceFirstChar { it.titlecase(Locale.getDefault()) }

@StringRes
internal fun RoleLock.messageRes(): Int = when (this) {
    RoleLock.ViewOnly -> R.string.roles_lock_view_only
    RoleLock.SystemRole -> R.string.roles_lock_system
    RoleLock.HeldByYou -> R.string.roles_lock_held
    RoleLock.NotAssignable -> R.string.roles_lock_not_assignable
    RoleLock.UnreadablePermissions -> R.string.roles_lock_unreadable
}

/** What kind of role it is, when it isn't an ordinary one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoleTags(role: OrgRole, modifier: Modifier = Modifier) {
    if (!role.system && !role.baseline && !role.carriedOver) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            role.baseline -> Tag(stringResource(R.string.roles_tag_everyone), tone = TagTone.Info)
            role.system -> Tag(stringResource(R.string.roles_tag_system), tone = TagTone.Info)
        }
        if (role.carriedOver) Tag(stringResource(R.string.roles_tag_carried_over))
    }
}

/** Where a role holds: "Whole organization", or the project's name (its number when the name isn't known). */
@Composable
internal fun placeText(projectId: Long?, projects: List<ProjectName>?): String = when (projectId) {
    null -> stringResource(R.string.roles_place_organization)
    else -> projects?.firstOrNull { it.id == projectId }?.name ?: stringResource(R.string.roles_place_project, projectId)
}

@Composable
internal fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Two choices about unsaved work or something that can't be undone. */
@Composable
internal fun ConfirmDialog(title: String, message: String, confirm: String, dismiss: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss) } }
    )
}

@Composable
internal fun DiscardDialog(onDiscard: () -> Unit, onDismiss: () -> Unit) = ConfirmDialog(
    title = stringResource(R.string.roles_discard_title),
    message = stringResource(R.string.roles_discard_message),
    confirm = stringResource(R.string.roles_discard),
    dismiss = stringResource(R.string.roles_keep_editing),
    onConfirm = onDiscard,
    onDismiss = onDismiss
)

/** Someone else saved first: take their version, or stay and look at what was typed. */
@Composable
internal fun ChangedElsewhereDialog(onReload: () -> Unit, onDismiss: () -> Unit) = ConfirmDialog(
    title = stringResource(R.string.roles_changed_title),
    message = stringResource(R.string.roles_changed_message),
    confirm = stringResource(R.string.roles_load_latest),
    dismiss = stringResource(R.string.roles_keep_editing),
    onConfirm = onReload,
    onDismiss = onDismiss
)
