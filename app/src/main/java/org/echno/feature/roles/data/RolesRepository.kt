package org.echno.feature.roles.data

import javax.inject.Inject
import org.echno.core.network.ApiResult
import org.echno.core.network.safeApiCall
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.roles.data.dto.AccessAreaDto
import org.echno.feature.roles.data.dto.AccessCatalogDto
import org.echno.feature.roles.data.dto.AccessGrantDto
import org.echno.feature.roles.data.dto.AccessGrantsRequestDto
import org.echno.feature.roles.data.dto.AccessRoleDto
import org.echno.feature.roles.data.dto.AccessRoleIdsRequestDto
import org.echno.feature.roles.data.dto.AccessRoleRequestDto
import org.echno.feature.roles.data.dto.AccessUserDto
import org.echno.feature.roles.data.dto.AccessUserRoleDto
import org.echno.feature.roles.data.dto.AccessUserRolesRequestDto
import org.echno.feature.roles.domain.AccessUser
import org.echno.feature.roles.domain.DirectGrant
import org.echno.feature.roles.domain.Grant
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.domain.OrgRole
import org.echno.feature.roles.domain.PermissionArea
import org.echno.feature.roles.domain.PermissionSection
import org.echno.feature.roles.domain.RoleAssignment
import org.echno.feature.roles.domain.RoleDetails
import org.echno.feature.roles.domain.toSend

interface RolesRepository {
    /** Everything a role can be given, section by section, in the order to show it. */
    suspend fun getPermissionSections(): ApiResult<List<PermissionSection>>

    /** The organization's roles, the one everyone holds first. */
    suspend fun getRoles(): ApiResult<List<OrgRole>>

    suspend fun getRole(id: String): ApiResult<OrgRole>

    /** Every employee and the access given to them, by name. */
    suspend fun getUsers(): ApiResult<List<AccessUser>>

    suspend fun getUser(employeeId: Long): ApiResult<AccessUser>

    /** Makes a role with no permissions and gives its id. */
    suspend fun createRole(details: RoleDetails): ApiResult<String>

    suspend fun updateRole(id: String, details: RoleDetails): ApiResult<Unit>

    /** Replaces all the role's permissions. */
    suspend fun replaceGrants(id: String, grants: Set<Grant>): ApiResult<Unit>

    /** Replaces the roles this role's holders may assign. */
    suspend fun replaceGrantableRoles(id: String, roleIds: Set<String>): ApiResult<Unit>

    suspend fun deleteRole(id: String): ApiResult<Unit>

    /** Replaces all the roles the person holds. */
    suspend fun replaceUserRoles(employeeId: Long, roles: List<HeldRole>): ApiResult<Unit>
}

class DefaultRolesRepository @Inject constructor(private val api: RolesApi) : RolesRepository {
    override suspend fun getPermissionSections(): ApiResult<List<PermissionSection>> = safeApiCall { api.getCatalog().toDomain() }

    override suspend fun getRoles(): ApiResult<List<OrgRole>> = safeApiCall { api.getRoles().map { it.toDomain() } }

    override suspend fun getRole(id: String): ApiResult<OrgRole> = safeApiCall { api.getRole(id).toDomain() }

    override suspend fun getUsers(): ApiResult<List<AccessUser>> = safeApiCall { api.getUsers().map { it.toDomain() } }

    override suspend fun getUser(employeeId: Long): ApiResult<AccessUser> = safeApiCall { api.getUser(employeeId).toDomain() }

    override suspend fun createRole(details: RoleDetails): ApiResult<String> = safeApiCall { api.createRole(details.toRequest()).id }

    override suspend fun updateRole(id: String, details: RoleDetails): ApiResult<Unit> =
        safeApiCall { api.updateRole(id, details.toRequest()) }

    override suspend fun replaceGrants(id: String, grants: Set<Grant>): ApiResult<Unit> = safeApiCall {
        api.replaceGrants(id, AccessGrantsRequestDto(grants.toSend().map { AccessGrantDto(it.permission, it.scope.apiValue()) }))
    }

