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

    companion object {
        const val TEAM_INVITE = "team:invite"
        const val LEAVE_READ = "leave:read"
    }
}
