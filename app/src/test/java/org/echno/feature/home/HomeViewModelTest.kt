package org.echno.feature.home

import java.time.LocalDateTime
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.session.SelectedOrganization
import org.echno.core.testing.MainDispatcherRule
import org.echno.core.ui.Stat
import org.echno.feature.home.data.HomeRepository
import org.echno.feature.home.domain.IssueCounts
import org.echno.feature.home.domain.PeriodCount
import org.echno.feature.home.domain.Portfolio
import org.echno.feature.home.domain.PortfolioScope
import org.echno.feature.home.domain.SiteAddress
import org.echno.feature.home.ui.DayPart
import org.echno.feature.home.ui.HomeViewModel
import org.echno.feature.home.ui.TimeRange
import org.echno.feature.notification.data.UnreadNotifications
import org.echno.feature.profile.FakeProfileRepository
import org.echno.feature.profile.asha
import org.echno.feature.project.MutableClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeHomeRepository()
    private val profiles = FakeProfileRepository()
    private val selectedOrganization = SelectedOrganization().apply { select(5) }

    // 10:00 UTC; the fake clock keeps UTC as the device's zone.
    private val clock = MutableClock()
    private val now = LocalDateTime.of(2026, 12, 1, 10, 0)

    private val site = SiteAddress("12 Marina Road", "Kochi", null)
    private val portfolio =
        Portfolio(
            listOf(
                portfolioProject(1, site = site, progress = 70, members = 10),
                portfolioProject(2, site = site, progress = 50, members = 4),
                portfolioProject(3, progress = 20)
            ),
            totalCount = 3
        )

    private val unreadNotifications = UnreadNotifications(selectedOrganization)

    private fun viewModel() = HomeViewModel(repository, profiles, selectedOrganization, unreadNotifications, clock)

    @Test
    fun `loads every figure at once`() = runTest {
        repository.portfolio = ApiResult.Success(portfolio)
        repository.issues[null] = ApiResult.Success(IssueCounts(open = 36, blocked = 4))
        repository.unread = ApiResult.Success(3)
        repository.leave = ApiResult.Success(14)
        repository.documents = ApiResult.Success(8)
        repository.grnCounts[now.minusDays(7)] = ApiResult.Success(186)
        repository.grnCounts[now.minusDays(14)] = ApiResult.Success(171)

        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(DayPart.Morning, state.dayPart)
        assertEquals(asha, state.profile)
        assertEquals(listOf<Long?>(5), profiles.requests)
        assertEquals(3L, state.unreadNotifications)
        assertEquals(Stat.Ready(portfolio), state.portfolio)
        assertEquals(Stat.Ready(IssueCounts(36, 4)), state.issues)
        assertEquals(listOf<Long?>(null), repository.issueRequests)
        assertEquals(Stat.Ready(14L), state.leaveApprovals)
        assertEquals(Stat.Ready(0L), state.attendanceApprovals)
        assertEquals(Stat.Ready(8L), state.expiringDocuments)
        assertEquals(listOf(7), repository.documentRequests)
        assertEquals(Stat.Ready(PeriodCount(186, 171)), state.grns)
        // This week, and the week before for the trend.
        assertEquals(setOf(now.minusDays(7) to now, now.minusDays(14) to now.minusDays(7)), repository.grnRequests.toSet())
        assertFalse(state.refreshing)
        assertFalse(state.refreshFailed)
    }

    @Test
    fun `what isn't for the user's role is told apart from what failed`() = runTest {
        repository.leave = ApiResult.Failure(AppError.Forbidden(null))
        repository.grnCounts[now.minusDays(7)] = ApiResult.Failure(AppError.Forbidden(null))
        repository.attendance = ApiResult.Failure(AppError.Network)
        repository.portfolio = ApiResult.Failure(AppError.Timeout)

        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(Stat.NoAccess, state.leaveApprovals)
        assertEquals(Stat.NoAccess, state.grns)
        assertEquals(Stat.Failed(AppError.Network), state.attendanceApprovals)
        assertEquals(Stat.Failed(AppError.Timeout), state.portfolio)
        // Without the projects there is nothing to count issues for.
        assertTrue(repository.issueRequests.isEmpty())
    }

    @Test
    fun `a refresh that can't reload the projects still finishes a count it interrupted`() = runTest {
        repository.portfolio = ApiResult.Success(portfolio)
        repository.issues[1] = ApiResult.Success(IssueCounts(open = 5, blocked = 1))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.selectScope(PortfolioScope.OneProject(1))
        assertEquals(Stat.Loading, viewModel.uiState.value.issues)
        repository.portfolio = ApiResult.Failure(AppError.Network)
        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(Stat.Ready(IssueCounts(open = 5, blocked = 1)), state.issues)
        assertEquals(Stat.Ready(portfolio), state.portfolio)
        assertTrue(state.refreshFailed)
    }

    @Test
    fun `a site's open issues add up its projects', and a scope seen before costs nothing`() = runTest {
        repository.portfolio = ApiResult.Success(portfolio)
        repository.issues[1] = ApiResult.Success(IssueCounts(open = 5, blocked = 1))
        repository.issues[2] = ApiResult.Success(IssueCounts(open = 2, blocked = 0))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.selectScope(PortfolioScope.OneSite(portfolio.sites.single().key))
        assertEquals(Stat.Loading, viewModel.uiState.value.issues)
        advanceUntilIdle()

        assertEquals(Stat.Ready(IssueCounts(open = 7, blocked = 1)), viewModel.uiState.value.issues)
        assertEquals(listOf(null, 1L, 2L), repository.issueRequests.sortedBy { it ?: 0 })

        viewModel.selectScope(PortfolioScope.All)
        advanceUntilIdle()

        assertEquals(PortfolioScope.All, viewModel.uiState.value.scope)
        assertEquals(Stat.Ready(IssueCounts(0, 0)), viewModel.uiState.value.issues)
        assertEquals(3, repository.issueRequests.size)
    }

    @Test
    fun `a project not in the portfolio can't be chosen`() = runTest {
        repository.portfolio = ApiResult.Success(portfolio)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.selectScope(PortfolioScope.OneProject(99))

        assertEquals(PortfolioScope.All, viewModel.uiState.value.scope)
    }

    @Test
    fun `another period loads its own counts, once`() = runTest {
        repository.grnCounts[now.minusDays(30)] = ApiResult.Success(640)
        val viewModel = viewModel()
        advanceUntilIdle()
        val before = repository.grnRequests.size

        viewModel.selectRange(TimeRange.Month)
        advanceUntilIdle()

        assertEquals(TimeRange.Month, viewModel.uiState.value.range)
        assertEquals(640L, (viewModel.uiState.value.grns as Stat.Ready).value.current)
        assertTrue((now.minusDays(30) to now) in repository.grnRequests)

        viewModel.selectRange(TimeRange.Week)
        viewModel.selectRange(TimeRange.Month)
        advanceUntilIdle()

        assertEquals(before + 2, repository.grnRequests.size)
    }

    @Test
    fun `a refresh that fails keeps the earlier figures and says so`() = runTest {
        repository.portfolio = ApiResult.Success(portfolio)
        repository.leave = ApiResult.Success(14)
        val viewModel = viewModel()
        advanceUntilIdle()

        repository.portfolio = ApiResult.Failure(AppError.Network)
        repository.leave = ApiResult.Failure(AppError.Network)
        repository.unread = ApiResult.Failure(AppError.Network)
        viewModel.refresh()
        assertTrue(viewModel.uiState.value.refreshing)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(Stat.Ready(portfolio), state.portfolio)
        assertEquals(Stat.Ready(14L), state.leaveApprovals)
        assertEquals(0L, state.unreadNotifications)
        assertFalse(state.refreshing)
        assertTrue(state.refreshFailed)
    }

    @Test
    fun `a refresh drops a scope whose project is gone`() = runTest {
        repository.portfolio = ApiResult.Success(portfolio)
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.selectScope(PortfolioScope.OneProject(3))
        advanceUntilIdle()

        repository.portfolio = ApiResult.Success(Portfolio(portfolio.projects.take(2), totalCount = 2))
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(PortfolioScope.All, viewModel.uiState.value.scope)
    }

    @Test
    fun `coming back reloads only figures older than a minute`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(1, repository.portfolioRequests)

        clock.advanceBy(HomeViewModel.STALE_AFTER_MS - 1)
        viewModel.refreshIfStale()
        advanceUntilIdle()
        assertEquals(1, repository.portfolioRequests)

        clock.advanceBy(1)
        viewModel.refreshIfStale()
        // Quietly: no spinner.
        assertFalse(viewModel.uiState.value.refreshing)
        advanceUntilIdle()
        assertEquals(2, repository.portfolioRequests)
    }

    @Test
    fun `the bell follows notifications read elsewhere`() = runTest {
        repository.unread = ApiResult.Success(3)
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(3L, viewModel.uiState.value.unreadNotifications)

        unreadNotifications.markedRead(1)
        advanceUntilIdle()
        assertEquals(2L, viewModel.uiState.value.unreadNotifications)

        unreadNotifications.set(0)
        advanceUntilIdle()
        assertEquals(0L, viewModel.uiState.value.unreadNotifications)
    }

    @Test
    fun `retry starts over`() = runTest {
        repository.portfolio = ApiResult.Failure(AppError.Network)
        val viewModel = viewModel()
        advanceUntilIdle()

        repository.portfolio = ApiResult.Success(portfolio)
        viewModel.retry()
        assertEquals(Stat.Loading, viewModel.uiState.value.portfolio)
        assertNull(viewModel.uiState.value.unreadNotifications)
        advanceUntilIdle()

        assertEquals(Stat.Ready(portfolio), viewModel.uiState.value.portfolio)
    }
}

