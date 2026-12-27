package org.echno.feature.roles.data

import org.echno.feature.roles.data.dto.AccessCatalogDto
import org.echno.feature.roles.data.dto.AccessGrantsRequestDto
import org.echno.feature.roles.data.dto.AccessRoleCreatedDto
import org.echno.feature.roles.data.dto.AccessRoleDto
import org.echno.feature.roles.data.dto.AccessRoleIdsRequestDto
import org.echno.feature.roles.data.dto.AccessRoleRequestDto
import org.echno.feature.roles.data.dto.AccessUserDto
import org.echno.feature.roles.data.dto.AccessUserRolesRequestDto
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/**
 * The organization's roles, their permissions and who holds them. The paths say "web" but there are no
 * others. Reading needs `access:read`, changing `access:edit`. A change answers with no body, and each PUT
 * replaces the whole of what it names. Runs after an organization is chosen: `OrganizationInterceptor`
 * adds `X-Organization-Id`.
 */
interface RolesApi {
    @GET("api/v1/access/web/catalog")
    suspend fun getCatalog(): AccessCatalogDto

    /** The baseline role first, then the rest by name. */
    @GET("api/v1/access/web/roles")
    suspend fun getRoles(): List<AccessRoleDto>

    @GET("api/v1/access/web/roles/{roleId}")
    suspend fun getRole(@Path("roleId") roleId: String): AccessRoleDto

    /** Every employee, by name, in one answer: the backend doesn't page or search them. */
    @GET("api/v1/access/web/users")
    suspend fun getUsers(): List<AccessUserDto>

    @GET("api/v1/access/web/users/{employeeId}")
    suspend fun getUser(@Path("employeeId") employeeId: Long): AccessUserDto

    /** A new role has no permissions until they are set. 409 when the name is taken. */
    @POST("api/v1/access/web/roles")
    suspend fun createRole(@Body request: AccessRoleRequestDto): AccessRoleCreatedDto

    @PUT("api/v1/access/web/roles/{roleId}")
    suspend fun updateRole(@Path("roleId") roleId: String, @Body request: AccessRoleRequestDto)

    @PUT("api/v1/access/web/roles/{roleId}/grants")
    suspend fun replaceGrants(@Path("roleId") roleId: String, @Body request: AccessGrantsRequestDto)

    @PUT("api/v1/access/web/roles/{roleId}/grantable-roles")
    suspend fun replaceGrantableRoles(@Path("roleId") roleId: String, @Body request: AccessRoleIdsRequestDto)

    /** 422 while anyone holds the role. */
    @DELETE("api/v1/access/web/roles/{roleId}")
    suspend fun deleteRole(@Path("roleId") roleId: String)

    @PUT("api/v1/access/web/users/{employeeId}/roles")
    suspend fun replaceUserRoles(@Path("employeeId") employeeId: Long, @Body request: AccessUserRolesRequestDto)
}
