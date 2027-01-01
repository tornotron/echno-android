package org.echno.feature.roles.domain

import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess

/** One permission a role gives (`finance:read`) with the records it covers. */
data class Grant(val area: String, val action: String, val scope: AccessScope) {
    val permission: String get() = "$area:$action"
}

/** What a role is called and what it is for. */
data class RoleDetails(val name: String, val subtitle: String?, val description: String?)

/** One person holding a role, on one project or, with none, across the organization. */
data class RoleAssignment(val employeeId: Long, val projectId: Long?)

/** One of the organization's roles: what it gives, who holds it and which roles its holders may assign. */
data class OrgRole(
    val id: String,
    val details: RoleDetails,
    /** System Admin or the baseline: never renamed, deleted or (but for the baseline's permissions) changed. */
    val system: Boolean,
    /** The role every active employee holds without being given it. */
    val baseline: Boolean,
    /** Kept from the roles the organization had before this screen. */
    val carriedOver: Boolean,
    /** Can't be given on one project yet. */
    val organizationWideOnly: Boolean,
    val grants: Set<Grant>,
    val assignments: List<RoleAssignment>,
    val grantableRoleIds: Set<String>,
    /**
     * Holds something this version of the app can't read. Saving sends the whole set of permissions, which
     * would take that away, so such a role's permissions aren't edited here.
     */
    val hasUnreadableGrants: Boolean = false
) {
    val name: String get() = details.name

    /** How many people hold it, each counted once however many projects they hold it on. */
    val holderCount: Int get() = assignments.distinctBy { it.employeeId }.size

    fun toAssignable() = AssignableRole(id, name, details.description, organizationWideOnly)
}

/** What choosing a role to give someone takes. All that is known of a role to those who can't read the roles themselves. */
data class AssignableRole(
    val id: String,
    val name: String,
    val description: String?,
    /** Can't be given on one project yet. */
    val organizationWideOnly: Boolean
)

/** A role a person holds, on one project or, with none, across the organization. */
data class HeldRole(val roleId: String, val projectId: Long?)

/** A permission given to a person directly, on top of their roles. */
data class DirectGrant(val permission: String, val scope: AccessScope?, val projectId: Long?)

/** One employee and the access given to them. */
data class AccessUser(
    val employeeId: Long,
    val name: String,
    val email: String?,
    val designation: String?,
    /** Whether their status still gives them access. */
    val active: Boolean,
    val roles: List<HeldRole>,
    val directGrants: List<DirectGrant>
)

/** A project a role can be given on. */
data class ProjectName(val id: Long, val name: String)

/** Why a role can't be changed by the user. */
enum class RoleLock { ViewOnly, SystemRole, HeldByYou, NotAssignable, UnreadablePermissions }

/**
 * The organization's roles and what the user may do with them. Mirrors the backend's rules so the screens
 * offer only what it will accept; the backend checks each change again.
 */
data class RoleDirectory(val access: PeopleAccess, val roles: List<OrgRole>) {
    private val byId = roles.associateBy { it.id }

    /** The roles any role the user holds lists as theirs to give. */
    private val assignableIds: Set<String> = roles.filter(::heldByUser).flatMapTo(mutableSetOf()) { it.grantableRoleIds }

    fun role(id: String): OrgRole? = byId[id]

    fun heldByUser(role: OrgRole): Boolean = access.employeeId != null && role.assignments.any { it.employeeId == access.employeeId }

    /**
     * Can give this role to people, or take it from them: any role of the user's lists it. The baseline is never
     * given: everyone has it.
     */
    fun canAssign(role: OrgRole): Boolean = access.canEditRoles && !role.baseline && role.id in assignableIds

    fun canEditDetails(role: OrgRole): Boolean = canAssign(role) && !role.system

    /** Nobody changes what they hold themselves; the baseline's permissions need a permission of their own. */
    fun canEditGrants(role: OrgRole): Boolean = when {
        role.hasUnreadableGrants -> false
        role.baseline -> access.canEditRoles && access.canEditEmployeeRole
        else -> canEditDetails(role) && !heldByUser(role)
    }

    fun canEditGrantableRoles(role: OrgRole): Boolean = canEditDetails(role) && !heldByUser(role)

    fun canEdit(role: OrgRole): Boolean = canEditDetails(role) || canEditGrants(role)

    /** A role that stands in for one of the older ones stays, even when nobody holds it. */
    fun mayBeDeleted(role: OrgRole): Boolean = canEditDetails(role) && !role.organizationWideOnly

    /** Why some or all of the role can't be changed; null when all of it can. */
    fun lock(role: OrgRole): RoleLock? = when {
        !access.canEditRoles -> RoleLock.ViewOnly
        role.baseline && canEditGrants(role) -> null
        role.hasUnreadableGrants -> RoleLock.UnreadablePermissions
        role.system -> RoleLock.SystemRole
        !canAssign(role) -> RoleLock.NotAssignable
        heldByUser(role) -> RoleLock.HeldByYou
        else -> null
    }
}
