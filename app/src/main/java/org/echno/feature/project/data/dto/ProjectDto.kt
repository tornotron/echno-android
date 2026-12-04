package org.echno.feature.project.data.dto

import kotlinx.serialization.Serializable

/**
 * `GET /api/v1/project`: the backend's `ProjectDto`, only what the list shows. Every field may be missing.
 * Its team, tasks and attachments come along in the response but are skipped.
 */
@Serializable
data class ProjectDto(
    val id: Long,
    val projectName: String? = null,
    val status: String? = null,
    val projectType: String? = null,
    val projectCity: String? = null,
    val projectState: String? = null,
    val progress: Double? = null,
    val startDate: String? = null,
    val endDate: String? = null
)
