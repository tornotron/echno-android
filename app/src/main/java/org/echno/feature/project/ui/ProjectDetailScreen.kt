package org.echno.feature.project.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import org.echno.R
import org.echno.core.designsystem.component.DetailCard
import org.echno.core.designsystem.component.DetailRow
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.HeaderBackLink
import org.echno.core.designsystem.component.HorizonHeader
import org.echno.core.designsystem.component.LabeledValue
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.RowActionButton
import org.echno.core.designsystem.component.SectionHeader
import org.echno.core.designsystem.component.SiteTag
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.ContactLauncher
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.TabletPreviews
import org.echno.core.ui.currentLayoutWidth
import org.echno.core.ui.messageRes
import org.echno.core.ui.rememberContactLauncher
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectAttachment
import org.echno.feature.project.domain.ProjectDetail
import org.echno.feature.project.domain.ProjectStatus
import org.echno.feature.project.domain.ProjectTask
import org.echno.feature.project.domain.ProjectType
import org.echno.feature.project.domain.TaskStatus
import org.echno.feature.project.domain.TeamMember
import timber.log.Timber

@Composable
fun ProjectDetailScreen(
    projectId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProjectDetailViewModel =
        hiltViewModel<ProjectDetailViewModel, ProjectDetailViewModel.Factory>(creationCallback = { it.create(projectId) })
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ProjectDetailContent(uiState = uiState, onRetry = viewModel::retry, onBack = onBack, modifier = modifier)
}

/**
 * The horizon header with the project's name, what and where it is, then the numbered sections:
 * Overview, Site, Team, Tasks, Attachments. A section with nothing in it is left out, and numbering
 * follows what's shown. Tablets on their side put the sections in two columns: the project on the
 * left, its people, work and files on the right.
 */
@Composable
fun ProjectDetailContent(
    uiState: ProjectDetailUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth(),
    contacts: ContactLauncher = rememberContactLauncher(),
    onOpenLink: (String) -> Unit = rememberLinkOpener()
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val detail = (uiState as? ProjectDetailUiState.Loaded)?.detail
        Column(Modifier.fillMaxSize().then(if (detail != null) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
            HorizonHeader {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HeaderBackLink(onBack)
                    Text(
                        detail?.project?.name ?: stringResource(R.string.project_detail_title),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall
                    )
                    detail?.let { projectSubtitle(it.project) }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = EchnoTheme.colors.onHeaderMuted)
                    }
                }
            }
            when (uiState) {
                ProjectDetailUiState.Loading -> LoadingState(Modifier.weight(1f))
                is ProjectDetailUiState.Error ->
                    ErrorState(
                        title = stringResource(R.string.project_detail_error_title),
                        message = stringResource(uiState.error.messageRes()),
                        onRetry = onRetry,
                        modifier = Modifier.weight(1f)
                    )
                is ProjectDetailUiState.Loaded ->
                    DetailSections(
                        uiState.detail,
                        wide = layoutWidth == LayoutWidth.Expanded,
                        contacts = contacts,
                        onOpenLink = onOpenLink,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
            }
        }
    }
}

