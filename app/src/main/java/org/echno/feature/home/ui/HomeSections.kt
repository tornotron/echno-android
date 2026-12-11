package org.echno.feature.home.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import org.echno.R
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.messageRes
import org.echno.feature.home.domain.IssueCounts
import org.echno.feature.home.domain.PeriodCount
import org.echno.feature.home.domain.PortfolioProject
import org.echno.feature.home.domain.PortfolioScope
import org.echno.feature.home.domain.PortfolioSummary

// The sections of the dashboard, top to bottom, drawn to the reference design: four figures across,
// five shortcuts across, in the dashboard's small type (HomeText). Where a phone is too narrow or the
// system text too large for that, the grids show fewer across rather than squeezing the words.

/** The project figures for the chosen scope, or why there are none: loading, not for this role, failed. */
@Composable
internal fun PortfolioSections(uiState: HomeUiState, navigation: HomeNavigation, onRetry: () -> Unit, wide: Boolean) {
    when (val portfolio = uiState.portfolio) {
        Stat.Loading -> SectionLoading()
        Stat.NoAccess -> NoteCard(stringResource(R.string.home_portfolio_no_access))
        is Stat.Failed ->
            ErrorCard(stringResource(R.string.home_portfolio_error_title), stringResource(portfolio.error.messageRes()), onRetry)
        is Stat.Ready -> {
            val summary = remember(portfolio.value, uiState.scope) { portfolio.value.summarize(uiState.scope) }
            SummaryCards(summary, uiState.issues)
            if (portfolio.value.isPartial && uiState.scope == PortfolioScope.All) {
                Text(
                    stringResource(R.string.home_portfolio_partial, portfolio.value.projects.size, portfolio.value.totalCount),
                    style = HomeText.small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ProgressCard(summary, navigation.onOpenReports)
            ProjectsOverview(summary.overview, shown = if (wide) 5 else 3, navigation)
        }
    }
}

// Summary cards

/**
 * Projects, worksites, workforce and open issues, each on its own pale tint: the icon, the figure, what
 * it counts, and a pill with a fact that goes with it (how many are active, how many blocked). The
 * backend keeps no history, so the pills are facts, not changes.
 */
@Composable
private fun SummaryCards(summary: PortfolioSummary, issues: Stat<IssueCounts>) {
    val colors = EchnoTheme.colors
    val number = rememberNumberFormat()
    AdaptiveGrid(columns = fourOrTwo(), count = 4, gap = 8.dp) { index, modifier ->
        when (index) {
            0 ->
                StatCard(
                    R.drawable.ic_projects,
                    colors.info,
                    colors.infoContainer,
                    number.format(summary.projectCount),
                    stringResource(R.string.home_stat_projects),
                    modifier
                ) {
                    GoodChip(pluralStringResource(R.plurals.home_stat_projects_active, summary.activeCount, summary.activeCount))
                }
            1 ->
                StatCard(
                    R.drawable.ic_location,
                    colors.success,
                    colors.successContainer,
                    number.format(summary.siteCount),
                    stringResource(R.string.home_stat_sites),
                    modifier
                ) {
                    if (summary.cityCount > 0) {
                        GoodChip(pluralStringResource(R.plurals.home_stat_sites_cities, summary.cityCount, summary.cityCount))
                    }
                }
            2 ->
                StatCard(
                    R.drawable.ic_people,
                    colors.info,
                    colors.violetContainer,
                    summary.teamMemberCount?.let { number.format(it) },
                    stringResource(R.string.home_stat_team),
                    modifier
                ) {
                    val teams = summary.overview.count { it.memberCount != null }
                    if (teams > 0) GoodChip(pluralStringResource(R.plurals.home_stat_team_teams, teams, teams))
                }
            else ->
                StatCard(
                    R.drawable.ic_warning,
                    colors.danger,
                    colors.warningContainer,
                    (issues as? Stat.Ready)?.value?.open?.let { number.format(it) },
                    stringResource(R.string.home_stat_issues),
                    modifier
                ) {
                    when (issues) {
                        is Stat.Ready -> {
                            val blocked = issues.value.blocked
                            val text = pluralStringResource(R.plurals.home_stat_issues_blocked, blocked.toPluralQuantity(), blocked)
                            if (blocked > 0) FigureChip(text, colors.danger, colors.dangerContainer) else GoodChip(text)
                        }
                        Stat.NoAccess -> PlainChip(stringResource(R.string.home_chip_no_access))
                        is Stat.Failed -> PlainChip(stringResource(R.string.home_chip_failed))
                        Stat.Loading -> Unit
                    }
                }
        }
    }
}

/** One figure on a tint with a faint edge of its colour. The pill sits at the bottom, level across the row. */
@Composable
private fun StatCard(
    @DrawableRes icon: Int,
    tint: Color,
    container: Color,
    value: String?,
    label: String,
    modifier: Modifier,
    chip: @Composable () -> Unit
) {
    Surface(
        modifier.semantics(mergeDescendants = true) {},
        shape = TileShape,
        color = container,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.14f))
    ) {
        Column(Modifier.fillMaxHeight().padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
            Spacer(Modifier.height(6.dp))
            FigureText(value)
            Text(label, style = HomeText.label, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            Spacer(Modifier.weight(1f).heightIn(min = 6.dp))
            chip()
        }
    }
}

/** A figure, large and bold; a dash while it isn't known. */
@Composable
private fun FigureText(value: String?) {
    Text(
        value ?: stringResource(R.string.home_value_missing),
        style = HomeText.figure,
        color = if (value != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
    )
}

@Composable
private fun GoodChip(text: String) {
    FigureChip(text, EchnoTheme.colors.success, EchnoTheme.colors.successContainer)
}

@Composable
private fun PlainChip(text: String) {
    FigureChip(text, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
}

// Portfolio progress

/**
 * The average completion of the projects in scope: the figure on the left, a thick navy bar on the right,
 * and under them Planned, Actual and Variance. The backend keeps no planned baseline and no history, so
 * Planned and Variance are "Coming soon" and there is no month-on-month change.
 */
@Composable
private fun ProgressCard(summary: PortfolioSummary, onOpenReports: () -> Unit) {
    val average = summary.averageProgress
    val percent = average?.let { stringResource(R.string.projects_progress_value, it) }
    WhiteCard {
        Column(Modifier.padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 14.dp)) {
            SectionTitle(
                stringResource(R.string.home_progress_title),
                action = stringResource(R.string.home_progress_view_report),
                onAction = onOpenReports,
                style = HomeText.cardTitle
            )
            Row(
                Modifier.padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(0.38f).semantics(mergeDescendants = true) {}) {
                    Text(
                        percent ?: stringResource(R.string.home_value_missing),
                        style = HomeText.bigFigure,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (average != null) {
                            pluralStringResource(R.plurals.home_progress_basis, summary.averagedProjectCount, summary.averagedProjectCount)
                        } else {
                            stringResource(R.string.home_progress_none)
                        },
                        style = HomeText.small,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FillBar(average ?: 0, MaterialTheme.colorScheme.primary, Modifier.weight(0.62f), height = 10.dp)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(end = 6.dp).height(IntrinsicSize.Min)) {
                ProgressFigure(stringResource(R.string.home_progress_planned), Modifier.weight(1f)) { SmallComingSoonTag() }
                StripDivider()
                ProgressFigure(stringResource(R.string.home_progress_actual), Modifier.weight(1f)) {
                    Text(percent ?: stringResource(R.string.home_value_missing), style = HomeText.bodyStrong)
                }
                StripDivider()
                ProgressFigure(stringResource(R.string.home_progress_variance), Modifier.weight(1f)) { SmallComingSoonTag() }
            }
        }
    }
}

@Composable
private fun ProgressFigure(label: String, modifier: Modifier, value: @Composable () -> Unit) {
    Column(
        modifier.semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, style = HomeText.small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        value()
    }
}

@Composable
private fun StripDivider() {
    VerticalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

// Projects overview

/**
 * The first [shown] projects in scope, work under way first, in one card: a tile, the name with where it
 * is and its workforce, a green bar with the percentage, and a chevron. Each opens its project.
 */
@Composable
private fun ProjectsOverview(projects: List<PortfolioProject>, shown: Int, navigation: HomeNavigation) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(
            stringResource(R.string.home_projects_title),
            action = stringResource(R.string.home_projects_view_all),
            onAction = navigation.onOpenProjects
        )
        if (projects.isEmpty()) {
            NoteCard(stringResource(R.string.home_projects_empty))
        } else {
            WhiteCard {
                BoxWithConstraints {
                    val barWidth = (maxWidth * 0.24f).coerceIn(56.dp, 140.dp)
                    Column {
                        val visible = projects.take(shown)
                        visible.forEachIndexed { index, project ->
                            ProjectRow(project, barWidth, onOpen = { navigation.onOpenProject(project.id) })
                            if (index < visible.lastIndex) {
                                // From the text, as in the design: the tiles stand apart.
                                HorizontalDivider(
                                    Modifier.padding(start = 12.dp + ThumbWidth + 12.dp, end = 12.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectRow(project: PortfolioProject, barWidth: Dp, onOpen: () -> Unit) {
    val number = rememberNumberFormat()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.projects_action_view), role = Role.Button, onClick = onOpen)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProjectThumb()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(project.name, style = HomeText.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val workforce =
                project.memberCount?.let { pluralStringResource(R.plurals.home_projects_team, it.toPluralQuantity(), number.format(it)) }
            listOfNotNull(project.city, workforce).joinToString("  |  ").ifEmpty { null }?.let {
                Text(
                    it,
                    style = HomeText.small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        project.progress?.let { progress ->
            FillBar(progress, EchnoTheme.colors.success, Modifier.width(barWidth), height = 6.dp)
            Text(
                stringResource(R.string.projects_progress_value, progress),
                modifier = Modifier.widthIn(min = 34.dp),
                style = HomeText.bodyStrong,
                textAlign = TextAlign.End
            )
        }
        Chevron(16.dp)
    }
}

/**
 * Where the design shows a photo of the site. The backend's project list carries no picture, so every
 * project gets the same tile, shaped like the photo.
 */
@Composable
private fun ProjectThumb() {
    Box(
        Modifier
            .size(width = ThumbWidth, height = 36.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(EchnoTheme.colors.infoContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_organization),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = EchnoTheme.colors.info
        )
    }
}

private val ThumbWidth = 56.dp

// Quick actions

/**
 * The shortcuts as white tiles, five across as in the design (four or three on small phones or with
 * large text), each an outlined icon over a two-line label.
 */
@Composable
internal fun QuickActionsSection(onQuickAction: (QuickAction) -> Unit) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.home_actions_title))
        AdaptiveGrid(
            columns = { width ->
                (5 downTo 3).firstOrNull { columns -> (width - TileGap * (columns - 1)) / columns >= 62.dp * fontScale } ?: 3
            },
            count = QuickAction.entries.size,
            gap = TileGap
        ) { index, modifier ->
            val action = QuickAction.entries[index]
            val title = stringResource(action.titleRes)
            Surface(
                onClick = { onQuickAction(action) },
                modifier = modifier.heightIn(min = 72.dp).semantics { contentDescription = title },
                shape = TileShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = cardBorder()
            ) {
                Column(
                    Modifier.padding(horizontal = 3.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                ) {
                    Icon(
                        painterResource(action.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        twoLines(title),
                        modifier = Modifier.clearAndSetSemantics {},
                        style = HomeText.tile.copy(hyphens = Hyphens.Auto),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3
                    )
                }
            }
        }
    }
}

/** "Log Safety Observation" as "Log Safety" over "Observation": broken before the last word, as the design draws every label. */
private fun twoLines(title: String): String {
    val at = title.lastIndexOf(' ')
    return if (at > 0) title.substring(0, at) + "\n" + title.substring(at + 1) else title
}

private val TileGap = 6.dp

// Attention

/**
 * What waits on the user, one row each in a card: asset documents lapsing within a week and their
 * approval queues, each only when there is something. The queues are the user's own, so a role without
 * approvals sees none. Material requisitions can't be counted yet, so their row is "Coming soon".
 */
@Composable
internal fun AttentionSection(uiState: HomeUiState, navigation: HomeNavigation) {
    val colors = EchnoTheme.colors
    val stats = listOf(uiState.expiringDocuments, uiState.leaveApprovals, uiState.attendanceApprovals)
    val rows =
        buildList {
            uiState.expiringDocuments.countOrNull()?.let {
                add(
                    AttentionItem(
                        R.drawable.ic_warning,
                        colors.dangerContainer,
                        colors.danger,
                        pluralStringResource(R.plurals.home_attention_documents, it.toPluralQuantity(), it),
                        navigation.onOpenAssets
                    )
                )
            }
            uiState.leaveApprovals.countOrNull()?.let {
                add(
                    AttentionItem(
                        R.drawable.ic_account,
                        colors.warningContainer,
                        colors.amberText,
                        pluralStringResource(R.plurals.home_attention_leave, it.toPluralQuantity(), it),
                        navigation.onOpenApprovals
                    )
                )
            }
            uiState.attendanceApprovals.countOrNull()?.let {
                add(
                    AttentionItem(
                        R.drawable.ic_attendance,
                        colors.successContainer,
                        colors.success,
                        pluralStringResource(R.plurals.home_attention_attendance, it.toPluralQuantity(), it),
                        navigation.onOpenApprovals
                    )
                )
            }
            add(
                AttentionItem(
                    R.drawable.ic_materials,
                    colors.infoContainer,
                    colors.info,
                    stringResource(R.string.home_attention_requisitions),
                    onOpen = null
                )
            )
        }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(
            stringResource(R.string.home_attention_title),
            action = stringResource(R.string.home_attention_view_all),
            onAction = navigation.onOpenApprovals
        )
        WhiteCard {
            // Only the "Coming soon" row: say why the rest is empty.
            if (rows.size == 1) {
                when {
                    stats.any { it == Stat.Loading } -> SectionLoading(height = 48.dp)
                    stats.none { it is Stat.Failed } -> CardNote(stringResource(R.string.home_attention_clear))
                }
            }
            if (stats.any { it is Stat.Failed }) CardNote(stringResource(R.string.home_attention_partial))
            rows.forEachIndexed { index, item ->
                if (index > 0 || rows.size == 1) {
                    HorizontalDivider(Modifier.padding(start = 50.dp, end = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
                AttentionRow(item)
            }
        }
    }
}

private data class AttentionItem(
    @param:DrawableRes val icon: Int,
    val container: Color,
    val tint: Color,
    val text: String,
    /** Null while the item isn't available yet: it shows "Coming soon" and does nothing. */
    val onOpen: (() -> Unit)?
)

@Composable
private fun AttentionRow(item: AttentionItem) {
    val clickable = item.onOpen?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier
    Row(
        Modifier
            .fillMaxWidth()
            .then(clickable)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(item.icon, item.container, item.tint, size = 26.dp, iconSize = 16.dp)
        Text(item.text, modifier = Modifier.weight(1f), style = HomeText.body, color = MaterialTheme.colorScheme.onSurface)
        if (item.onOpen != null) Chevron(16.dp) else SmallComingSoonTag()
    }
}

/** A count worth raising: loaded and more than none. */
private fun Stat<Long>.countOrNull(): Long? = (this as? Stat.Ready)?.value?.takeIf { it > 0 }

// Across your portfolio

/**
 * Activity over the last 7, 30 or 90 days, four white cards across. Goods received notes are counted for
 * the period and compared with the one before it. The backend can't count inspections, safety compliance
 * or QC results by date yet, so those cards show "Coming soon" where the figure would be.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActivitySection(range: TimeRange, grns: Stat<PeriodCount>, onSelectRange: (TimeRange) -> Unit) {
    val colors = EchnoTheme.colors
    val navy = MaterialTheme.colorScheme.primary
    val number = rememberNumberFormat()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.home_activity_title),
                modifier = Modifier.semantics { heading() },
                style = HomeText.sectionTitle,
                color = MaterialTheme.colorScheme.onSurface
            )
            RangeSelector(range, onSelectRange)
        }
        AdaptiveGrid(columns = fourOrTwo(), count = 4, gap = 8.dp) { index, modifier ->
            when (index) {
                0 -> MetricCard(R.drawable.ic_hard_hat, navy, stringResource(R.string.home_metric_inspections), null, modifier)
                1 -> MetricCard(R.drawable.ic_compliance, colors.success, stringResource(R.string.home_metric_safety), null, modifier)
                2 -> {
                    val value =
                        when (grns) {
                            is Stat.Ready -> number.format(grns.value.current)
                            else -> stringResource(R.string.home_value_missing)
                        }
                    MetricCard(R.drawable.ic_truck, navy, stringResource(R.string.home_metric_grns), value, modifier) {
                        when (grns) {
                            is Stat.Ready -> Trend(grns.value, range)
                            Stat.NoAccess -> PlainChip(stringResource(R.string.home_chip_no_access))
                            is Stat.Failed -> PlainChip(stringResource(R.string.home_chip_failed))
                            Stat.Loading -> Unit
                        }
                    }
                }
                else -> MetricCard(R.drawable.ic_inspections, navy, stringResource(R.string.home_metric_qc), null, modifier)
            }
        }
    }
}

/**
 * A white card: a coloured icon, the figure, what it counts, and a pill under them. A null [value] is a
 * figure the backend can't give yet: "Coming soon" stands in its place.
 */
@Composable
private fun MetricCard(
    @DrawableRes icon: Int,
    tint: Color,
    label: String,
    value: String?,
    modifier: Modifier,
    chip: @Composable () -> Unit = {}
) {
    Surface(
        modifier.semantics(mergeDescendants = true) {},
        shape = TileShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Column(Modifier.fillMaxHeight().padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
            Spacer(Modifier.height(6.dp))
            if (value != null) {
                Text(value, style = HomeText.figure, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            } else {
                // As tall as a figure, so the labels line up across the row.
                Box(Modifier.height(24.dp), contentAlignment = Alignment.CenterStart) { SmallComingSoonTag() }
            }
            Text(label, style = HomeText.label, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            Spacer(Modifier.weight(1f).heightIn(min = 6.dp))
            chip()
        }
    }
}

/**
 * The change against the period before: "↑ +9%" in green, "↓ -4%" in red, or the plain difference when the
 * period before had none. TalkBack hears what it compares with.
 */
@Composable
private fun Trend(count: PeriodCount, range: TimeRange) {
    val previous = count.previous ?: return
    val percent = count.changePercent
    val difference = count.current - previous
    val text =
        if (percent != null) stringResource(R.string.home_trend_percent, percent) else stringResource(R.string.home_trend_count, difference)
    val description = stringResource(R.string.home_trend_description, text, range.days.toInt())
    val colors = EchnoTheme.colors
    val modifier = Modifier.clearAndSetSemantics { contentDescription = description }
    when {
        difference > 0 -> FigureChip(text, colors.success, colors.successContainer, modifier, up = true)
        difference < 0 -> FigureChip(text, colors.danger, colors.dangerContainer, modifier, up = false)
        else -> FigureChip(text, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant, modifier)
    }
}

/** "7D · 30D · 90D" on a grey track; the chosen period filled navy. TalkBack reads each as "Last 7 days" and so on. */
@Composable
private fun RangeSelector(selected: TimeRange, onSelect: (TimeRange) -> Unit) {
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(3.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TimeRange.entries.forEach { range ->
                val isSelected = range == selected
                val description = stringResource(range.descriptionRes())
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(range) })
                        .semantics { contentDescription = description }
                        .heightIn(min = 32.dp)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(range.labelRes()),
                        modifier = Modifier.clearAndSetSemantics {},
                        style = HomeText.segment,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun TimeRange.labelRes(): Int = when (this) {
    TimeRange.Week -> R.string.home_range_week
    TimeRange.Month -> R.string.home_range_month
    TimeRange.Quarter -> R.string.home_range_quarter
}

private fun TimeRange.descriptionRes(): Int = when (this) {
    TimeRange.Week -> R.string.home_range_week_description
    TimeRange.Month -> R.string.home_range_month_description
    TimeRange.Quarter -> R.string.home_range_quarter_description
}

// Shared pieces

/** A white card on the page, set off by the hairline. */
@Composable
private fun WhiteCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Column { content() }
    }
}

/** A sentence in a white card, for a section with nothing to list. */
@Composable
private fun NoteCard(text: String) {
    WhiteCard { CardNote(text) }
}

@Composable
private fun CardNote(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        style = HomeText.body,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** What failed, why, and Retry, in place of a section. */
@Composable
private fun ErrorCard(title: String, message: String, onRetry: () -> Unit) {
    WhiteCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(
                    R.drawable.ic_warning,
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                    size = 36.dp,
                    iconSize = 20.dp
                )
                Text(title, style = HomeText.cardTitle)
            }
            Text(message, style = HomeText.body)
            OutlineButton(stringResource(R.string.action_retry), onClick = onRetry, height = 48.dp)
        }
    }
}

/** A spinner holding a section's place while it loads. */
@Composable
private fun SectionLoading(height: Dp = 220.dp) {
    Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
    }
}

/**
 * Four across as in the design, while each card keeps room for its words at the user's text size;
 * otherwise two by two.
 */
@Composable
private fun fourOrTwo(): (Dp) -> Int {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    return { width -> if ((width - 8.dp * 3) / 4 >= 82.dp * fontScale) 4 else 2 }
}

/**
 * [count] cells in rows of equal width and equal height, as many across as [columns] says for the width
 * available. A short last row keeps the cells' width, so they line up with the rows above.
 */
@Composable
private fun AdaptiveGrid(
    columns: (Dp) -> Int,
    count: Int,
    gap: Dp,
    cell: @Composable (index: Int, modifier: Modifier) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = columns(maxWidth).coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            (0 until count).chunked(across).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { index -> cell(index, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Whole numbers grouped the way the device's language writes them ("2,840", "2.840"). */
@Composable
private fun rememberNumberFormat(): NumberFormat = remember { NumberFormat.getIntegerInstance() }
