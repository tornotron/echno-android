package org.echno.feature.home

import org.echno.feature.home.domain.PeriodCount
import org.echno.feature.home.domain.Portfolio
import org.echno.feature.home.domain.PortfolioProject
import org.echno.feature.home.domain.PortfolioScope
import org.echno.feature.home.domain.SiteAddress
import org.echno.feature.project.domain.ProjectStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioTest {
    private val marina = SiteAddress("12 Marina Road", "Kochi", "682001")

    private val riverside = portfolioProject(1, ProjectStatus.Open, site = marina, progress = 70, members = 10)

    // The same site written differently: case and spacing don't make it another site.
    private val riversidePhase2 =
        portfolioProject(2, ProjectStatus.Approved, site = SiteAddress("12  MARINA road ", "kochi", "682001"), progress = 50, members = 4)
    private val mall =
        portfolioProject(3, ProjectStatus.OnHold, site = SiteAddress("MG Road", "Thrissur", null), progress = 20, members = null)
    private val dropped = portfolioProject(4, ProjectStatus.Dropped, site = null, progress = 5, members = 2)
    private val portfolio = Portfolio(listOf(riverside, riversidePhase2, mall, dropped), totalCount = 4)

    @Test
    fun `projects at one address share a site, and projects without one have none`() {
        val sites = portfolio.sites

        assertEquals(2, sites.size)
        assertEquals(listOf(riverside, riversidePhase2), sites[0].projects)
        assertEquals(marina, sites[0].address)
        assertEquals(listOf(mall), sites[1].projects)
    }

    @Test
    fun `the whole portfolio counts everything but averages only work still meaningful`() {
        val summary = portfolio.summarize(PortfolioScope.All)

        assertEquals(4L, summary.projectCount)
        assertEquals(2, summary.activeCount)
        assertEquals(2, summary.siteCount)
        assertEquals(2, summary.cityCount)
        assertEquals(16L, summary.teamMemberCount)
        // The dropped project's 5% is left out: (70 + 50 + 20) / 3.
        assertEquals(47, summary.averageProgress)
        assertEquals(3, summary.averagedProjectCount)
        // Work under way first, otherwise in the server's order.
        assertEquals(listOf(riverside, riversidePhase2, mall, dropped), summary.overview)
    }

    @Test
    fun `a site or a project narrows every figure`() {
        val site = portfolio.summarize(PortfolioScope.OneSite(portfolio.sites[0].key))
        assertEquals(2L, site.projectCount)
        assertEquals(1, site.siteCount)
        assertEquals(14L, site.teamMemberCount)
        assertEquals(60, site.averageProgress)

        val project = portfolio.summarize(PortfolioScope.OneProject(3))
        assertEquals(1L, project.projectCount)
        assertEquals(0, project.activeCount)
        assertNull(project.teamMemberCount)
        assertEquals(listOf(mall), project.overview)
    }

    @Test
    fun `the project count is the server's total when only the newest projects were loaded`() {
        val partial = Portfolio(listOf(riverside), totalCount = 640)

        assertTrue(partial.isPartial)
        assertEquals(640L, partial.summarize(PortfolioScope.All).projectCount)
        assertFalse(portfolio.isPartial)
    }

    @Test
    fun `a scope naming something gone is not in the portfolio`() {
        assertTrue(portfolio.contains(PortfolioScope.All))
        assertTrue(portfolio.contains(PortfolioScope.OneProject(2)))
        assertFalse(portfolio.contains(PortfolioScope.OneProject(99)))
        assertFalse(portfolio.contains(PortfolioScope.OneSite("nowhere")))
    }

    @Test
    fun `a change is a percentage of the period before, when it had any`() {
        assertEquals(9, PeriodCount(current = 186, previous = 171).changePercent)
        assertEquals(-50, PeriodCount(current = 5, previous = 10).changePercent)
        assertNull(PeriodCount(current = 4, previous = 0).changePercent)
        assertNull(PeriodCount(current = 4, previous = null).changePercent)
    }
}

fun portfolioProject(
    id: Long,
    status: ProjectStatus? = ProjectStatus.Open,
    site: SiteAddress? = null,
    progress: Int? = null,
    members: Long? = null
) = PortfolioProject(id, "Project $id", status, city = site?.city, state = null, site = site, progress = progress, memberCount = members)
