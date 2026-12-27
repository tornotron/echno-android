package org.echno.feature.roles.ui.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import org.echno.R
import org.echno.core.designsystem.component.Chevron
import org.echno.core.designsystem.component.ChoiceTrack
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.HeaderPillButton
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.SearchField
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.TagTone
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.core.ui.currentLayoutWidth
import org.echno.core.ui.messageRes
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.people.ui.InitialsAvatar
import org.echno.feature.roles.domain.AccessUser
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.RoleAssignment
import org.echno.feature.roles.domain.RoleDetails
import org.echno.feature.roles.domain.RoleDirectory
import org.echno.feature.roles.ui.MutedText
import org.echno.feature.roles.ui.RoleTags

data class RolesActions(
    val onBack: () -> Unit,
    val onSelectTab: (RolesTab) -> Unit,
    val onQueryChange: (String) -> Unit,
    val onRetry: () -> Unit,
    val onRefresh: () -> Unit,
    val onNewRole: () -> Unit,
    val onOpenRole: (String) -> Unit,
    val onOpenUser: (Long) -> Unit
) {
    companion object {
        /** For previews and tests. */
        val None = RolesActions({}, {}, {}, {}, {}, {}, {}, {})
    }
}

@Composable
fun RolesScreen(
    onBack: () -> Unit,
    onNewRole: () -> Unit,
    onOpenRole: (String) -> Unit,
    onOpenUser: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RolesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.onShown() }
    }
    RolesContent(
        uiState = uiState,
        actions =
        RolesActions(
            onBack = onBack,
            onSelectTab = viewModel::selectTab,
            onQueryChange = viewModel::setQuery,
            onRetry = viewModel::retry,
            onRefresh = viewModel::refresh,
            onNewRole = onNewRole,
            onOpenRole = onOpenRole,
            onOpenUser = onOpenUser
        ),
        modifier = modifier
    )
}

/**
 * Roles & Permissions: the organization's roles, each with what it is for and how many hold it, and its
 * people, each with their roles. New Role is at the top for those who can make one. Tapping either opens it.
 */
@Composable
fun RolesContent(
    uiState: RolesUiState,
    actions: RolesActions,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    val maxWidth = if (layoutWidth == LayoutWidth.Expanded) 840.dp else 640.dp
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.people_section_roles),
                modifier = Modifier.widthIn(max = maxWidth),
                subtitle = stringResource(R.string.people_section_roles_description),
                onBack = actions.onBack,
                actions = {
                    if (uiState.canCreate) {
                        HeaderPillButton(stringResource(R.string.roles_new), painterResource(R.drawable.ic_add), actions.onNewRole)
                    }
                }
            ) {
                ChoiceTrack(
                    options = RolesTab.entries,
                    selected = uiState.tab,
                    onSelect = actions.onSelectTab,
                    label = { stringResource(if (it == RolesTab.Roles) R.string.roles_tab_roles else R.string.roles_tab_users) }
                )
                SearchField(
                    uiState.query,
                    actions.onQueryChange,
                    stringResource(if (uiState.tab == RolesTab.Roles) R.string.roles_search_roles else R.string.roles_search_users)
                )
            }
            Box(Modifier.weight(1f).widthIn(max = maxWidth)) {
                when (val content = uiState.content) {
                    Stat.Loading -> LoadingState()
                    Stat.NoAccess ->
                        EmptyState(
                            title = stringResource(R.string.roles_no_access_title),
                            message = stringResource(R.string.roles_no_access_message),
                            modifier = Modifier.navigationBarsPadding()
                        )
                    is Stat.Failed ->
                        ErrorState(
                            title = stringResource(R.string.roles_error_title),
                            message = stringResource(content.error.messageRes()),
                            onRetry = actions.onRetry
                        )
                    is Stat.Ready -> Overview(content.value, uiState, actions)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Overview(overview: RolesOverview, uiState: RolesUiState, actions: RolesActions) {
    val roles = if (uiState.tab == RolesTab.Roles) overview.directory.roles.matching(uiState.query) else emptyList()
    val users = if (uiState.tab == RolesTab.Users) overview.usersMatching(uiState.query) else emptyList()
    PullToRefreshBox(isRefreshing = uiState.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.fillMaxSize()) {
        if (roles.isEmpty() && users.isEmpty()) {
            EmptyState(
                title =
                stringResource(if (uiState.tab == RolesTab.Roles) R.string.roles_empty_roles else R.string.roles_empty_users),
                message = if (uiState.query.isNotBlank()) stringResource(R.string.roles_empty_search) else null,
                modifier = Modifier.navigationBarsPadding()
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(roles, key = { it.id }, contentType = { "role" }) { role -> RoleRow(role, onOpen = { actions.onOpenRole(role.id) }) }
                items(users, key = { it.employeeId }, contentType = { "user" }) { user ->
                    UserRow(user, overview.directory, onOpen = { actions.onOpenUser(user.employeeId) })
                }
            }
        }
    }
}

@Composable
private fun RoleRow(role: OrgRole, onOpen: () -> Unit) {
    RowCard(onOpen) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(role.name, style = MaterialTheme.typography.titleMedium)
            (role.details.subtitle ?: role.details.description)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            MutedText(holdersText(role))
            RoleTags(role)
        }
        Chevron()
    }
}

