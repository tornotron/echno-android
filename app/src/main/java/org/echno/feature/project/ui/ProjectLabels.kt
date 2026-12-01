package org.echno.feature.project.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.echno.R
import org.echno.core.designsystem.component.SiteTagTone
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectStatus
import org.echno.feature.project.domain.ProjectType
import org.echno.feature.project.domain.TaskStatus

@StringRes
fun ProjectStatus.labelRes(): Int = when (this) {
    ProjectStatus.Open -> R.string.project_status_open
    ProjectStatus.Upcoming -> R.string.project_status_upcoming
    ProjectStatus.Approved -> R.string.project_status_approved
    ProjectStatus.OnHold -> R.string.project_status_on_hold
    ProjectStatus.Completed -> R.string.project_status_completed
    ProjectStatus.Closed -> R.string.project_status_closed
    ProjectStatus.Dropped -> R.string.project_status_dropped
    ProjectStatus.Cancelled -> R.string.project_status_cancelled
}

/** Navy for work under way, amber for work waiting, green for done, plain for projects that ended otherwise. */
fun ProjectStatus.tone(): SiteTagTone = when (this) {
    ProjectStatus.Open, ProjectStatus.Approved -> SiteTagTone.Navy
    ProjectStatus.Upcoming, ProjectStatus.OnHold -> SiteTagTone.Amber
    ProjectStatus.Completed -> SiteTagTone.Green
    ProjectStatus.Closed, ProjectStatus.Dropped, ProjectStatus.Cancelled -> SiteTagTone.Neutral
}

@StringRes
fun ProjectType.labelRes(): Int = when (this) {
    ProjectType.Residential -> R.string.project_type_residential
    ProjectType.Commercial -> R.string.project_type_commercial
    ProjectType.Industrial -> R.string.project_type_industrial
    ProjectType.Infrastructure -> R.string.project_type_infrastructure
    ProjectType.Institutional -> R.string.project_type_institutional
    ProjectType.MixedUse -> R.string.project_type_mixed_use
    ProjectType.Other -> R.string.project_type_other
}

@StringRes
fun TaskStatus.labelRes(): Int = when (this) {
    TaskStatus.Upcoming -> R.string.task_status_upcoming
    TaskStatus.OnGoing -> R.string.task_status_ongoing
    TaskStatus.OnHold -> R.string.task_status_on_hold
    TaskStatus.Completed -> R.string.task_status_completed
}

/** The same colours as a project's status. */
fun TaskStatus.tone(): SiteTagTone = when (this) {
    TaskStatus.OnGoing -> SiteTagTone.Navy
    TaskStatus.Upcoming, TaskStatus.OnHold -> SiteTagTone.Amber
    TaskStatus.Completed -> SiteTagTone.Green
}

/** "Mixed Use · Chennai, Tamil Nadu", leaving out what isn't known; null when nothing is. */
@Composable
internal fun projectSubtitle(project: Project): String? {
    val place = listOfNotNull(project.city, project.state).joinToString(", ").ifEmpty { null }
    val type = project.type?.let { stringResource(it.labelRes()) }
    return listOfNotNull(type, place).joinToString(" · ").ifEmpty { null }
}

/** "1 Sep 2026 – 30 Jun 2027", "From 1 Sep 2026" or "Until 30 Jun 2027"; null when neither date is known. */
@Composable
internal fun dateRange(start: LocalDate?, end: LocalDate?): String? {
    val from = start?.format(projectDateFormat())
    val until = end?.format(projectDateFormat())
    return when {
        from != null && until != null -> stringResource(R.string.projects_dates, from, until)
        from != null -> stringResource(R.string.projects_dates_from, from)
        until != null -> stringResource(R.string.projects_dates_until, until)
        else -> null
    }
}

// Localized: the device's language and region decide the order and month names.
internal fun projectDateFormat(): DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
