package org.echno.feature.roles.ui.user

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.echno.R
import org.echno.core.designsystem.component.Banner
import org.echno.core.designsystem.component.BannerKind
import org.echno.core.designsystem.component.DetailCard
import org.echno.core.designsystem.component.DetailRow
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.PrimaryButton
import org.echno.core.designsystem.component.RowActionButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.SectionHeader
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.TagTone
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.Stat
import org.echno.core.ui.explained
import org.echno.core.ui.messageRes
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.people.ui.InitialsAvatar
import org.echno.feature.roles.domain.AccessUser
import org.echno.feature.roles.domain.DirectGrant
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.ProjectName
import org.echno.feature.roles.domain.RoleDetails
import org.echno.feature.roles.domain.RoleDirectory
import org.echno.feature.roles.ui.ChangedElsewhereDialog
import org.echno.feature.roles.ui.DiscardDialog
import org.echno.feature.roles.ui.MutedText
import org.echno.feature.roles.ui.actionLabel
import org.echno.feature.roles.ui.asWords
import org.echno.feature.roles.ui.labelRes
import org.echno.feature.roles.ui.placeText

data class UserAccessActions(
    val onClose: () -> Unit,
    val onRetry: () -> Unit,
    /** A role's id and the project to give it on, null for the whole organization. */
    val onAdd: (String, Long?) -> Unit,
    val onRemove: (HeldRole) -> Unit,
    val onSave: () -> Unit,
    val onDismissChangedElsewhere: () -> Unit
) {
    companion object {
        /** For previews and tests. */
        val None = UserAccessActions({}, {}, { _, _ -> }, {}, {}, {})
    }
}

@Composable
fun UserAccessScreen(
    employeeId: Long,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UserAccessViewModel =
        hiltViewModel<UserAccessViewModel, UserAccessViewModel.Factory>(creationCallback = { it.create(employeeId) })
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(uiState.done) { if (uiState.done) currentOnClose() }
    UserAccessContent(
        uiState = uiState,
        actions =
        UserAccessActions(
            onClose = onClose,
            onRetry = viewModel::reload,
            onAdd = viewModel::add,
            onRemove = viewModel::remove,
            onSave = viewModel::save,
            onDismissChangedElsewhere = viewModel::dismissChangedElsewhere
        ),
        modifier = modifier
    )
}

/**
 * One person's roles, each with where it holds: Add Role and Remove change the list, and Save sends it.
 * Permissions given to the person directly are listed but not changed here (the backend has no way to).
 */
@Composable
fun UserAccessContent(uiState: UserAccessUiState, actions: UserAccessActions, modifier: Modifier = Modifier) {
    var confirmDiscard by remember { mutableStateOf(false) }
    val leave: () -> Unit = {
        when {
            uiState.saving -> Unit
            uiState.hasChanges -> confirmDiscard = true
            else -> actions.onClose()
        }
    }
    BackHandler(enabled = uiState.saving || uiState.hasChanges, onBack = leave)

    val title = (uiState.content as? Stat.Ready)?.value?.user?.name ?: stringResource(R.string.roles_user)
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(title, modifier = Modifier.widthIn(max = MaxWidth), onBack = leave)
            Box(Modifier.weight(1f).widthIn(max = MaxWidth)) {
                when (val content = uiState.content) {
                    Stat.Loading -> LoadingState()
                    Stat.NoAccess ->
                        EmptyState(
                            title = stringResource(R.string.roles_no_access_title),
                            message = stringResource(R.string.roles_no_access_message)
                        )
                    is Stat.Failed ->
                        ErrorState(
                            title = stringResource(R.string.roles_user_error_title),
                            message = stringResource(content.error.messageRes()),
                            onRetry = actions.onRetry
                        )
                    is Stat.Ready -> UserBody(content.value, uiState, actions)
                }
            }
            if (uiState.hasChanges) SaveBar(uiState, actions.onSave)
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
private fun UserBody(view: UserAccessView, uiState: UserAccessUiState, actions: UserAccessActions) {
    var adding by remember { mutableStateOf(false) }
    val enabled = !uiState.saving
    LazyColumn(
        Modifier.fillMaxSize().then(if (uiState.hasChanges) Modifier else Modifier.navigationBarsPadding()),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "person") { Person(view.user) }
        if (view.isSelf && view.directory.access.canEditRoles) {
            item(key = "self") { Banner(stringResource(R.string.roles_user_self), BannerKind.Warning) }
        }
        item(key = "roles") {
            SectionHeader(stringResource(R.string.roles_tab_roles), Modifier.padding(top = 8.dp))
            MutedText(stringResource(R.string.roles_user_roles_hint))
        }
        items(uiState.roles, key = { "${it.roleId}:${it.projectId}" }) { held ->
            HeldRoleCard(held, view, onRemove = { actions.onRemove(held) }.takeIf { enabled && view.canRemove(held) })
        }
        if (uiState.roles.isEmpty()) item(key = "none") { MutedText(stringResource(R.string.roles_user_none)) }
        if (view.assignableRoles.isNotEmpty()) {
            item(key = "add") {
                OutlineButton(
                    stringResource(R.string.roles_add),
                    onClick = { adding = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    height = 52.dp,
                    icon = painterResource(R.drawable.ic_add)
                )
            }
        }
        if (view.user.directGrants.isNotEmpty()) directGrants(view.user.directGrants, view.projects)
    }
    if (adding) {
        AddRoleSheet(
            view,
            held = uiState.roles,
            onAdd = { roleId, projectId ->
                adding = false
                actions.onAdd(roleId, projectId)
            },
            onDismiss = { adding = false }
        )
    }
}

@Composable
private fun Person(user: AccessUser) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        InitialsAvatar(user.name, size = 52.dp, style = MaterialTheme.typography.titleMedium)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            user.designation?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            user.email?.let { MutedText(it) }
            if (!user.active) Tag(stringResource(R.string.roles_user_inactive), tone = TagTone.Warning)
        }
    }
    if (!user.active) MutedText(stringResource(R.string.roles_user_inactive_hint), Modifier.padding(top = 8.dp))
}

