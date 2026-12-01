package org.echno.feature.project.data

import org.echno.core.network.dto.PageDto
import org.echno.feature.project.data.dto.ProjectDetailDto
import org.echno.feature.project.data.dto.ProjectDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** Runs after an organization is chosen: `OrganizationInterceptor` adds `X-Organization-Id`. */
interface ProjectApi {
    /** The organization's projects, oldest first. [pageNo] is zero-based. */
    @GET("api/v1/project")
    suspend fun getProjects(@Query("pageNo") pageNo: Int, @Query("pageSize") pageSize: Int): PageDto<ProjectDto>

    /** One project with its team, tasks and attachments. Open to any member of the organization. */
    @GET("api/v1/project/{id}")
    suspend fun getProject(@Path("id") id: Long): ProjectDetailDto
}