/** "3 users"; everyone holds the baseline role, so it has no count. */
@Composable
private fun holdersText(role: OrgRole): String = when {
    role.baseline -> stringResource(R.string.roles_held_by_everyone)
    role.holderCount == 0 -> stringResource(R.string.roles_held_by_none)
    else -> pluralStringResource(R.plurals.roles_holders, role.holderCount, role.holderCount)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserRow(user: AccessUser, directory: RoleDirectory, onOpen: () -> Unit) {
    val roles = user.roles.mapNotNull { directory.role(it.roleId) }.distinctBy { it.id }
    RowCard(onOpen) {
        InitialsAvatar(user.name, size = 44.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(user.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            (user.designation ?: user.email)?.let { MutedText(it) }
            if (roles.isEmpty() && user.active) MutedText(stringResource(R.string.roles_user_none))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!user.active) Tag(stringResource(R.string.roles_user_inactive), tone = TagTone.Warning)
                roles.take(ROLES_SHOWN).forEach { Tag(it.name) }
                if (roles.size > ROLES_SHOWN) Tag(stringResource(R.string.roles_user_more, roles.size - ROLES_SHOWN))
            }
        }
        Chevron()
    }
}

/** A white card that opens something, read by TalkBack as one item. */
@Composable
private fun RowCard(onOpen: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Surface(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClickLabel = stringResource(R.string.people_employee_action_view), role = Role.Button, onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/** How many of a person's roles their row names; the rest are counted. */
private const val ROLES_SHOWN = 3

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RolesPreview() {
    fun role(id: String, description: String?, system: Boolean = false, baseline: Boolean = false, holders: Int = 0) = OrgRole(
        id = id,
        details = RoleDetails(id, null, description),
        system = system,
        baseline = baseline,
        carriedOver = false,
        organizationWideOnly = system,
        grants = emptySet(),
        assignments = List(holders) { RoleAssignment(it.toLong(), null) },
        grantableRoleIds = emptySet()
    )
    val access = PeopleAccess(5, 1, mapOf(PeopleAccess.ACCESS_EDIT to setOf(AccessScope.All)))
    val roles =
        listOf(
            role("Employee", "What every active employee holds.", system = true, baseline = true),
            role("Finance Manager", null),
            role("System Admin", "Administers one organization.", system = true, holders = 2)
        )
    val held = listOf(HeldRole("System Admin", null))
    val users = listOf(AccessUser(1, "Asha Menon", "asha@example.com", "Director", true, held, emptyList()))
    EchnoTheme { RolesContent(RolesUiState(content = Stat.Ready(RolesOverview(RoleDirectory(access, roles), users))), RolesActions.None) }
}