/** Answers each figure with what the test set, zero by default, and records what was asked. */
class FakeHomeRepository : HomeRepository {
    var portfolio: ApiResult<Portfolio> = ApiResult.Success(Portfolio(emptyList(), totalCount = 0))
    var portfolioRequests = 0

    /** By project id; null is the whole organization. */
    val issues = mutableMapOf<Long?, ApiResult<IssueCounts>>()
    val issueRequests = mutableListOf<Long?>()

    var unread: ApiResult<Long> = ApiResult.Success(0)
    var leave: ApiResult<Long> = ApiResult.Success(0)
    var attendance: ApiResult<Long> = ApiResult.Success(0)
    var documents: ApiResult<Long> = ApiResult.Success(0)
    val documentRequests = mutableListOf<Int>()

    /** By the start of the period. */
    val grnCounts = mutableMapOf<LocalDateTime, ApiResult<Long>>()
    val grnRequests = mutableListOf<Pair<LocalDateTime, LocalDateTime>>()

    override suspend fun getPortfolio(): ApiResult<Portfolio> {
        portfolioRequests++
        return portfolio
    }

    override suspend fun getIssueCounts(projectId: Long?): ApiResult<IssueCounts> {
        issueRequests += projectId
        return issues[projectId] ?: ApiResult.Success(IssueCounts(0, 0))
    }

    override suspend fun getUnreadNotificationCount(): ApiResult<Long> = unread

    override suspend fun getPendingLeaveApprovalCount(): ApiResult<Long> = leave

    override suspend fun getPendingAttendanceApprovalCount(): ApiResult<Long> = attendance

    override suspend fun getExpiringAssetDocumentCount(withinDays: Int): ApiResult<Long> {
        documentRequests += withinDays
        return documents
    }

    override suspend fun getGrnCount(from: LocalDateTime, until: LocalDateTime): ApiResult<Long> {
        grnRequests += from to until
        return grnCounts[from] ?: ApiResult.Success(0)
    }
}
