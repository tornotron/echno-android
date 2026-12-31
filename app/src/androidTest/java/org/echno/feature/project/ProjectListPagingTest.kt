package org.echno.feature.project

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Clock
import kotlinx.coroutines.CompletableDeferred
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.ApiResult
import org.echno.core.ui.AccountActions
import org.echno.core.ui.LayoutWidth
import org.echno.feature.project.data.ProjectRepository
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectDetail
import org.echno.feature.project.domain.ProjectPage
import org.echno.feature.project.ui.ProjectListContent
import org.echno.feature.project.ui.ProjectListUiState
import org.echno.feature.project.ui.ProjectListViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The screen and its ViewModel together: which pages are asked for while the end of the list is in view. */
@RunWith(AndroidJUnit4::class)
class ProjectListPagingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val repository = PagedProjects()
    private lateinit var viewModel: ProjectListViewModel

    private fun showScrolledToTheEnd() {
        viewModel = ProjectListViewModel(repository, Clock.systemUTC())
        composeRule.setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            EchnoTheme {
                ProjectListContent(
                    uiState = state,
                    onRetry = viewModel::retry,
                    onLoadMore = viewModel::loadMore,
                    onRefresh = viewModel::refresh,
                    onOpenProject = {},
                    account = AccountActions.None,
                    layoutWidth = LayoutWidth.Compact
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(19)
        composeRule.waitForIdle()
    }

    private fun shownCount() = (viewModel.uiState.value as ProjectListUiState.Loaded).projects.size

    @Test
    fun aPageWithNothingNew_isFollowedByTheNextOne() {
        // Twenty projects were created meanwhile, so page 1 repeats what page 0 had.
        repository.pages += listOf(page(1L..20), page(1L..20), page(21L..40, isLast = true))

        showScrolledToTheEnd()

        composeRule.waitUntil(5_000) { shownCount() == 40 }
        assertEquals(listOf(0, 1, 2), repository.requests)
    }

    @Test
    fun aRefreshDuringTheNextPage_isFollowedByThatPage() {
        repository.pages += listOf(page(1L..20), page(21L..40, isLast = true))
        repository.neverAnsweredOnce = 1
        showScrolledToTheEnd()
        assertEquals(listOf(0, 1), repository.requests)

        composeRule.runOnUiThread { viewModel.refresh() }

        composeRule.waitUntil(5_000) { shownCount() == 40 }
    }

    private fun page(ids: LongRange, isLast: Boolean = false) = ProjectPage(ids.map(::project), isLast)

    private fun project(id: Long) =
        Project(id, "Project $id", status = null, type = null, city = null, state = null, progress = null, startDate = null, endDate = null)
}

private class PagedProjects : ProjectRepository {
    val pages = mutableListOf<ProjectPage>()
    val requests = mutableListOf<Int>()

    /** The first request for this page hangs until it is cancelled. */
    var neverAnsweredOnce: Int? = null

    override suspend fun getProjects(page: Int, pageSize: Int): ApiResult<ProjectPage> {
        requests += page
        if (page == neverAnsweredOnce) {
            neverAnsweredOnce = null
            CompletableDeferred<Unit>().await()
        }
        return ApiResult.Success(pages[page])
    }

    override suspend fun getProject(id: Long): ApiResult<ProjectDetail> = error("not used here")
}
