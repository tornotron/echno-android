package org.echno.feature.roles

import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.roles.data.RolesRepository
import org.echno.feature.roles.domain.AccessUser
import org.echno.feature.roles.domain.Grant
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.PermissionArea
import org.echno.feature.roles.domain.PermissionSection
import org.echno.feature.roles.domain.RoleAssignment
import org.echno.feature.roles.domain.RoleDetails

/** Keeps the roles and people the test set, applies changes to them, and records each change. */
class FakeRolesRepository(var roles: List<OrgRole> = emptyList(), var users: List<AccessUser> = emptyList()) : RolesRepository {
    var sections: ApiResult<List<PermissionSection>> = ApiResult.Success(listOf(PermissionSection("Money", listOf(finance, wbs))))

    /** Fails every read when set. */
    var readError: AppError? = null

    /** Fails the change with this name ("grants") when set. */
    val writeErrors = mutableMapOf<String, AppError>()
    val writes = mutableListOf<String>()

    override suspend fun getPermissionSections() = readError?.let { ApiResult.Failure(it) } ?: sections

    override suspend fun getRoles(): ApiResult<List<OrgRole>> = read(roles)

    override suspend fun getRole(id: String): ApiResult<OrgRole> = read(roles.firstOrNull { it.id == id })

    override suspend fun getUsers(): ApiResult<List<AccessUser>> = read(users)

    override suspend fun getUser(employeeId: Long): ApiResult<AccessUser> = read(users.firstOrNull { it.employeeId == employeeId })

    override suspend fun createRole(details: RoleDetails): ApiResult<String> = when (val made = write("create") {}) {
        is ApiResult.Failure -> made
        is ApiResult.Success -> {
            roles = roles + role(NEW_ROLE, name = details.name).copy(details = details)
            ApiResult.Success(NEW_ROLE)
        }
    }

    override suspend fun updateRole(id: String, details: RoleDetails) = write("details") { change(id) { it.copy(details = details) } }

    override suspend fun replaceGrants(id: String, grants: Set<Grant>) = write("grants") { change(id) { it.copy(grants = grants) } }

    override suspend fun replaceGrantableRoles(id: String, roleIds: Set<String>) =
        write("grantable") { change(id) { it.copy(grantableRoleIds = roleIds) } }

    override suspend fun deleteRole(id: String) = write("delete") { roles = roles.filterNot { it.id == id } }

    override suspend fun replaceUserRoles(employeeId: Long, roles: List<HeldRole>) = write("userRoles") {
        users = users.map { if (it.employeeId == employeeId) it.copy(roles = roles) else it }
    }

    private fun change(id: String, change: (OrgRole) -> OrgRole) {
        roles = roles.map { if (it.id == id) change(it) else it }
    }

    private fun <T : Any> read(value: T?): ApiResult<T> {
        val error = readError ?: if (value == null) AppError.NotFound(null) else null
        return if (error != null || value == null) ApiResult.Failure(error ?: AppError.NotFound(null)) else ApiResult.Success(value)
    }

    private fun write(name: String, apply: () -> Unit): ApiResult<Unit> {
        writes += name
        writeErrors[name]?.let { return ApiResult.Failure(it) }
        apply()
        return ApiResult.Success(Unit)
    }

    companion object {
        const val NEW_ROLE = "new"
    }
}

/** The user in these tests. */
const val ME = 1L

val finance =
    PermissionArea("finance", "Finance", setOf("read", "create", "approve", "configure"), listOf(AccessScope.All))

/** Can cover some records only. */
val wbs = PermissionArea("wbs", "Work Breakdown", setOf("read", "edit"), listOf(AccessScope.All, AccessScope.AssignedProjects))

/** Changes roles and holds everything on [finance] and [wbs]. */
val rolesAdmin = access("access:read", "access:edit", "finance:read", "finance:create", "finance:approve", "wbs:read", "wbs:edit")

fun access(vararg permissions: String) =
    PeopleAccess(organizationId = 5, employeeId = ME, grants = permissions.associateWith { setOf(AccessScope.All) })

fun grant(permission: String, scope: AccessScope = AccessScope.All) =
    Grant(permission.substringBefore(':'), permission.substringAfter(':'), scope)

fun role(
    id: String,
    name: String = id,
    system: Boolean = false,
    baseline: Boolean = false,
    organizationWideOnly: Boolean = false,
    grants: Set<Grant> = emptySet(),
    heldBy: List<Long> = emptyList(),
    grantable: Set<String> = emptySet()
) = OrgRole(
    id = id,
    details = RoleDetails(name, null, null),
    system = system,
    baseline = baseline,
    carriedOver = false,
    organizationWideOnly = organizationWideOnly,
    grants = grants,
    assignments = heldBy.map { RoleAssignment(it, null) },
    grantableRoleIds = grantable
)

fun user(id: Long, name: String = "Person $id", roles: List<HeldRole> = emptyList()) =
    AccessUser(id, name, email = null, designation = null, active = true, roles = roles, directGrants = emptyList())

/** System Admin, held by the user, who may then assign everything named in [assignable]. */
fun adminRole(vararg assignable: String) = role("admin", "System Admin", system = true, heldBy = listOf(ME), grantable = assignable.toSet())
