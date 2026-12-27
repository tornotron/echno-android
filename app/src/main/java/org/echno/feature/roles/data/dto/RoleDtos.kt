package org.echno.feature.roles.data.dto

import kotlinx.serialization.Serializable

/** `GET /api/v1/access/web/catalog`: every area a role can reach, in the order to show them. */
@Serializable
data class AccessCatalogDto(val sections: List<String> = emptyList(), val areas: List<AccessAreaDto> = emptyList())

@Serializable
data class AccessAreaDto(
    val id: String,
    val label: String? = null,
    val section: String? = null,
    val actions: List<AccessActionDto> = emptyList(),
    /** Whether a permission on the area can cover fewer than all records. */
    val scopeAware: Boolean = false
)

/** [enforced] when some endpoint checks the action; the backend refuses to grant one that none does. */
@Serializable
data class AccessActionDto(val action: String, val enforced: Boolean = false)

/** `<area>:<action>` and `ALL`, `ASSIGNED_PROJECTS`, `RELATED` or `OWN`. Read and sent. */
@Serializable
data class AccessGrantDto(val permission: String, val scope: String)

@Serializable
data class AccessAssignmentDto(val employeeId: Long, val projectId: Long? = null)

@Serializable
data class AccessRoleDto(
    val id: String,
    val name: String? = null,
    val subtitle: String? = null,
    val description: String? = null,
    val system: Boolean = false,
    val baseline: Boolean = false,
    val carriedOver: Boolean = false,
    val organizationWideOnly: Boolean = false,
    val grants: List<AccessGrantDto> = emptyList(),
    val assignments: List<AccessAssignmentDto> = emptyList(),
    val grantableRoleIds: List<String> = emptyList()
)

@Serializable
data class AccessUserDto(
    val employeeId: Long,
    val name: String? = null,
    val email: String? = null,
    val designation: String? = null,
    val active: Boolean = false,
    val roles: List<AccessUserRoleDto> = emptyList(),
    val grants: List<AccessUserGrantDto> = emptyList()
)

/** A role a person holds. [projectId] is null when it holds across the organization. Read and sent. */
@Serializable
data class AccessUserRoleDto(val roleId: String, val projectId: Long? = null)

@Serializable
data class AccessUserGrantDto(val permission: String, val scope: String? = null, val projectId: Long? = null)

@Serializable
data class AccessRoleRequestDto(val name: String, val subtitle: String?, val description: String?)

@Serializable
data class AccessRoleCreatedDto(val id: String)

/** Each of these replaces the whole set. */
@Serializable
data class AccessGrantsRequestDto(val grants: List<AccessGrantDto>)

@Serializable
data class AccessRoleIdsRequestDto(val roleIds: List<String>)

@Serializable
data class AccessUserRolesRequestDto(val roles: List<AccessUserRoleDto>)
