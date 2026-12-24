package org.echno.feature.people.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.echno.R

/**
 * The parts of the People module, in the order the section menu lists them. Navigation decides what each
 * opens: Employees, Attendance and Leaves have their screens; the others open a "Coming soon" page until the backend
 * and the app have them (roles and permissions, contracts, training and reports have no backend yet).
 */
enum class PeopleSection(
    @param:StringRes val titleRes: Int,
    @param:StringRes val descriptionRes: Int,
    @param:DrawableRes val iconRes: Int
) {
    Employees(R.string.people_section_employees, R.string.people_section_employees_description, R.drawable.ic_people),
    Attendance(R.string.people_section_attendance, R.string.people_section_attendance_description, R.drawable.ic_attendance),
    Leaves(R.string.people_section_leaves, R.string.people_section_leaves_description, R.drawable.ic_calendar),
    Organisation(R.string.people_section_organisation, R.string.people_section_organisation_description, R.drawable.ic_hierarchy),
    RolesPermissions(R.string.people_section_roles, R.string.people_section_roles_description, R.drawable.ic_shield),
    Contracts(R.string.people_section_contracts, R.string.people_section_contracts_description, R.drawable.ic_documents),
    Training(R.string.people_section_training, R.string.people_section_training_description, R.drawable.ic_projects),
    WorkforceReports(R.string.people_section_reports, R.string.people_section_reports_description, R.drawable.ic_reports);

    companion object {
        /** The shortcuts under the figures, in the order the design shows them. */
        val shortcuts: List<PeopleSection> = listOf(Employees, Attendance, Organisation, Leaves)
    }
}

/**
 * Where the People dashboard leads. The dashboard doesn't know the other screens: navigation hands these in.
 */
data class PeopleNavigation(
    val onOpenSection: (PeopleSection) -> Unit,
    /** Inviting someone to join, offered to those whose role can. */
    val onAddEmployee: () -> Unit
) {
    companion object {
        /** For previews and tests. */
        val None = PeopleNavigation({}, {})
    }
}
