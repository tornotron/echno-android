package org.echno.feature.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import org.echno.R
import org.echno.core.designsystem.component.BrandBar
import org.echno.core.designsystem.component.DashboardText
import org.echno.core.designsystem.component.PagePadding
import org.echno.core.designsystem.component.TileShape
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.AccountActions
import org.echno.core.ui.AccountMenu
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.core.ui.TabletPreviews
import org.echno.core.ui.currentLayoutWidth
import org.echno.feature.home.domain.IssueCounts
import org.echno.feature.home.domain.PeriodCount
import org.echno.feature.home.domain.Portfolio
import org.echno.feature.home.domain.PortfolioProject
import org.echno.feature.home.domain.PortfolioScope
import org.echno.feature.home.domain.Site
import org.echno.feature.home.domain.SiteAddress
import org.echno.feature.profile.ui.initials
import org.echno.feature.project.domain.ProjectStatus

@Composable
fun HomeScreen(
    account: AccountActions,
    navigation: HomeNavigation,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Each time Home comes back into view (from another section, or the app from the background), figures
    // older than a minute are reloaded quietly. Nothing is fetched while it is covered or in the background.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.refreshIfStale() }
    }
    HomeContent(
        uiState = uiState,
        account = account,
        navigation = navigation,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh,
        onSelectScope = viewModel::selectScope,
        onSelectRange = viewModel::selectRange,
        modifier = modifier
    )
}

/**
 * The portfolio dashboard: the brand bar with notifications and the account, a greeting, then the
 * portfolio (filtered to all projects, one project or one worksite), quick actions, what needs the
 * user's attention and the activity over a chosen period. One column on phones; on a tablet on its
 * side, the portfolio on the left and the rest on the right. Pulling down refreshes everything.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    uiState: HomeUiState,
    account: AccountActions,
    navigation: HomeNavigation,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onSelectScope: (PortfolioScope) -> Unit,
    onSelectRange: (TimeRange) -> Unit,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    val wide = layoutWidth == LayoutWidth.Expanded
    // Which list the bottom sheet offers, while it is open.
    var picking by rememberSaveable { mutableStateOf<ScopeMode?>(null) }
    val portfolio = (uiState.portfolio as? Stat.Ready)?.value

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val refreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = uiState.refreshing,
            onRefresh = onRefresh,
            state = refreshState,
            // The page runs under the status bar, so the spinner is moved below it.
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = refreshState,
                    isRefreshing = uiState.refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                )
            }
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    Modifier.widthIn(max = if (wide) 1120.dp else 680.dp).fillMaxWidth().padding(horizontal = PagePadding),
                    verticalArrangement = Arrangement.spacedBy(SectionGap)
                ) {
                    Header(uiState, account, navigation.onOpenNotifications)
                    if (uiState.refreshFailed) RefreshFailedNotice()
                    val portfolioPart: @Composable ColumnScope.() -> Unit = {
                        ScopeSelector(
                            scope = uiState.scope,
                            enabled = portfolio != null,
                            onSelectAll = { onSelectScope(PortfolioScope.All) },
                            onPick = { picking = it }
                        )
                        if (portfolio != null && uiState.scope != PortfolioScope.All) {
                            ScopeBanner(portfolio, uiState.scope, onChange = { picking = it })
                        }
                        PortfolioSections(uiState, navigation, onRetry, wide)
                    }
                    val workPart: @Composable ColumnScope.() -> Unit = {
                        QuickActionsSection(navigation.onQuickAction)
                        AttentionSection(uiState, navigation)
                        ActivitySection(uiState.range, uiState.grns, onSelectRange)
                    }
                    if (wide) {
                        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            Column(Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(SectionGap), content = portfolioPart)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SectionGap), content = workPart)
                        }
                    } else {
                        portfolioPart()
                        workPart()
                    }
                }
            }
        }
    }

    val mode = picking
    if (mode != null && portfolio != null) {
        ScopePickerSheet(
            mode = mode,
            portfolio = portfolio,
            selected = uiState.scope,
            onSelect = {
                onSelectScope(it)
                picking = null
            },
            onDismiss = { picking = null }
        )
    }
}

/** The space between one section and the next. */
internal val SectionGap = 14.dp

