package org.echno.feature.home.domain

import java.util.Locale
import kotlin.math.roundToInt
import org.echno.feature.project.domain.ProjectStatus

/** A project as the dashboard counts it. Details the backend left out are null. */
data class PortfolioProject(
    val id: Long,
    val name: String,
    val status: ProjectStatus?,
    val city: String?,
    val state: String?,
    /** Where the work happens; null when the project has no street address recorded. */
    val site: SiteAddress?,
    /** Completion from 0 to 100. */
    val progress: Int?,
    /** How many employees are on the project's team. */
    val memberCount: Long?
) {
    /** Open or approved: work under way, as the project list's blue status tag says. */
    val isActive: Boolean get() = status == ProjectStatus.Open || status == ProjectStatus.Approved

    /** Dropped and cancelled projects stopped where they were; their progress says nothing about the rest. */
    val isAbandoned: Boolean get() = status == ProjectStatus.Dropped || status == ProjectStatus.Cancelled
}

/**
 * A project's street address. The backend has no worksite of its own: a project's address *is* its
 * site ("Street address of the site"). Projects at the same address (phases of one development) share
 * a site, so a site is identified by [key], the address, city and postal code with case and spacing
 * ironed out.
 */
data class SiteAddress(val line: String, val city: String?, val postalCode: String?) {
    val key: String
        get() = listOf(line, city.orEmpty(), postalCode.orEmpty()).joinToString("|") { it.normalized() }

    private fun String.normalized() = trim().replace(Whitespace, " ").lowercase(Locale.ROOT)

    private companion object {
        val Whitespace = Regex("\\s+")
    }
}

/** One worksite and the projects at it. */
data class Site(val key: String, val address: SiteAddress, val projects: List<PortfolioProject>)

/**
 * The organization's projects, newest first. [totalCount] is how many there are on the server; when it
 * is larger than [projects] (more than one request can carry), the figures cover the newest ones only.
 */
data class Portfolio(val projects: List<PortfolioProject>, val totalCount: Long) {
    val isPartial: Boolean get() = totalCount > projects.size

    /** The worksites, in the order their first project appears. */
    val sites: List<Site>
        get() = projects
            .filter { it.site != null }
            .groupBy { it.site!!.key }
            .map { (key, atSite) -> Site(key, atSite.first().site!!, atSite) }

    fun projectsIn(scope: PortfolioScope): List<PortfolioProject> = when (scope) {
        PortfolioScope.All -> projects
        is PortfolioScope.OneProject -> projects.filter { it.id == scope.projectId }
        is PortfolioScope.OneSite -> projects.filter { it.site?.key == scope.siteKey }
    }

    /** Whether [scope] still names something in this portfolio (a project can be deleted between loads). */
    fun contains(scope: PortfolioScope): Boolean = scope == PortfolioScope.All || projectsIn(scope).isNotEmpty()

    /** What the summary cards and the progress card show for [scope]. */
    fun summarize(scope: PortfolioScope): PortfolioSummary {
        val inScope = projectsIn(scope)
        val averaged = inScope.filter { !it.isAbandoned && it.progress != null }
        return PortfolioSummary(
            // All of them, even past the ones loaded; a project or a site is always loaded whole.
            projectCount = if (scope == PortfolioScope.All) totalCount else inScope.size.toLong(),
            activeCount = inScope.count { it.isActive },
            siteCount = inScope.mapNotNullTo(HashSet()) { it.site?.key }.size,
            cityCount = inScope.mapNotNullTo(HashSet()) { project -> project.city?.lowercase(Locale.ROOT) }.size,
            teamMemberCount = inScope.mapNotNull { it.memberCount }.takeIf { it.isNotEmpty() }?.sum(),
            averageProgress = averaged.takeIf { it.isNotEmpty() }?.map { it.progress!! }?.average()?.roundToInt(),
            averagedProjectCount = averaged.size,
            overview = inScope.sortedWith(OverviewOrder)
        )
    }

    private companion object {
        /** Work under way first, then the rest; newest first within each, as the server sent them. */
        val OverviewOrder = compareBy<PortfolioProject> { if (it.isActive) 0 else 1 }
    }
}

/**
 * What the dashboard shows for a scope. [teamMemberCount] adds up the team sizes, so someone on two
 * project teams counts twice; null when no project reported a team. [averageProgress] is the plain
 * mean over [averagedProjectCount] projects (those with progress, leaving out dropped and cancelled
 * ones); null when there are none. [overview] is every project in scope, in the order the Projects
 * Overview lists them.
 */
data class PortfolioSummary(
    val projectCount: Long,
    val activeCount: Int,
    val siteCount: Int,
    val cityCount: Int,
    val teamMemberCount: Long?,
    val averageProgress: Int?,
    val averagedProjectCount: Int,
    val overview: List<PortfolioProject>
)

/** Which part of the portfolio the dashboard's project figures cover. */
sealed interface PortfolioScope {
    data object All : PortfolioScope

    data class OneProject(val projectId: Long) : PortfolioScope

    data class OneSite(val siteKey: String) : PortfolioScope
}

/** Open issues and, among them, the blocked ones. "Open" is every status but resolved and closed. */
data class IssueCounts(val open: Long, val blocked: Long) {
    operator fun plus(other: IssueCounts) = IssueCounts(open + other.open, blocked + other.blocked)
}

/** A count over a period and over the same length of time just before it, for the trend; null when that failed. */
data class PeriodCount(val current: Long, val previous: Long?) {
    /** The change as a whole percentage, or null when there is nothing to compare with. */
    val changePercent: Int?
        get() = previous?.takeIf { it > 0 }?.let { (((current - it) * 100.0) / it).roundToInt() }
}