    override suspend fun replaceGrantableRoles(id: String, roleIds: Set<String>): ApiResult<Unit> =
        safeApiCall { api.replaceGrantableRoles(id, AccessRoleIdsRequestDto(roleIds.toList())) }

    override suspend fun deleteRole(id: String): ApiResult<Unit> = safeApiCall { api.deleteRole(id) }

    override suspend fun replaceUserRoles(employeeId: Long, roles: List<HeldRole>): ApiResult<Unit> = safeApiCall {
        api.replaceUserRoles(employeeId, AccessUserRolesRequestDto(roles.map { AccessUserRoleDto(it.roleId, it.projectId) }))
    }
}

private fun RoleDetails.toRequest() = AccessRoleRequestDto(name, subtitle, description)

/** The sections in the backend's order, then any it didn't list. A section with nothing to offer is left out. */
internal fun AccessCatalogDto.toDomain(): List<PermissionSection> {
    val bySection = areas.groupBy { it.section.orBlankNull() ?: OTHER_SECTION }
    return (sections + bySection.keys).distinct().mapNotNull { name ->
        val offered = bySection[name].orEmpty().map { it.toDomain() }.filter { it.actions.isNotEmpty() }
        if (offered.isEmpty()) null else PermissionSection(name, offered)
    }
}

private fun AccessAreaDto.toDomain() = PermissionArea(
    id = id,
    label = label.orBlankNull() ?: id,
    actions = actions.filter { it.enforced }.mapTo(linkedSetOf()) { it.action },
    scopes =
    when {
        !scopeAware -> listOf(AccessScope.All)
        id in AREAS_BY_PROJECT -> listOf(AccessScope.All, AccessScope.AssignedProjects)
        else -> AccessScope.entries
    }
)

internal fun AccessRoleDto.toDomain(): OrgRole {
    val readable = grants.mapNotNull { it.toDomain() }
    return OrgRole(
        id = id,
        details = RoleDetails(name.orBlankNull() ?: id, subtitle.orBlankNull(), description.orBlankNull()),
        system = system,
        baseline = baseline,
        carriedOver = carriedOver,
        organizationWideOnly = organizationWideOnly,
        grants = readable.toSet(),
        assignments = assignments.map { RoleAssignment(it.employeeId, it.projectId) },
        grantableRoleIds = grantableRoleIds.toSet(),
        hasUnreadableGrants = readable.size < grants.size
    )
}

private fun AccessGrantDto.toDomain(): Grant? {
    val scope = scope.toScope() ?: return null
    val area = permission.substringBefore(':', "").ifEmpty { return null }
    return Grant(area, permission.substringAfter(':'), scope)
}

internal fun AccessUserDto.toDomain() = AccessUser(
    employeeId = employeeId,
    name = name.orBlankNull() ?: email.orBlankNull() ?: "#$employeeId",
    email = email.orBlankNull(),
    designation = designation.orBlankNull(),
    active = active,
    roles = roles.map { HeldRole(it.roleId, it.projectId) },
    directGrants = grants.map { DirectGrant(it.permission, it.scope.toScope(), it.projectId) }
)

private fun String?.toScope(): AccessScope? = AccessScope.entries.firstOrNull { it.apiValue() == this }

private fun AccessScope.apiValue(): String = when (this) {
    AccessScope.All -> "ALL"
    AccessScope.AssignedProjects -> "ASSIGNED_PROJECTS"
    AccessScope.Related -> "RELATED"
    AccessScope.Own -> "OWN"
}

private fun String?.orBlankNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private const val OTHER_SECTION = "Other"

/**
 * Areas whose records are told apart only by their project, so a permission covers all of them or those on
 * the person's projects. The catalog doesn't say which these are (the backend's `ScopeAwareArea.byProject`);
 * one missing here is offered two choices the backend then refuses.
 */
private val AREAS_BY_PROJECT =
    setOf(
        "client-remarks",
        "documents",
        "inspections",
        "ncrs",
        "payment-reversals",
        "people-dashboard",
        "progress",
        "progress-bills",
        "wbs"
    )