/** The brand bar with the bell and the avatar, then "Good Morning, Asha" and what the page is. */
@Composable
private fun Header(uiState: HomeUiState, account: AccountActions, onOpenNotifications: () -> Unit) {
    Column {
        BrandBar {
            NotificationBell(uiState.unreadNotifications, onOpenNotifications)
            AccountMenu(account, initials = uiState.profile?.let { initials(it.name) })
        }
        Text(
            greeting(uiState),
            modifier = Modifier.padding(top = 6.dp).semantics { heading() },
            style = DashboardText.greeting,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            stringResource(R.string.home_subtitle),
            modifier = Modifier.padding(top = 2.dp),
            style = DashboardText.subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** "Good Morning, Asha": the first word of the user's name, or no name until the profile is known. */
@Composable
private fun greeting(uiState: HomeUiState): String {
    // A profile without a name falls back to the email, which makes no greeting.
    val firstName = uiState.profile?.name?.takeUnless { '@' in it }?.trim()?.substringBefore(' ')?.takeIf { it.isNotEmpty() }
    return when (uiState.dayPart) {
        DayPart.Morning ->
            firstName?.let { stringResource(R.string.home_greeting_morning, it) } ?: stringResource(R.string.home_greeting_morning_plain)
        DayPart.Afternoon ->
            firstName?.let { stringResource(R.string.home_greeting_afternoon, it) }
                ?: stringResource(R.string.home_greeting_afternoon_plain)
        DayPart.Evening ->
            firstName?.let { stringResource(R.string.home_greeting_evening, it) } ?: stringResource(R.string.home_greeting_evening_plain)
    }
}

/** The bell, with an amber dot while something is unread. TalkBack says how many. Opens Notifications. */
@Composable
private fun NotificationBell(unread: Long?, onClick: () -> Unit) {
    val unreadCount = unread?.takeIf { it > 0 }
    val hasUnread = unreadCount != null
    val description =
        if (unreadCount != null) {
            pluralStringResource(R.plurals.home_notifications_unread, unreadCount.toPluralQuantity(), unreadCount)
        } else {
            stringResource(R.string.home_notifications)
        }
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Box {
            Icon(
                painterResource(R.drawable.ic_notifications),
                contentDescription = description,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
            if (hasUnread) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-3).dp)
                        .size(10.dp)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                        .padding(2.dp)
                        .background(MaterialTheme.colorScheme.secondary, CircleShape)
                )
            }
        }
    }
}

/** Shown above the page when a refresh couldn't reach everything; what did load is still shown. */
@Composable
private fun RefreshFailedNotice() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            stringResource(R.string.home_refresh_failed),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** The ways to narrow the portfolio figures: everything, one project, or one worksite. */
enum class ScopeMode { Project, Site }

/**
 * "All Projects · By Project · By Site" in a white outlined track; the one in use is filled navy with
 * white words, the others are ink with a hairline between them. "By Project" and "By Site" open a list
 * to choose from (again, to change the choice). The icons drop on narrow phones to keep the words whole.
 * Waits for the portfolio, since the lists come from it. TalkBack reads it as a group of radio buttons.
 */
@Composable
private fun ScopeSelector(scope: PortfolioScope, enabled: Boolean, onSelectAll: () -> Unit, onPick: (ScopeMode) -> Unit) {
    val options =
        listOf(
            ScopeOptionSpec(R.string.home_scope_all, R.drawable.ic_projects, scope == PortfolioScope.All, onSelectAll),
            ScopeOptionSpec(R.string.home_scope_project, R.drawable.ic_organization, scope is PortfolioScope.OneProject) {
                onPick(ScopeMode.Project)
            },
            ScopeOptionSpec(R.string.home_scope_site, R.drawable.ic_location, scope is PortfolioScope.OneSite) { onPick(ScopeMode.Site) }
        )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = TileShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        BoxWithConstraints {
            val showIcons = maxWidth >= MinWidthForScopeIcons * LocalDensity.current.fontScale.coerceAtLeast(1f)
            Row(
                Modifier.padding(3.dp).selectableGroup().alpha(if (enabled) 1f else 0.6f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                options.forEachIndexed { index, option ->
                    if (index > 0) {
                        // The hairline only between two options that aren't filled.
                        val show = !option.selected && !options[index - 1].selected
                        Box(
                            Modifier
                                .size(width = 1.dp, height = 18.dp)
                                .background(if (show) MaterialTheme.colorScheme.outlineVariant else Color.Transparent)
                        )
                    }
                    ScopeOption(stringResource(option.label), option.icon, option.selected, enabled, showIcons, option.onClick)
                }
            }
        }
    }
}

private data class ScopeOptionSpec(val label: Int, val icon: Int, val selected: Boolean, val onClick: () -> Unit)

