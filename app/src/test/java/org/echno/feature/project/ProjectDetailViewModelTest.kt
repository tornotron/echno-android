package org.echno.feature.project

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.testing.MainDispatcherRule
import org.echno.feature.project.domain.ProjectDetail
import org.echno.feature.project.ui.ProjectDetailUiState
import org.echno.feature.project.ui.ProjectDetailViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProjectDetailViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProjectRepository()

    private val detail =
        ProjectDetail(
            project = project(42),
            description = null,
            address = null,
            postalCode = null,
            completedManually = false,
            createdOn = null,
            updatedOn = null,
            team = emptyList(),
            tasks = emptyList(),
            attachments = emptyList()
        )

    @Test
    fun `loads the project it was opened for`() = runTest {
        repository.details[42] = ApiResult.Success(detail)

        val viewModel = ProjectDetailViewModel(42, repository)
        assertEquals(ProjectDetailUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()

        assertEquals(listOf(42L), repository.detailRequests)
        assertEquals(ProjectDetailUiState.Loaded(detail), viewModel.uiState.value)
    }

    @Test
    fun `a failure is shown, and retry loads again`() = runTest {
        repository.details[42] = ApiResult.Failure(AppError.Network)
        val viewModel = ProjectDetailViewModel(42, repository)
        advanceUntilIdle()
        assertEquals(ProjectDetailUiState.Error(AppError.Network), viewModel.uiState.value)

        repository.details[42] = ApiResult.Success(detail)
        viewModel.retry()
        assertEquals(ProjectDetailUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()

        assertEquals(ProjectDetailUiState.Loaded(detail), viewModel.uiState.value)
        assertEquals(listOf(42L, 42L), repository.detailRequests)
    }
}
