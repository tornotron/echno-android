package org.echno.feature.home.data

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.roundToInt
import org.echno.core.network.ApiResult
import org.echno.core.network.safeApiCall
import org.echno.feature.home.data.dto.ProjectSummaryDto
import org.echno.feature.home.domain.IssueCounts
import org.echno.feature.home.domain.Portfolio
import org.echno.feature.home.domain.PortfolioProject
import org.echno.feature.home.domain.SiteAddress
import org.echno.feature.project.domain.ProjectStatus

interface HomeRepository {
    /** The selected organization's projects, newest first, as many as one request can carry. */
    suspend fun getPortfolio(): ApiResult<Portfolio>

    /** Open and blocked issues, in the whole organization ([projectId] null) or one project. */
    suspend fun getIssueCounts(projectId: Long?): ApiResult<IssueCounts>

    suspend fun getUnreadNotificationCount(): ApiResult<Long>

    suspend fun getPendingLeaveApprovalCount(): ApiResult<Long>

    suspend fun getPendingAttendanceApprovalCount(): ApiResult<Long>

    /** Asset documents that have lapsed or lapse within [withinDays] days. */
    suspend fun getExpiringAssetDocumentCount(withinDays: Int): ApiResult<Long>

    /** Goods received notes received from [from] up to [until]. */
    suspend fun getGrnCount(from: LocalDateTime, until: LocalDateTime): ApiResult<Long>
}

class DefaultHomeRepository @Inject constructor(private val api: HomeApi) : HomeRepository {
    override suspend fun getPortfolio(): ApiResult<Portfolio> = safeApiCall {
        val page = api.getProjectSummaries(pageNo = 0, pageSize = PORTFOLIO_PAGE_SIZE)
        Portfolio(page.content.map { it.toDomain() }, totalCount = maxOf(page.totalElements, page.content.size.toLong()))
    }

    override suspend fun getIssueCounts(projectId: Long?): ApiResult<IssueCounts> = safeApiCall {
        val stats = api.getIssueStats(projectId)
        val closed = ClosedIssueStatuses.sumOf { stats.byStatus[it] ?: 0L }
        IssueCounts(open = (stats.total - closed).coerceAtLeast(0), blocked = stats.byStatus[BLOCKED] ?: 0L)
    }

    override suspend fun getUnreadNotificationCount(): ApiResult<Long> = safeApiCall { api.getUnreadNotificationCount().count }

    override suspend fun getPendingLeaveApprovalCount(): ApiResult<Long> = safeApiCall { api.getPendingLeaveApprovalCount().count }

    override suspend fun getPendingAttendanceApprovalCount(): ApiResult<Long> =
        safeApiCall { api.getPendingAttendanceApprovalCount().count }

    override suspend fun getExpiringAssetDocumentCount(withinDays: Int): ApiResult<Long> =
        safeApiCall { api.getExpiringAssetDocuments(withinDays).size.toLong() }

    override suspend fun getGrnCount(from: LocalDateTime, until: LocalDateTime): ApiResult<Long> = safeApiCall {
        api.getGrnsInRange(startDate = from.toIso(), endDate = until.toIso()).totalElements
    }

    private fun LocalDateTime.toIso(): String = truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    companion object {
        /** The most the backend returns in one page. An organization with more is summarized from its newest. */
        const val PORTFOLIO_PAGE_SIZE = 500

        /** The backend's `IssueStatus` names for issues that need nothing more. */
        private val ClosedIssueStatuses = listOf("resolved", "closed")
        private const val BLOCKED = "blocked"
    }
}

/** Lenient like the project mapper: a value the app doesn't recognise is left out rather than failing the dashboard. */
internal fun ProjectSummaryDto.toDomain(): PortfolioProject {
    val city = projectCity.orBlankNull()
    return PortfolioProject(
        id = id,
        name = projectName.orBlankNull() ?: "#$id",
        status = ProjectStatus.entries.firstOrNull { it.apiValue.equals(status, ignoreCase = true) },
        city = city,
        state = projectState.orBlankNull(),
        site = projectAddress.orBlankNull()?.let { SiteAddress(it, city, projectPostalCode.orBlankNull()) },
        progress = progress?.takeIf { it.isFinite() }?.roundToInt()?.coerceIn(0, 100),
        memberCount = memberCount?.takeIf { it >= 0 }
    )
}

private fun String?.orBlankNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
