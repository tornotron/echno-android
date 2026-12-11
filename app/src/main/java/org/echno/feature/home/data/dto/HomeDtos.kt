package org.echno.feature.home.data.dto

import kotlinx.serialization.Serializable

/**
 * `GET /api/v1/project/web/summary`: the backend's `ProjectSummaryDto`, a project without its team,
 * tasks and attachments, but with the team and task counts read in one aggregate. Every field may be
 * missing. Who created or last changed it, its client and its coordinates aren't shown, so they are skipped.
 */
@Serializable
data class ProjectSummaryDto(
    val id: Long,
    val projectName: String? = null,
    val status: String? = null,
    val projectAddress: String? = null,
    val projectCity: String? = null,
    val projectState: String? = null,
    val projectPostalCode: String? = null,
    val progress: Double? = null,
    val memberCount: Long? = null
)

/**
 * `GET /api/v1/issues/web/stats`: how many issues there are, in total and per status. [byStatus] is
 * keyed by the backend's `IssueStatus` names (`open`, `inProgress`, `blocked`, `resolved`, `closed`…).
 */
@Serializable
data class IssueStatsDto(val total: Long = 0, val byStatus: Map<String, Long> = emptyMap())

/** The `{"count": n}` the backend's badge endpoints answer with. */
@Serializable
data class CountDto(val count: Long = 0)
