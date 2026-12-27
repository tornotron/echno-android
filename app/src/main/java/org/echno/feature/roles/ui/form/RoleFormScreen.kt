package org.echno.feature.roles.ui.form

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.echno.R
import org.echno.core.designsystem.component.Banner
import org.echno.core.designsystem.component.BannerKind
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.FormField
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.PageHeader
import org.echno.core.designsystem.component.PrimaryButton
import org.echno.core.designsystem.component.SectionHeader
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.core.ui.currentLayoutWidth
import org.echno.core.ui.explained
import org.echno.core.ui.messageRes
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.roles.domain.Grant
import org.echno.feature.roles.domain.PermissionArea
import org.echno.feature.roles.domain.PermissionSection
import org.echno.feature.roles.domain.RoleDirectory
import org.echno.feature.roles.ui.ChangedElsewhereDialog
import org.echno.feature.roles.ui.DiscardDialog
import org.echno.feature.roles.ui.MorePermissionsSheet
import org.echno.feature.roles.ui.MutedText
import org.echno.feature.roles.ui.PermissionEditing
import org.echno.feature.roles.ui.permissionTable

data class RoleFormActions(
    val onClose: () -> Unit,
    val onRetry: () -> Unit,
    val onNameChange: (String) -> Unit,
    val onDescriptionChange: (String) -> Unit,
    val onGrantsChange: (Set<Grant>) -> Unit,
    val onGrantableChange: (String, Boolean) -> Unit,
    val onSave: () -> Unit,
    val onDismissChangedElsewhere: () -> Unit
) {
    companion object {
        /** For previews and tests. */
        val None = RoleFormActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {})
    }
}

/** [roleId] null makes a new role. [onClose] leaves the form, saved or not. */
@Composable
fun RoleFormScreen(
    roleId: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoleFormViewModel = hiltViewModel<RoleFormViewModel, RoleFormViewModel.Factory>(creationCallback = { it.create(roleId) })
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(uiState.done) { if (uiState.done) currentOnClose() }
    RoleFormContent(
        uiState = uiState,
        actions =
        RoleFormActions(
            onClose = onClose,
            onRetry = viewModel::reload,
            onNameChange = viewModel::setName,
            onDescriptionChange = viewModel::setDescription,
            onGrantsChange = viewModel::setGrants,
            onGrantableChange = viewModel::setGrantable,
            onSave = viewModel::save,
            onDismissChangedElsewhere = viewModel::dismissChangedElsewhere
        ),
        modifier = modifier
    )
}

/**
 * New Role and Edit Role, laid out as in Zoho Books: the name and description, the table of modules to tick,
 * and Save and Cancel along the bottom. The roles its holders may assign fold away at the end. Leaving with
 * unsaved changes asks first.
 */
@Composable
fun RoleFormContent(
    uiState: RoleFormUiState,
    actions: RoleFormActions,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    val wide = layoutWidth != LayoutWidth.Compact
    val ready = (uiState.context as? Stat.Ready)?.value
    var confirmDiscard by remember { mutableStateOf(false) }
    val leave: () -> Unit = {
        when {
            uiState.saving -> Unit
            ready != null && uiState.hasChanges -> confirmDiscard = true
            else -> actions.onClose()
        }
    }
    BackHandler(enabled = uiState.saving || (ready != null && uiState.hasChanges), onBack = leave)

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        // The header pads itself below the status bar; the bottom bar handles the keyboard and navigation bar.
        contentWindowInsets = WindowInsets(0),
        topBar = {
            PageHeader(
                title = stringResource(if (uiState.creating) R.string.roles_new else R.string.roles_edit),
                backLabel = stringResource(R.string.action_cancel),
                backIcon = painterResource(R.drawable.ic_close),
                onBack = leave,
                compact = layoutWidth != LayoutWidth.Expanded
            )
        },
        bottomBar = { if (ready != null) SaveBar(uiState, onSave = actions.onSave, onCancel = leave) }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            when (val context = uiState.context) {
                Stat.Loading -> LoadingState()
                Stat.NoAccess ->
                    EmptyState(
                        title = stringResource(R.string.roles_form_locked_title),
                        message = stringResource(R.string.roles_form_locked_message)
                    )
                is Stat.Failed ->
                    ErrorState(
                        title = stringResource(R.string.roles_role_error_title),
                        message = stringResource(context.error.messageRes()),
                        onRetry = actions.onRetry
                    )
                is Stat.Ready -> Form(context.value, uiState, actions, wide)
            }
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
    if (uiState.changedElsewhere) ChangedElsewhereDialog(onReload = actions.onRetry, onDismiss = actions.onDismissChangedElsewhere)
}

