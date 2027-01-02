package org.echno.core.network

import javax.inject.Inject
import okhttp3.Interceptor
import okhttp3.Response
import org.echno.core.session.SelectedOrganization

/**
 * Adds `X-Organization-Id` to every request, read by the backend's `TenantFilter`.
 *
 * Skipped when no organization is selected, and when a call already sets the header itself
 * (e.g. acting on a specific organization from the org picker). A call that must not be tied to the
 * selected one sets it to [NO_ORGANIZATION], and is sent without the header.
 */
class OrganizationInterceptor @Inject constructor(private val selectedOrganization: SelectedOrganization) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val explicit = request.header(HEADER)
        if (explicit == NO_ORGANIZATION) return chain.proceed(request.newBuilder().removeHeader(HEADER).build())
        val organizationId = selectedOrganization.id.value
        if (organizationId == null || explicit != null) {
            return chain.proceed(request)
        }
        return chain.proceed(request.newBuilder().header(HEADER, organizationId.toString()).build())
    }

    companion object {
        const val HEADER = "X-Organization-Id"

        /** For calls that ask across all of the user's organizations. */
        const val NO_ORGANIZATION = ""
    }
}
