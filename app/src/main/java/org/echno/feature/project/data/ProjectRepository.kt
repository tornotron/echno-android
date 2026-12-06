package org.echno.feature.project.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlin.math.roundToInt
import org.echno.core.network.ApiResult
import org.echno.core.network.safeApiCall
import org.echno.feature.project.data.dto.ProjectAttachmentDto
import org.echno.feature.project.data.dto.ProjectDetailDto
import org.echno.feature.project.data.dto.ProjectDto
import org.echno.feature.project.data.dto.ProjectEmployeeDto
import org.echno.feature.project.data.dto.ProjectTaskDto
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectAttachment
import org.echno.feature.project.domain.ProjectDetail
import org.echno.feature.project.domain.ProjectPage
import org.echno.feature.project.domain.ProjectStatus
import org.echno.feature.project.domain.ProjectTask
import org.echno.feature.project.domain.ProjectType
import org.echno.feature.project.domain.TaskStatus
import org.echno.feature.project.domain.TeamMember

interface ProjectRepository {
    /** One page of the selected organization's projects, oldest first. [page] is zero-based. */
    suspend fun getProjects(page: Int, pageSize: Int): ApiResult<ProjectPage>

    /** One of the selected organization's projects, with its team, tasks and attachments. */
    suspend fun getProject(id: Long): ApiResult<ProjectDetail>
}

class DefaultProjectRepository @Inject constructor(private val api: ProjectApi) : ProjectRepository {
    override suspend fun getProjects(page: Int, pageSize: Int): ApiResult<ProjectPage> = safeApiCall {
        val result = api.getProjects(pageNo = page, pageSize = pageSize)
        ProjectPage(result.content.map { it.toDomain() }, isLast = result.last, totalCount = result.totalElements)
    }

    override suspend fun getProject(id: Long): ApiResult<ProjectDetail> = safeApiCall { api.getProject(id).toDomain() }
}

/** Lenient like the profile mapper: a value the app doesn't recognise is left out rather than failing the list. */
internal fun ProjectDto.toDomain() = Project(
    id = id,
    name = projectName.orBlankNull() ?: "#$id",
    status = status.toProjectStatus(),
    type = projectType.toProjectType(),
    city = projectCity.orBlankNull(),
    state = projectState.orBlankNull(),
    progress = progress.toPercent(),
    startDate = startDate.toLocalDateOrNull(),
    endDate = endDate.toLocalDateOrNull()
)

/** As lenient as the list, so a project reads the same on its page as on its card. */
internal fun ProjectDetailDto.toDomain() = ProjectDetail(
    project =
    Project(
        id = id,
        name = projectName.orBlankNull() ?: "#$id",
        status = status.toProjectStatus(),
        type = projectType.toProjectType(),
        city = projectCity.orBlankNull(),
        state = projectState.orBlankNull(),
        progress = progress.toPercent(),
        startDate = startDate.toLocalDateOrNull(),
        endDate = endDate.toLocalDateOrNull()
    ),
    description = description.orBlankNull(),
    address = projectAddress.orBlankNull(),
    postalCode = projectPostalCode.orBlankNull(),
    completedManually = completedManually == true,
    createdOn = createdAt.toLocalDateOrNull(),
    updatedOn = updatedAt.toLocalDateOrNull(),
    team = employees.orEmpty().map { it.toDomain() },
    tasks = tasks.orEmpty().map { it.toDomain() },
    attachments = attachments.orEmpty().map { it.toDomain() }
)

private fun ProjectEmployeeDto.toDomain() = TeamMember(
    id = id,
    name = employeeName.orBlankNull() ?: "#$id",
    designation = designation.orBlankNull(),
    phone = phoneNumber.orBlankNull()
)

private fun ProjectTaskDto.toDomain() = ProjectTask(
    id = id,
    title = title.orBlankNull() ?: "#$id",
    status = TaskStatus.entries.firstOrNull { it.apiValue.equals(status, ignoreCase = true) },
    progress = progress.toPercent(),
    startDate = startDate.toLocalDateOrNull(),
    endDate = endDate.toLocalDateOrNull()
)

private fun ProjectAttachmentDto.toDomain() = ProjectAttachment(
    id = id,
    fileName = fileName.orBlankNull(),
    url = url.orBlankNull(),
    contentType = contentType.orBlankNull(),
    sizeBytes = fileSize?.takeIf { it >= 0 }
)

private fun String?.toProjectStatus(): ProjectStatus? = ProjectStatus.entries.firstOrNull { it.apiValue.equals(this, ignoreCase = true) }

private fun String?.toProjectType(): ProjectType? = ProjectType.entries.firstOrNull { it.apiValue.equals(this, ignoreCase = true) }

private fun Double?.toPercent(): Int? = this?.takeIf { it.isFinite() }?.roundToInt()?.coerceIn(0, 100)

private fun String?.orBlankNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

/** The backend sends Java `LocalDateTime` ("2026-09-01T00:00:00"); the app only shows the date. */
private fun String?.toLocalDateOrNull(): LocalDate? = this?.let {
    try {
        LocalDateTime.parse(it).toLocalDate()
    } catch (e: DateTimeParseException) {
        null
    }
}
