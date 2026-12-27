package org.echno.feature.roles.data

import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.echno.core.network.ApiResult
import org.echno.core.network.map
import org.echno.feature.people.data.PeopleRepository
import org.echno.feature.project.data.ProjectRepository
import org.echno.feature.roles.domain.ProjectName
import org.echno.feature.roles.domain.RoleDirectory

/** Puts together what each roles screen starts from. */
class RoleLoader @Inject constructor(
    private val roles: RolesRepository,
    private val people: PeopleRepository,
    private val projects: ProjectRepository
) {
    /** The organization's roles and what the user may do with them. */
    suspend fun directory(): ApiResult<RoleDirectory> = coroutineScope {
        val rolesCall = async { roles.getRoles() }
        when (val access = people.getAccess()) {
            is ApiResult.Success -> rolesCall.await().map { RoleDirectory(access.data, it) }
            is ApiResult.Failure -> {
                rolesCall.cancel()
                access
            }
        }
    }

    /** Every project by name; null when they couldn't all be read. */
    suspend fun projects(): List<ProjectName>? {
        val names = mutableListOf<ProjectName>()
        for (page in 0 until MAX_PAGES) {
            val result = projects.getProjects(page, PAGE_SIZE) as? ApiResult.Success ?: return null
            result.data.projects.mapTo(names) { ProjectName(it.id, it.name) }
            if (result.data.isLast) break
        }
        return names.distinctBy { it.id }.sortedBy { it.name.lowercase() }
    }

    private companion object {
        const val PAGE_SIZE = 100

        /** Stops a server that never says "last". */
        const val MAX_PAGES = 20
    }
}
