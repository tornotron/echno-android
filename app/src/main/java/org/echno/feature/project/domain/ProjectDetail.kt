package org.echno.feature.project.domain

import java.time.LocalDate

/** A project as its own page shows it: what the list shows, and the rest. Details the backend left out are null or empty. */
data class ProjectDetail(
    val project: Project,
    val description: String?,
    /** The street address, as one line; the city and state are on [project]. */
    val address: String?,
    val postalCode: String?,
    /** Marked completed by an admin while some of its tasks weren't. */
    val completedManually: Boolean,
    val createdOn: LocalDate?,
    val updatedOn: LocalDate?,
    val team: List<TeamMember>,
    val tasks: List<ProjectTask>,
    val attachments: List<ProjectAttachment>
)

data class TeamMember(val id: Long, val name: String, val designation: String?, val phone: String?)

data class ProjectTask(
    val id: Long,
    val title: String,
    val status: TaskStatus?,
    /** Completion from 0 to 100. */
    val progress: Int?,
    val startDate: LocalDate?,
    val endDate: LocalDate?
)

/** A file attached to the project. [url] is a download link that expires, so it is fetched with the project. */
data class ProjectAttachment(val id: Long, val fileName: String?, val url: String?, val contentType: String?, val sizeBytes: Long?)

/** The backend's task `status`, sent as these exact strings. */
enum class TaskStatus(val apiValue: String) {
    Upcoming("upcoming"),
    OnGoing("onGoing"),
    OnHold("onHold"),
    Completed("completed")
}
