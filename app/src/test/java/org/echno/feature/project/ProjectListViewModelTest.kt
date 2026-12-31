package org.echno.feature.project

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.testing.MainDispatcherRule
import org.echno.feature.project.data.ProjectRepository
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectDetail
import org.echno.feature.project.domain.ProjectPage
import org.echno.feature.project.ui.ProjectListUiState
import org.echno.feature.project.ui.ProjectListViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProjectListViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProjectRepository()
    private val clock = MutableClock()

    @Test
    fun `loads the first page`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1), project(2)), isLast = false))

        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        assertEquals(listOf(0), repository.requests)
        assertEquals(ProjectListUiState.Loaded(listOf(project(1), project(2)), canLoadMore = true), viewModel.uiState.value)
    }

    @Test
    fun `a failed first page is shown, and retry loads again`() = runTest {
        repository.pages[0] = ApiResult.Failure(AppError.Network)
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()
        assertEquals(ProjectListUiState.Error(AppError.Network), viewModel.uiState.value)

        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = true))
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(ProjectListUiState.Loaded(listOf(project(1)), canLoadMore = false), viewModel.uiState.value)
        assertEquals(listOf(0, 0), repository.requests)
    }

    @Test
    fun `loading more appends the next page, leaving out a project already shown`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1), project(2)), isLast = false))
        // Project 2 shifted onto page 1 because a project was created in between.
        repository.pages[1] = ApiResult.Success(ProjectPage(listOf(project(2), project(3)), isLast = true))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(0, 1), repository.requests)
        assertEquals(ProjectListUiState.Loaded(listOf(project(1), project(2), project(3)), canLoadMore = false), viewModel.uiState.value)
    }

    @Test
    fun `a page that brings nothing new is followed by the next one`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false))
        repository.pages[1] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false))
        repository.pages[2] = ApiResult.Success(ProjectPage(listOf(project(2)), isLast = true))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(0, 1, 2), repository.requests)
        assertEquals(ProjectListUiState.Loaded(listOf(project(1), project(2)), canLoadMore = false), viewModel.uiState.value)
    }

    @Test
    fun `a server that repeats itself for ever isn't asked for ever`() = runTest {
        repeat(50) { repository.pages[it] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false)) }
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(1 + ProjectListViewModel.MAX_PAGES_AT_ONCE, repository.requests.size)
        assertFalse((viewModel.uiState.value as ProjectListUiState.Loaded).loadingMore)
    }

    @Test
    fun `asks for a page only once while it loads, and not after the last`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        val page1 = CompletableDeferred<ApiResult<ProjectPage>>()
        repository.pending[1] = page1
        viewModel.loadMore()
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(ProjectListUiState.Loaded(listOf(project(1)), canLoadMore = true, loadingMore = true), viewModel.uiState.value)

        page1.complete(ApiResult.Success(ProjectPage(listOf(project(2)), isLast = true)))
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(0, 1), repository.requests)
    }

    @Test
    fun `a failed page keeps the list, and loading more again retries it`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false))
        repository.pages[1] = ApiResult.Failure(AppError.Timeout)
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(
            ProjectListUiState.Loaded(listOf(project(1)), canLoadMore = true, loadMoreError = AppError.Timeout),
            viewModel.uiState.value
        )

        repository.pages[1] = ApiResult.Success(ProjectPage(listOf(project(2)), isLast = true))
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(ProjectListUiState.Loaded(listOf(project(1), project(2)), canLoadMore = false), viewModel.uiState.value)
        assertEquals(listOf(0, 1, 1), repository.requests)
    }

    @Test
    fun `coming back moments after loading doesn't check again`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = true))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        viewModel.checkForUpdates()
        advanceUntilIdle()

        assertEquals(listOf(0), repository.requests)
    }

    @Test
    fun `coming back later checks, and says nothing when the projects are the same`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = true))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        clock.advanceBy(ProjectListViewModel.MIN_CHECK_INTERVAL_MS)
        viewModel.checkForUpdates()
        advanceUntilIdle()

        assertEquals(listOf(0, 0), repository.requests)
        assertEquals(ProjectListUiState.Loaded(listOf(project(1)), canLoadMore = false), viewModel.uiState.value)
    }

    @Test
    fun `an edited project asks for a refresh, which shows it`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1), project(2)), isLast = true))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        val renamed = project(2).copy(name = "Renamed")
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1), renamed), isLast = true))
        clock.advanceBy(ProjectListViewModel.MIN_CHECK_INTERVAL_MS)
        viewModel.checkForUpdates()
        advanceUntilIdle()

        // The list stays as it was until the user refreshes.
        assertEquals(
            ProjectListUiState.Loaded(listOf(project(1), project(2)), canLoadMore = false, updatesAvailable = true),
            viewModel.uiState.value
        )

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(ProjectListUiState.Loaded(listOf(project(1), renamed), canLoadMore = false), viewModel.uiState.value)
    }

    @Test
    fun `a project deleted from a later page is noticed, and refresh reloads every page shown`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false, totalCount = 3))
        repository.pages[1] = ApiResult.Success(ProjectPage(listOf(project(2)), isLast = false, totalCount = 3))
        repository.pages[2] = ApiResult.Success(ProjectPage(listOf(project(3)), isLast = true, totalCount = 3))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        // Project 2 is deleted, so project 3 moves up onto page 1.
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false, totalCount = 2))
        repository.pages[1] = ApiResult.Success(ProjectPage(listOf(project(3)), isLast = true, totalCount = 2))
        clock.advanceBy(ProjectListViewModel.MIN_CHECK_INTERVAL_MS)
        viewModel.checkForUpdates()
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value as ProjectListUiState.Loaded).updatesAvailable)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(ProjectListUiState.Loaded(listOf(project(1), project(3)), canLoadMore = false), viewModel.uiState.value)
        assertEquals(listOf(0, 1, 0, 0, 1), repository.requests)
    }

    @Test
    fun `each check asks for one page, the next one each time`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false, totalCount = 3))
        repository.pages[1] = ApiResult.Success(ProjectPage(listOf(project(2)), isLast = false, totalCount = 3))
        repository.pages[2] = ApiResult.Success(ProjectPage(listOf(project(3)), isLast = true, totalCount = 3))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()
        repeat(2) {
            viewModel.loadMore()
            advanceUntilIdle()
        }
        repository.requests.clear()

        repeat(4) {
            clock.advanceBy(ProjectListViewModel.MIN_CHECK_INTERVAL_MS)
            viewModel.checkForUpdates()
            advanceUntilIdle()
        }

        assertEquals(listOf(0, 1, 2, 0), repository.requests)
        assertFalse((viewModel.uiState.value as ProjectListUiState.Loaded).updatesAvailable)
    }

    @Test
    fun `an edit on a later page is noticed when that page is checked`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false, totalCount = 2))
        repository.pages[1] = ApiResult.Success(ProjectPage(listOf(project(2)), isLast = true, totalCount = 2))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()
        repository.pages[1] = ApiResult.Success(ProjectPage(listOf(project(2).copy(name = "Renamed")), isLast = true, totalCount = 2))

        val found =
            List(2) {
                clock.advanceBy(ProjectListViewModel.MIN_CHECK_INTERVAL_MS)
                viewModel.checkForUpdates()
                advanceUntilIdle()
                (viewModel.uiState.value as ProjectListUiState.Loaded).updatesAvailable
            }

        assertEquals(listOf(false, true), found)
    }

    @Test
    fun `a project added beyond the pages shown is noticed by the total`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false, totalCount = 30))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false, totalCount = 31))
        clock.advanceBy(ProjectListViewModel.MIN_CHECK_INTERVAL_MS)
        viewModel.checkForUpdates()
        advanceUntilIdle()

        assertTrue((viewModel.uiState.value as ProjectListUiState.Loaded).updatesAvailable)
    }

    @Test
    fun `a project added after the last one shown is noticed`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = true))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        // A full page now, with the new project on the next one.
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = false))
        clock.advanceBy(ProjectListViewModel.MIN_CHECK_INTERVAL_MS)
        viewModel.checkForUpdates()
        advanceUntilIdle()

        assertTrue((viewModel.uiState.value as ProjectListUiState.Loaded).updatesAvailable)
    }

    @Test
    fun `a failed check says nothing`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = true))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        repository.pages[0] = ApiResult.Failure(AppError.Network)
        clock.advanceBy(ProjectListViewModel.MIN_CHECK_INTERVAL_MS)
        viewModel.checkForUpdates()
        advanceUntilIdle()

        assertEquals(ProjectListUiState.Loaded(listOf(project(1)), canLoadMore = false), viewModel.uiState.value)
    }

    @Test
    fun `a failed refresh keeps the list and says why`() = runTest {
        repository.pages[0] = ApiResult.Success(ProjectPage(listOf(project(1)), isLast = true))
        val viewModel = ProjectListViewModel(repository, clock)
        advanceUntilIdle()

        val answer = CompletableDeferred<ApiResult<ProjectPage>>()
        repository.pending[0] = answer
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value as ProjectListUiState.Loaded).refreshing)

        answer.complete(ApiResult.Failure(AppError.Timeout))
        advanceUntilIdle()

        val state = viewModel.uiState.value as ProjectListUiState.Loaded
        assertEquals(listOf(project(1)), state.projects)
        assertFalse(state.refreshing)
        assertEquals(AppError.Timeout, state.refreshError)
    }
}