/** A role and where it holds. [onRemove] null when the user may not take it away. */
@Composable
private fun HeldRoleCard(held: HeldRole, view: UserAccessView, onRemove: (() -> Unit)?) {
    val name = view.directory.role(held.roleId)?.name ?: stringResource(R.string.roles_role)
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val place = placeText(held.projectId, view.projects)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                MutedText(place)
            }
            if (onRemove != null) {
                RowActionButton(
                    stringResource(R.string.roles_remove),
                    stringResource(R.string.roles_remove_description, name, place),
                    onRemove
                )
            }
        }
    }
}

private fun LazyListScope.directGrants(grants: List<DirectGrant>, projects: List<ProjectName>?) {
    item(key = "direct") {
        SectionHeader(stringResource(R.string.roles_direct_title), Modifier.padding(top = 10.dp))
        MutedText(stringResource(R.string.roles_direct_hint), Modifier.padding(bottom = 8.dp))
        DetailCard {
            grants.forEachIndexed { index, grant ->
                val scope = grant.scope?.let { stringResource(it.labelRes()) }
                DetailRow(
                    label = listOfNotNull(scope, placeText(grant.projectId, projects)).joinToString(" · "),
                    value =
                    stringResource(
                        R.string.roles_box_description,
                        grant.permission.substringBefore(':').asWords(),
                        actionLabel(grant.permission.substringAfter(':'))
                    ),
                    showRule = index < grants.lastIndex
                )
            }
        }
    }
}

/**
 * Choose a role, then where it holds: the whole organization, or one project for a role that can be given
 * on one. Add is off until the choice is one the person doesn't already hold.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddRoleSheet(view: UserAccessView, held: List<HeldRole>, onAdd: (String, Long?) -> Unit, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf<OrgRole?>(null) }
    var projectId by remember { mutableStateOf<Long?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            // Only the choices scroll, so Add stays in reach under a long list.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.roles_add), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                view.assignableRoles.forEach { role ->
                    ChoiceRow(role.name, role.details.description, selected = role.id == chosen?.id) {
                        chosen = role
                        projectId = null
                    }
                }
                chosen?.let { role ->
                    Text(
                        stringResource(R.string.roles_place_title),
                        Modifier.padding(top = 16.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall
                    )
                    ChoiceRow(stringResource(R.string.roles_place_organization), null, selected = projectId == null) { projectId = null }
                    val projects = view.projects
                    when {
                        role.organizationWideOnly -> MutedText(stringResource(R.string.roles_place_organization_only))
                        projects == null -> MutedText(stringResource(R.string.roles_place_projects_error))
                        else ->
                            projects.forEach { project ->
                                ChoiceRow(project.name, null, selected = projectId == project.id) { projectId = project.id }
                            }
                    }
                }
            }
            val choice = chosen?.let { HeldRole(it.id, projectId) }
            val already = choice in held
            if (already) MutedText(stringResource(R.string.roles_add_already), Modifier.padding(top = 8.dp))
            PrimaryButton(
                stringResource(R.string.roles_add),
                onClick = { choice?.let { onAdd(it.roleId, it.projectId) } },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                enabled = choice != null && !already,
                height = 52.dp
            )
        }
    }
}

@Composable
private fun ChoiceRow(text: String, detail: String?, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 52.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            detail?.let { MutedText(it) }
        }
    }
}

@Composable
private fun SaveBar(uiState: UserAccessUiState, onSave: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, border = cardBorder()) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            uiState.saveError?.let { Banner(stringResource(R.string.roles_save_error, it.explained()), BannerKind.Problem) }
            PrimaryButton(
                stringResource(R.string.roles_save),
                onClick = onSave,
                modifier = Modifier.widthIn(max = MaxWidth).fillMaxWidth(),
                loading = uiState.saving,
                height = 52.dp
            )
        }
    }
}

private val MaxWidth = 640.dp

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun UserAccessPreview() {
    val role =
        OrgRole("fm", RoleDetails("Finance Manager", null, null), false, false, false, false, emptySet(), emptyList(), emptySet())
    val user =
        AccessUser(
            7,
            "Arjun Joseph",
            "arjun@example.com",
            "Accountant",
            active = true,
            roles = listOf(HeldRole("fm", 3)),
            directGrants = listOf(DirectGrant("finance:configure", AccessScope.All, null))
        )
    val access = PeopleAccess(5, 1, mapOf(PeopleAccess.ACCESS_EDIT to setOf(AccessScope.All)))
    EchnoTheme {
        UserAccessContent(
            UserAccessUiState(
                Stat.Ready(UserAccessView(RoleDirectory(access, listOf(role)), user, listOf(ProjectName(3, "Harbour Tower")))),
                roles = user.roles
            ),
            UserAccessActions.None
        )
    }
}
