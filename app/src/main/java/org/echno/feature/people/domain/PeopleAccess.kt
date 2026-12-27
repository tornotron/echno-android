package org.echno.feature.people.domain

/** How far a permission reaches. */
enum class AccessScope {
    /** Everyone and everything in the organization. */
    All,

    /** The projects the person is on. */
    AssignedProjects,

    /** Records linked to the person (they approve it, they are on it). */
    Related,

    /** The person's own records. */
    Own
}

/**
 * Who the user is in the selected organization and what they may do there. [employeeId] is their
 * employee record, null if they have none. [grants] maps each permission (`team:invite`) to the scopes it
 * covers. For deciding what to offer only: the backend checks every request again.
 */
data class PeopleAccess(val organizationId: Long?, val employeeId: Long?, val grants: Map<String, Set<AccessScope>>) {
    /** Whether [permission] reaches the whole organization. */
    fun acrossOrganization(permission: String): Boolean = grants[permission]?.contains(AccessScope.All) == true

    /** Can invite people to join: the Add Employee button. */
    val canInvite: Boolean get() = acrossOrganization(TEAM_INVITE)

    /** Can read every leave request in the organization, not only their own and those waiting on them. */
    val canReadAllLeave: Boolean get() = acrossOrganization(LEAVE_READ)

    /** Can mark attendance for other people: across the organization, or on the projects they are on. */
    val canMarkForOthers: Boolean
        get() = grants[TEAM_CREATE].orEmpty().any { it == AccessScope.All || it == AccessScope.AssignedProjects }

    /** Can decide other people's requests to correct their attendance. */
    val canReviewCorrections: Boolean get() = grants[REGULARISATION_EDIT].orEmpty().isNotEmpty()

    /** Can read everyone's attendance at a project for a day. */
    val canSeeProjectDay: Boolean get() = acrossOrganization(TEAM_READ)

    /** Can open Roles & Permissions. */
    val canSeeRoles: Boolean get() = grants[ACCESS_READ].orEmpty().isNotEmpty()

    /** Can change roles and who holds them, as far as their own roles reach. */
    val canEditRoles: Boolean get() = grants[ACCESS_EDIT].orEmpty().isNotEmpty()

    /** Can change what the role every employee holds allows. */
    val canEditEmployeeRole: Boolean get() = grants[ACCESS_EDIT_EMPLOYEE_ROLE].orEmpty().isNotEmpty()

    companion object {
        const val TEAM_INVITE = "team:invite"
        const val TEAM_CREATE = "team:create"
        const val TEAM_READ = "team:read"
        const val LEAVE_READ = "leave:read"
        const val REGULARISATION_EDIT = "leave-regularisation:edit"
        const val ACCESS_READ = "access:read"
        const val ACCESS_EDIT = "access:edit"
        const val ACCESS_EDIT_EMPLOYEE_ROLE = "access:edit-employee-role"
    }
}
