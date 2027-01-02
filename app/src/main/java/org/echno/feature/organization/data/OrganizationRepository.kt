package org.echno.feature.organization.data

import javax.inject.Inject
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.OrganizationInterceptor.Companion.NO_ORGANIZATION
import org.echno.core.network.map
import org.echno.core.network.safeApiCall
import org.echno.feature.organization.data.dto.OrganizationDto
import org.echno.feature.organization.domain.Organization

interface OrganizationRepository {
    /**
     * The organizations the user belongs to, from the backend's own records. It is asked without naming an
     * organization, so the answer is right even when the selected one, or one the token still lists, is no
     * longer theirs. [memberOf] are the ids from the access token, for a backend older than December 2026:
     * it refuses that question (400) from a member of several, and is asked again in the first one's name.
     * An invitation accepted since the last sign-in takes effect here, so the list can hold organizations
     * the token doesn't. Empty for an account that is in none.
     */
    suspend fun getMyOrganizations(memberOf: List<Long>): ApiResult<List<Organization>>
}

class DefaultOrganizationRepository @Inject constructor(private val api: OrganizationApi) : OrganizationRepository {
    override suspend fun getMyOrganizations(memberOf: List<Long>): ApiResult<List<Organization>> {
        val unscoped = organizationsAs(NO_ORGANIZATION)
        val scope = memberOf.firstOrNull()
        val refused = (unscoped as? ApiResult.Failure)?.error is AppError.Validation
        val result = if (refused && scope != null) organizationsAs(scope.toString()) else unscoped
        return result.map { organizations -> organizations.map { it.toDomain() }.sortedBy { it.name.lowercase() } }
    }

    private suspend fun organizationsAs(scope: String): ApiResult<List<OrganizationDto>> {
        val user =
            when (val result = safeApiCall { api.getCurrentUser(scope) }) {
                is ApiResult.Success -> result.data
                // An account the backend has no user for yet. That is somebody without an organization, not a failure.
                is ApiResult.Failure -> return if (result.error is AppError.NotFound) ApiResult.Success(emptyList()) else result
            }
        return safeApiCall { api.getOrganizations(user.id, scope) }
    }
}

internal fun OrganizationDto.toDomain() = Organization(
    id = id,
    name = organizationName?.takeIf { it.isNotBlank() } ?: "#$id",
    address = organizationAddress?.takeIf { it.isNotBlank() },
    isActive = isActive != false
)