/** A clock the test moves forward by hand. */
class MutableClock(private var now: Instant = Instant.parse("2026-12-01T10:00:00Z")) : Clock() {
    fun advanceBy(millis: Long) {
        now = now.plusMillis(millis)
    }

    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this
}

fun project(id: Long) =
    Project(id, "Project $id", status = null, type = null, city = null, state = null, progress = null, startDate = null, endDate = null)

class FakeProjectRepository : ProjectRepository {
    val pages = mutableMapOf<Int, ApiResult<ProjectPage>>()

    /** A page that answers only once completed, to hold a request in flight. */
    val pending = mutableMapOf<Int, CompletableDeferred<ApiResult<ProjectPage>>>()
    val requests = mutableListOf<Int>()

    override suspend fun getProjects(page: Int, pageSize: Int): ApiResult<ProjectPage> {
        requests += page
        pending.remove(page)?.let { return it.await() }
        return pages[page] ?: ApiResult.Success(ProjectPage(emptyList(), isLast = true))
    }

    val details = mutableMapOf<Long, ApiResult<ProjectDetail>>()
    val detailRequests = mutableListOf<Long>()

    override suspend fun getProject(id: Long): ApiResult<ProjectDetail> {
        detailRequests += id
        return details[id] ?: ApiResult.Failure(AppError.NotFound(null))
    }
}