@Composable
private fun RowScope.ScopeOption(label: String, icon: Int, selected: Boolean, enabled: Boolean, showIcon: Boolean, onClick: () -> Unit) {
    Surface(
        modifier =
        Modifier
            .weight(1f)
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showIcon) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(19.dp))
            Text(label, style = DashboardText.segment, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "Showing Riverside Housing", with a way to choose another project or site. */
@Composable
private fun ScopeBanner(portfolio: Portfolio, scope: PortfolioScope, onChange: (ScopeMode) -> Unit) {
    val (mode, icon, name) =
        when (scope) {
            PortfolioScope.All -> return
            is PortfolioScope.OneProject ->
                Triple(ScopeMode.Project, R.drawable.ic_organization, portfolio.projectsIn(scope).firstOrNull()?.name)
            is PortfolioScope.OneSite ->
                Triple(
                    ScopeMode.Site,
                    R.drawable.ic_location,
                    portfolio.sites.firstOrNull { it.key == scope.siteKey }?.let { siteName(it) }
                )
        }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(TileShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(
                stringResource(R.string.home_scope_label),
                style = DashboardText.small,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                name.orEmpty(),
                style = DashboardText.bodyStrong,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = { onChange(mode) }, modifier = Modifier.heightIn(min = 44.dp)) {
            Text(stringResource(R.string.home_scope_change), style = DashboardText.link)
        }
    }
}

/** A worksite by its street address and city: "12 Marina Road, Kochi". */
internal fun siteName(site: Site): String = listOfNotNull(site.address.line, site.address.city).joinToString(", ")

/** The projects or worksites to narrow the dashboard to, in a sheet from the bottom. The one in use is ticked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScopePickerSheet(
    mode: ScopeMode,
    portfolio: Portfolio,
    selected: PortfolioScope,
    onSelect: (PortfolioScope) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                stringResource(if (mode == ScopeMode.Project) R.string.home_scope_choose_project else R.string.home_scope_choose_site),
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            val options =
                when (mode) {
                    ScopeMode.Project ->
                        portfolio.projects.map { project ->
                            PickerOption(PortfolioScope.OneProject(project.id), project.name, project.place())
                        }
                    ScopeMode.Site ->
                        portfolio.sites.map { site ->
                            PickerOption(
                                PortfolioScope.OneSite(site.key),
                                site.address.line,
                                listOfNotNull(
                                    site.address.city,
                                    pluralStringResource(R.plurals.home_scope_site_projects, site.projects.size, site.projects.size)
                                ).joinToString(" · ")
                            )
                        }
                }
            if (options.isEmpty()) {
                Text(
                    stringResource(if (mode == ScopeMode.Project) R.string.home_scope_no_projects else R.string.home_scope_no_sites),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(Modifier.selectableGroup(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(options, key = { it.scope.toString() }) { option ->
                        PickerRow(option, selected = option.scope == selected, onClick = { onSelect(option.scope) })
                        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = EchnoTheme.colors.cardRule)
                    }
                }
            }
        }
    }
}

private data class PickerOption(val scope: PortfolioScope, val title: String, val detail: String?)

@Composable
private fun PickerRow(option: PickerOption, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                option.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
            option.detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (selected) {
            Icon(painterResource(R.drawable.ic_approvals), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** "Kochi, Kerala", or null when neither is known. */
internal fun PortfolioProject.place(): String? = listOfNotNull(city, state).joinToString(", ").ifEmpty { null }

/** A count as a plural quantity: Android's plurals take an Int. */
internal fun Long.toPluralQuantity(): Int = coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

/** Narrower than this (small phones, large text), the scope options drop their icons to keep their words whole. */
private val MinWidthForScopeIcons = 370.dp

// Previews: made-up figures for the designer's eye only; the app shows nothing it didn't load.

internal val previewPortfolio =
    Portfolio(
        listOf(
            PortfolioProject(
                1,
                "Riverside Housing Project",
                ProjectStatus.Open,
                "Kochi",
                "Kerala",
                SiteAddress("12 Marina Road", "Kochi", "682001"),
                72,
                64
            ),
            PortfolioProject(
                2,
                "SFS Lifestyle Residences",
                ProjectStatus.Approved,
                "Thrissur",
                "Kerala",
                SiteAddress("Swaraj Round", "Thrissur", null),
                63,
                41
            ),
            PortfolioProject(3, "Asset Homes – Phase II", ProjectStatus.OnHold, "Kochi", null, null, 58, 22)
        ),
        totalCount = 3
    )

internal val previewState =
    HomeUiState(
        unreadNotifications = 3,
        portfolio = Stat.Ready(previewPortfolio),
        issues = Stat.Ready(IssueCounts(open = 36, blocked = 4)),
        leaveApprovals = Stat.Ready(14),
        attendanceApprovals = Stat.Ready(0),
        expiringDocuments = Stat.Ready(8),
        grns = Stat.Ready(PeriodCount(186, 171))
    )

@Preview(name = "Light", showSystemUi = true, heightDp = 2200)
@Preview(name = "Dark", showSystemUi = true, heightDp = 2200, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomePreview() {
    EchnoTheme {
        HomeContent(previewState, AccountActions.None, HomeNavigation.None, {}, {}, {}, {}, layoutWidth = LayoutWidth.Compact)
    }
}

@Preview(name = "Narrow, loading", showSystemUi = true, device = "spec:width=360dp,height=740dp,dpi=420")
@Composable
private fun HomeLoadingPreview() {
    EchnoTheme {
        HomeContent(HomeUiState(), AccountActions.None, HomeNavigation.None, {}, {}, {}, {}, layoutWidth = LayoutWidth.Compact)
    }
}

@Preview(name = "Projects failed", showSystemUi = true)
@Composable
private fun HomeErrorPreview() {
    EchnoTheme {
        HomeContent(
            HomeUiState(portfolio = Stat.Failed(AppError.Network), leaveApprovals = Stat.NoAccess, grns = Stat.NoAccess),
            AccountActions.None,
            HomeNavigation.None,
            {},
            {},
            {},
            {},
            layoutWidth = LayoutWidth.Compact
        )
    }
}

@TabletPreviews
@Composable
private fun HomeTabletPreview() {
    EchnoTheme {
        HomeContent(previewState, AccountActions.None, HomeNavigation.None, {}, {}, {}, {}, layoutWidth = LayoutWidth.Expanded)
    }
}