@Composable
private fun DetailSections(
    detail: ProjectDetail,
    wide: Boolean,
    contacts: ContactLauncher,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sections = sectionsFor(detail, contacts, onOpenLink)
    val numbered: List<Pair<Section, @Composable () -> Unit>> =
        sections.mapIndexed { index, section ->
            section to @Composable {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(index + 1, section.title)
                    section.content()
                }
            }
        }
    Column(
        modifier =
        modifier
            .widthIn(max = if (wide) 1040.dp else 640.dp)
            .navigationBarsPadding()
            .padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    numbered.filter { (section) -> section.leftColumn }.forEach { (_, show) -> show() }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    numbered.filterNot { (section) -> section.leftColumn }.forEach { (_, show) -> show() }
                }
            }
        } else {
            numbered.forEach { (_, show) -> show() }
        }
        record(detail)?.let {
            Text(
                it,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** A titled section. [leftColumn] places it on the left when the sections sit in two columns. */
private class Section(val title: String, val leftColumn: Boolean, val content: @Composable () -> Unit)

@Composable
private fun sectionsFor(detail: ProjectDetail, contacts: ContactLauncher, onOpenLink: (String) -> Unit): List<Section> {
    val project = detail.project
    val sections = mutableListOf<Section>()
    val hasOverview =
        project.status != null || project.progress != null || detail.description != null ||
            project.startDate != null || project.endDate != null
    if (hasOverview) {
        sections += Section(stringResource(R.string.project_section_overview), leftColumn = true) { OverviewCard(detail) }
    }
    val site =
        listOfNotNull(
            detail.address?.let { stringResource(R.string.project_label_address) to it },
            project.city?.let { stringResource(R.string.project_label_city) to it },
            project.state?.let { stringResource(R.string.project_label_state) to it },
            detail.postalCode?.let { stringResource(R.string.project_label_postal_code) to it }
        )
    if (site.isNotEmpty()) {
        sections += Section(stringResource(R.string.project_section_site), leftColumn = true) {
            DetailCard { site.forEachIndexed { index, (label, value) -> DetailRow(label, value, showRule = index < site.lastIndex) } }
        }
    }
    if (detail.team.isNotEmpty()) {
        sections += Section(stringResource(R.string.project_section_team), leftColumn = false) { TeamCard(detail.team, contacts) }
    }
    if (detail.tasks.isNotEmpty()) {
        sections += Section(stringResource(R.string.project_section_tasks), leftColumn = false) { TasksCard(detail.tasks) }
    }
    if (detail.attachments.isNotEmpty()) {
        sections += Section(stringResource(R.string.project_section_attachments), leftColumn = false) {
            AttachmentsCard(detail.attachments, onOpenLink)
        }
    }
    return sections
}

/** The status and how far along, what the project is, and when it runs; a rule between each part that's there. */
@Composable
private fun OverviewCard(detail: ProjectDetail) {
    val project = detail.project
    val parts = mutableListOf<@Composable () -> Unit>()
    if (project.status != null || project.progress != null) {
        parts += {
            Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                project.status?.let { SiteTag(stringResource(it.labelRes()), tone = it.tone()) }
                project.progress?.let { ProjectProgress(it) }
                if (detail.completedManually) {
                    Text(
                        stringResource(R.string.project_completed_manually),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    detail.description?.let { description ->
        parts += { Text(description, modifier = Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.bodyLarge) }
    }
    if (project.startDate != null || project.endDate != null) {
        parts += {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val notSet = "—"
                LabeledValue(
                    stringResource(R.string.project_label_start_date),
                    project.startDate?.format(projectDateFormat()) ?: notSet,
                    Modifier.weight(1f).padding(vertical = 14.dp)
                )
                LabeledValue(
                    stringResource(R.string.project_label_end_date),
                    project.endDate?.format(projectDateFormat()) ?: notSet,
                    Modifier.weight(1f).padding(vertical = 14.dp)
                )
            }
        }
    }
    DetailCard {
        parts.forEachIndexed { index, part ->
            if (index > 0) HorizontalDivider(color = EchnoTheme.colors.cardRule)
            part()
        }
    }
}

/** A bar and "35% Complete": how far along a project is, on its card and its page. */
@Composable
internal fun ProjectProgress(progress: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primaryContainer
        )
        Text(stringResource(R.string.projects_progress, progress), style = MaterialTheme.typography.bodySmall)
    }
}

/** Who works on it and their role, with a way to call them where the device can dial. */
@Composable
private fun TeamCard(team: List<TeamMember>, contacts: ContactLauncher) {
    val call = stringResource(R.string.project_action_call)
    DetailCard {
        team.forEachIndexed { index, member ->
            val phone = member.phone
            val action: (@Composable RowScope.() -> Unit)? =
                if (phone != null && contacts.canDial) {
                    { RowActionButton(call, stringResource(R.string.project_call_description, member.name)) { contacts.dial(phone) } }
                } else {
                    null
                }
            ItemRow(member.name, member.designation, showRule = index < team.lastIndex, trailing = action)
        }
    }
}

/** Each task's title and status, how far along it is and when it runs. */
@Composable
private fun TasksCard(tasks: List<ProjectTask>) {
    DetailCard {
        tasks.forEachIndexed { index, task ->
            val progress = task.progress?.let { stringResource(R.string.projects_progress, it) }
            val supporting = listOfNotNull(progress, dateRange(task.startDate, task.endDate)).joinToString(" · ").ifEmpty { null }
            val status = task.status
            val tag: (@Composable RowScope.() -> Unit)? =
                if (status != null) {
                    { SiteTag(stringResource(status.labelRes()), tone = status.tone()) }
                } else {
                    null
                }
            ItemRow(task.title, supporting, showRule = index < tasks.lastIndex, trailing = tag)
        }
    }
}

/** Each file's name, kind and size, and a way to open it. */
@Composable
private fun AttachmentsCard(attachments: List<ProjectAttachment>, onOpenLink: (String) -> Unit) {
    val context = LocalContext.current
    val open = stringResource(R.string.project_action_open)
    DetailCard {
        attachments.forEachIndexed { index, attachment ->
            val name = attachment.fileName ?: stringResource(R.string.project_attachment_unnamed)
            val kind = attachment.fileName?.substringAfterLast('.', "")?.takeIf { it.isNotEmpty() && it.length <= 5 }?.uppercase()
            val size = attachment.sizeBytes?.let { Formatter.formatShortFileSize(context, it) }
            val url = attachment.url
            val action: (@Composable RowScope.() -> Unit)? =
                if (url != null) {
                    { RowActionButton(open, stringResource(R.string.project_open_description, name)) { onOpenLink(url) } }
                } else {
                    null
                }
            ItemRow(
                name,
                listOfNotNull(kind, size).joinToString(" · ").ifEmpty { null },
                showRule = index < attachments.lastIndex,
                trailing = action
            )
        }
    }
}

/**
 * A title over a muted line, with something on the right (a status, an action). TalkBack reads the
 * text and a status as one item; an action stays its own.
 */
@Composable
private fun ItemRow(title: String, supporting: String?, showRule: Boolean, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics(mergeDescendants = true) {}.padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                supporting?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            trailing?.invoke(this)
        }
        if (showRule) HorizontalDivider(color = EchnoTheme.colors.cardRule)
    }
}

/** "Created 1 Aug 2026 · Updated 28 Aug 2026", leaving out what isn't known. */
@Composable
private fun record(detail: ProjectDetail): String? = listOfNotNull(
    detail.createdOn?.let { stringResource(R.string.project_created_on, it.format(projectDateFormat())) },
    detail.updatedOn?.let { stringResource(R.string.project_updated_on, it.format(projectDateFormat())) }
).joinToString(" · ").ifEmpty { null }

/** Opens an attachment's link in whatever app handles it, usually the browser. */
@Composable
private fun rememberLinkOpener(): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    return remember(uriHandler) {
        { url ->
            try {
                uriHandler.openUri(url)
            } catch (e: IllegalArgumentException) {
                // No app on the device opens it. The link is signed, so it isn't logged.
                Timber.w(e, "No app to open an attachment")
            }
        }
    }
}

