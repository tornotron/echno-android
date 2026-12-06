package org.echno.feature.project.domain

import java.time.LocalDate

/** A project as the list shows it. Details the backend left out are null. */
data class Project(
    val id: Long,
    val name: String,
    val status: ProjectStatus?,
    val type: ProjectType?,
    val city: String?,
    val state: String?,
    /** Completion from 0 to 100. */
    val progress: Int?,
    val startDate: LocalDate?,
    val endDate: LocalDate?
)

/**
 * One page of projects; [isLast] when there are no more to load. [totalCount] is how many projects
 * there are across all pages, or null when it isn't known.
 */
data class ProjectPage(val projects: List<Project>, val isLast: Boolean, val totalCount: Long? = null)

/** The backend's project `status`, sent as these exact strings. */
enum class ProjectStatus(val apiValue: String) {
    Open("open"),
    Upcoming("upcoming"),
    Approved("approved"),
    OnHold("onHold"),
    Completed("completed"),
    Closed("closed"),
    Dropped("dropped"),
    Cancelled("cancelled")
}

/** The backend's `projectType`: what kind of construction it is. */
enum class ProjectType(val apiValue: String) {
    Residential("RESIDENTIAL"),
    Commercial("COMMERCIAL"),
    Industrial("INDUSTRIAL"),
    Infrastructure("INFRASTRUCTURE"),
    Institutional("INSTITUTIONAL"),
    MixedUse("MIXED_USE"),
    Other("OTHER")
}
