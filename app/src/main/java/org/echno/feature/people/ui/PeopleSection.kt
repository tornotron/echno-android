package org.echno.feature.people.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.echno.R
import org.echno.feature.people.domain.PeopleAccess

/**
 * The parts of the People module, in the order the section menu lists them. Navigation decides what each
 * opens. Roles & Permissions is listed only for those who may read it ([PeopleAccess.canSeeRoles]).
 */
enum class PeopleSection(
    @param:StringRes val titleRes: Int,
    @param:StringRes val descriptionRes: Int,
    @param:DrawableRes val iconRes: Int
) {
    Employees(R.string.people_section_employees, R.string.people_section_employees_description, R.drawable.ic_people),
    Attendance(R.string.people_section_attendance, R.string.people_section_attendance_description, R.drawable.ic_attendance),
    Leaves(R.string.people_section_leaves, R.string.people_section_leaves_description, R.drawable.ic_calendar),
    RolesPermissions(R.string.people_section_roles, R.string.people_section_roles_description, R.drawable.ic_shield);

    companion object {
        /** The shortcuts under the figures, in the order the design shows them. */
        val shortcuts: List<PeopleSection> = listOf(Employees, Attendance, Leaves)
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
