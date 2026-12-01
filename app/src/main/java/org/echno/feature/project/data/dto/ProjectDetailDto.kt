package org.echno.feature.project.data.dto

import kotlinx.serialization.Serializable

/**
 * `GET /api/v1/project/{id}`: the same backend `ProjectDto` as the list, read in full for the
 * project's own page. Every field may be missing. The ids of who created or last changed it, its
 * client and its coordinates aren't shown, so they are skipped.
 */
@Serializable
data class ProjectDetailDto(
    val id: Long,
    val projectName: String? = null,
    val description: String? = null,
    val status: String? = null,
    val projectType: String? = null,
    val projectAddress: String? = null,
    val projectCity: String? = null,
    val projectState: String? = null,
    val projectPostalCode: String? = null,
    val progress: Double? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val completedManually: Boolean? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val employees: List<ProjectEmployeeDto>? = null,
    val tasks: List<ProjectTaskDto>? = null,
    val attachments: List<ProjectAttachmentDto>? = null
)

/** The backend's `EmployeeDto`, only who they are and how to reach them. */
@Serializable
data class ProjectEmployeeDto(
    val id: Long,
    val employeeName: String? = null,
    val designation: String? = null,
    val phoneNumber: String? = null
)

/** The backend's `TaskDto`, without its people, issues and attachments. */
@Serializable
data class ProjectTaskDto(
    val id: Long,
    val title: String? = null,
    val status: String? = null,
    val progress: Double? = null,
    val startDate: String? = null,
    val endDate: String? = null
)

/** The backend's `AttachmentDto`. [url] is a download link that expires after a while. */
@Serializable
data class ProjectAttachmentDto(
    val id: Long,
    val fileName: String? = null,
    val url: String? = null,
    val contentType: String? = null,
    val fileSize: Long? = null
)