@Composable
private fun Form(context: RoleFormContext, uiState: RoleFormUiState, actions: RoleFormActions, wide: Boolean) {
    val draft = uiState.draft
    val enabled = !uiState.saving
    var openSections by rememberSaveable { mutableStateOf(listOfNotNull(context.sections.firstOrNull()?.name)) }
    var moreAreaId by rememberSaveable { mutableStateOf<String?>(null) }
    var advancedOpen by rememberSaveable { mutableStateOf(false) }
    val editing =
        if (context.canEditGrants) PermissionEditing(context.directory.access, enabled, actions.onGrantsChange) else null

    LazyColumn(
        Modifier.widthIn(max = if (wide) 840.dp else 640.dp).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
    ) {
        item(key = "details") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                FormField(
                    value = draft.name,
                    onValueChange = actions.onNameChange,
                    label = stringResource(R.string.roles_field_name),
                    error = uiState.nameError?.let { stringResource(it.messageRes()) },
                    enabled = enabled && context.canEditDetails,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
                )
                FormField(
                    value = draft.description,
                    onValueChange = actions.onDescriptionChange,
                    label = stringResource(R.string.roles_field_description),
                    enabled = enabled && context.canEditDetails,
                    singleLine = false,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                )
            }
            SectionHeader(stringResource(R.string.roles_permissions_title), Modifier.padding(top = 20.dp, bottom = 4.dp))
            MutedText(
                stringResource(if (editing != null) R.string.roles_give_only_held else R.string.roles_permissions_locked),
                Modifier.padding(bottom = 10.dp)
            )
        }
        permissionTable(
            sections = context.sections,
            grants = draft.grants,
            openSections = openSections.toSet(),
            onToggleSection = { name -> openSections = if (name in openSections) openSections - name else openSections + name },
            onOpenMore = { moreAreaId = it.id },
            wide = wide,
            editing = editing
        )
        if (context.canEditGrantableRoles && context.grantableRoles.isNotEmpty()) {
            item(key = "advanced") {
                AdvancedHeading(advancedOpen, onToggle = { advancedOpen = !advancedOpen })
            }
            if (advancedOpen) {
                items(context.grantableRoles, key = { "grantable:${it.id}" }) { role ->
                    CheckRow(
                        role.name,
                        checked = role.id in draft.grantableRoleIds,
                        enabled = enabled && context.directory.canAssign(role),
                        onChange = { actions.onGrantableChange(role.id, it) }
                    )
                }
            }
        }
    }
    context.sections.flatMap { it.areas }.firstOrNull { it.id == moreAreaId }?.let { area ->
        MorePermissionsSheet(area, draft.grants, editing, onDismiss = { moreAreaId = null })
    }
}

/** "Roles this role can assign", folded away: most roles assign none. */
@Composable
private fun AdvancedHeading(open: Boolean, onToggle: () -> Unit) {
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionHeader(stringResource(R.string.roles_grantable_title))
        MutedText(stringResource(R.string.roles_grantable_hint))
        OutlineButton(
            stringResource(if (open) R.string.roles_grantable_hide else R.string.roles_grantable_show),
            onClick = onToggle,
            height = 48.dp
        )
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = 52.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Save and Cancel, above the keyboard, with what went wrong over them. */
@Composable
private fun SaveBar(uiState: RoleFormUiState, onSave: () -> Unit, onCancel: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                Modifier.widthIn(max = 640.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                uiState.saveError?.let { error ->
                    // A new role that was made but not finished: saving again carries on with the same one.
                    val partly = uiState.creating && uiState.saved != null
                    val text = if (partly) R.string.roles_save_error_partly else R.string.roles_save_error
                    Banner(stringResource(text, error.explained()), BannerKind.Problem)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(
                        stringResource(R.string.action_cancel),
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.saving,
                        height = 52.dp
                    )
                    PrimaryButton(
                        stringResource(R.string.roles_save),
                        onClick = onSave,
                        modifier = Modifier.weight(1f),
                        enabled = uiState.creating || uiState.hasChanges,
                        loading = uiState.saving,
                        height = 52.dp
                    )
                }
            }
        }
    }
}

@StringRes
private fun RoleNameError.messageRes(): Int = when (this) {
    RoleNameError.Required -> R.string.roles_name_required
    RoleNameError.NeedsLetter -> R.string.roles_name_needs_letter
    RoleNameError.Taken -> R.string.roles_name_taken
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RoleFormPreview() {
    val all = listOf(AccessScope.All)
    val actions = setOf("read", "create", "edit", "delete")
    val sections =
        listOf(
            PermissionSection(
                "Projects",
                listOf(
                    PermissionArea("projects", "Projects & Settings", actions + "complete", AccessScope.entries),
                    PermissionArea("labour", "Labour", actions, all)
                )
            ),
            PermissionSection("Money", listOf(PermissionArea("finance", "Finance", actions + "approve", all)))
        )
    val held = sections.flatMap { it.areas }.flatMap { area -> area.actions.map { "${area.id}:$it" } }
    val access = PeopleAccess(5, 1, held.associateWith { all.toSet() })
    val context = RoleFormContext(RoleDirectory(access, emptyList()), sections, emptyList(), true, true, true)
    EchnoTheme {
        RoleFormContent(
            RoleFormUiState(
                creating = true,
                context = Stat.Ready(context),
                draft = RoleDraft("Quantity Surveyor", "", setOf(Grant("projects", "read", AccessScope.AssignedProjects)))
            ),
            RoleFormActions.None
        )
    }
}
