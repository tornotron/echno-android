package org.echno.feature.organization.data

import javax.inject.Inject
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.map
import org.echno.core.network.safeApiCall
import org.echno.feature.organization.data.dto.OrganizationDto
import org.echno.feature.organization.domain.Organization

interface OrganizationRepository {
    /**
     * The organizations the user belongs to. [memberOf] are the ids from the access token; the
     * first scopes the requests. When the token lists none (no `groups` claim, e.g. the client's
     * mapper is missing), the server is still asked, without a scope: the backend works it out
     * when the user belongs to at most one organization. An invitation accepted since the last sign-in
     * takes effect here, so the list can hold organizations the token doesn't. Empty for an account that
     * is in none.
     */
    suspend fun getMyOrganizations(memberOf: List<Long>): ApiResult<List<Organization>>
}

class DefaultOrganizationRepository @Inject constructor(private val api: OrganizationApi) : OrganizationRepository {
    override suspend fun getMyOrganizations(memberOf: List<Long>): ApiResult<List<Organization>> {
        val scope = memberOf.firstOrNull()
        val user =
            when (val result = safeApiCall { api.getCurrentUser(scope) }) {
                is ApiResult.Success -> result.data
                // An account the backend has no user for yet. That is somebody without an organization, not a failure.
                is ApiResult.Failure -> return if (result.error is AppError.NotFound) ApiResult.Success(emptyList()) else result
            }
        return safeApiCall { api.getOrganizations(user.id, scope) }
            .map { organizations -> organizations.map { it.toDomain() }.sortedBy { it.name.lowercase() } }
    }
}

internal fun OrganizationDto.toDomain() = Organization(
    id = id,
    name = organizationName?.takeIf { it.isNotBlank() } ?: "#$id",
    address = organizationAddress?.takeIf { it.isNotBlank() },
    isActive = isActive != false
)