private val previewDetail =
    ProjectDetail(
        project =
        Project(
            42,
            "Tower B, Riverside Residences",
            ProjectStatus.Open,
            ProjectType.Residential,
            city = "Kochi",
            state = "Kerala",
            progress = 35,
            startDate = LocalDate.of(2026, 9, 1),
            endDate = LocalDate.of(2027, 6, 30)
        ),
        description = "Twelve-storey residential tower, two basement levels, handover Q2 2027.",
        address = "12 Marine Drive, Ernakulam",
        postalCode = "682031",
        completedManually = false,
        createdOn = LocalDate.of(2026, 8, 1),
        updatedOn = LocalDate.of(2026, 11, 28),
        team =
        listOf(
            TeamMember(7, "Ravi Kumar", "Site Engineer", "9847012345"),
            TeamMember(8, "Priya Nair", "Project Manager", null)
        ),
        tasks =
        listOf(
            ProjectTask(108, "Pour foundation slab", TaskStatus.Completed, 100, LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 7)),
            ProjectTask(109, "Column reinforcement, levels 1–3", TaskStatus.OnGoing, 45, LocalDate.of(2026, 10, 1), null)
        ),
        attachments = listOf(ProjectAttachment(88, "site-plan-rev3.pdf", "https://example.com/a", "application/pdf", 284_410))
    )

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ProjectDetailPreview() {
    EchnoTheme {
        ProjectDetailContent(ProjectDetailUiState.Loaded(previewDetail), onRetry = {}, onBack = {})
    }
}

@TabletPreviews
@Composable
private fun ProjectDetailTabletPreview() {
    EchnoTheme {
        ProjectDetailContent(ProjectDetailUiState.Loaded(previewDetail), onRetry = {}, onBack = {}, layoutWidth = LayoutWidth.Expanded)
    }
}

@Preview(showSystemUi = true)
@Composable
private fun ProjectDetailLoadingPreview() {
    EchnoTheme {
        ProjectDetailContent(ProjectDetailUiState.Loading, onRetry = {}, onBack = {})
    }
}
