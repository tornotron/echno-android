package org.echno.feature.roles.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import org.echno.R
import org.echno.core.designsystem.component.Banner
import org.echno.core.designsystem.component.BannerKind
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.FilledButton
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.SectionHeader
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.core.ui.currentLayoutWidth
import org.echno.core.ui.explained
import org.echno.core.ui.messageRes
import org.echno.feature.people.ui.InitialsAvatar
import org.echno.feature.roles.domain.ProjectName
import org.echno.feature.roles.domain.RoleLock
import org.echno.feature.roles.ui.ConfirmDialog
import org.echno.feature.roles.ui.MorePermissionsSheet
import org.echno.feature.roles.ui.MutedText
import org.echno.feature.roles.ui.RoleTags
import org.echno.feature.roles.ui.messageRes
import org.echno.feature.roles.ui.permissionTable
import org.echno.feature.roles.ui.placeText

@Composable
fun RoleDetailScreen(
    roleId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoleDetailViewModel =
        hiltViewModel<RoleDetailViewModel, RoleDetailViewModel.Factory>(creationCallback = { it.create(roleId) })
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.onShown() }
    }
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(uiState.deleted) { if (uiState.deleted) currentOnBack() }
    RoleDetailContent(uiState, onBack, viewModel::retry, onEdit, viewModel::delete, modifier)
}

/**
 * One role to read: what it is for, its permission table, the roles its holders may assign and the people
 * who hold it. Edit and Delete show for those who may; otherwise a line says why the role is fixed.
 */
@Composable
fun RoleDetailContent(
    uiState: RoleDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    val wide = layoutWidth != LayoutWidth.Compact
    val maxWidth = if (wide) 840.dp else 640.dp
    val title = (uiState.content as? Stat.Ready)?.value?.role?.name ?: stringResource(R.string.roles_role)
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(title, modifier = Modifier.widthIn(max = maxWidth), onBack = onBack)
            Box(Modifier.weight(1f).widthIn(max = maxWidth)) {
                when (val content = uiState.content) {
                    Stat.Loading -> LoadingState()
                    Stat.NoAccess ->
                        EmptyState(
                            title = stringResource(R.string.roles_no_access_title),
                            message = stringResource(R.string.roles_no_access_message)
                        )
                    is Stat.Failed ->
                        ErrorState(
                            title = stringResource(R.string.roles_role_error_title),
                            message = stringResource(content.error.messageRes()),
                            onRetry = onRetry
                        )
                    is Stat.Ready -> RoleBody(content.value, uiState, wide, onEdit, onDelete)
                }
            }
        }
    }
}

@Composable
private fun RoleBody(view: RoleView, uiState: RoleDetailUiState, wide: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    // The first section starts open, so the table is seen for what it is.
    var openSections by rememberSaveable { mutableStateOf(listOfNotNull(view.sections.firstOrNull()?.name)) }
    var moreAreaId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
    ) {
        item(key = "about") {
            AboutRole(view, uiState, onEdit, onDelete = { confirmDelete = true })
            SectionHeader(stringResource(R.string.roles_permissions_title), Modifier.padding(top = 20.dp, bottom = 10.dp))
        }
        permissionTable(
            sections = view.sections,
            grants = view.role.grants,
            openSections = openSections.toSet(),
            onToggleSection = { name -> openSections = if (name in openSections) openSections - name else openSections + name },
            onOpenMore = { moreAreaId = it.id },
            wide = wide
        )
        if (!view.role.baseline) {
            item(key = "grantable") {
                SectionHeader(stringResource(R.string.roles_grantable_title), Modifier.padding(top = 10.dp, bottom = 4.dp))
                val names = view.directory.roles.filter { it.id in view.role.grantableRoleIds }.joinToString(", ") { it.name }
                MutedText(names.ifEmpty { stringResource(R.string.roles_grantable_none) })
                SectionHeader(stringResource(R.string.roles_holders_title), Modifier.padding(top = 20.dp, bottom = 10.dp))
                if (view.holders.isEmpty()) MutedText(stringResource(R.string.roles_held_by_none))
            }
            items(view.holders, key = { "holder:${it.user.employeeId}" }, contentType = { "holder" }) { HolderRow(it, view.projects) }
        }
    }
    view.sections.flatMap { it.areas }.firstOrNull { it.id == moreAreaId }?.let { area ->
        MorePermissionsSheet(area, view.role.grants, editing = null, onDismiss = { moreAreaId = null })
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.roles_delete_title, view.role.name),
            message = stringResource(R.string.roles_delete_message),
            confirm = stringResource(R.string.roles_delete),
            dismiss = stringResource(R.string.action_cancel),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun AboutRole(view: RoleView, uiState: RoleDetailUiState, onEdit: () -> Unit, onDelete: () -> Unit) {
    val role = view.role
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        role.details.subtitle?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
        role.details.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        RoleTags(role)
        view.directory.lock(role)?.takeIf { it != RoleLock.ViewOnly }?.let {
            Banner(stringResource(it.messageRes()), BannerKind.Warning)
        }
        uiState.deleteError?.let { Banner(stringResource(R.string.roles_delete_error, it.explained()), BannerKind.Problem) }
        val canEdit = view.directory.canEdit(role)
        val mayBeDeleted = view.directory.mayBeDeleted(role)
        val held = role.holderCount
        if (canEdit || mayBeDeleted) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (canEdit) {
                    FilledButton(
                        stringResource(R.string.roles_edit),
                        onClick = onEdit,
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.deleting,
                        height = 48.dp
                    )
                }
                if (mayBeDeleted) {
                    OutlineButton(
                        stringResource(R.string.roles_delete),
                        onClick = onDelete,
                        modifier = Modifier.weight(1f),
                        enabled = held == 0 && !uiState.deleting,
                        height = 48.dp,
                        contentColor = EchnoTheme.colors.danger
                    )
                }
            }
        }
        if (mayBeDeleted && held > 0) MutedText(pluralStringResource(R.plurals.roles_delete_held, held, held))
    }
}

@Composable
private fun HolderRow(holder: RoleHolder, projects: List<ProjectName>?) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InitialsAvatar(holder.user.name, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text(holder.user.name, style = MaterialTheme.typography.bodyLarge)
                val places = (if (holder.acrossOrganization) listOf(null) else emptyList()) + holder.projectIds
                MutedText(places.map { placeText(it, projects) }.joinToString(", "))
            }
        }
    }
}
