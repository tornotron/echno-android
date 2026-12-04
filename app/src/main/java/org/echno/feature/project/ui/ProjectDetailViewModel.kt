package org.echno.feature.project.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.project.data.ProjectRepository
import org.echno.feature.project.domain.ProjectDetail

sealed interface ProjectDetailUiState {
    data object Loading : ProjectDetailUiState

    data class Error(val error: AppError) : ProjectDetailUiState

    data class Loaded(val detail: ProjectDetail) : ProjectDetailUiState
}

/**
 * Loads one project when its page opens. The page is popped when the user goes back, which clears
 * this ViewModel, so opening the project again loads it afresh (and its attachment links with it).
 */
@HiltViewModel(assistedFactory = ProjectDetailViewModel.Factory::class)
class ProjectDetailViewModel @AssistedInject constructor(
    @Assisted private val projectId: Long,
    private val repository: ProjectRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow<ProjectDetailUiState>(ProjectDetailUiState.Loading)
    val uiState: StateFlow<ProjectDetailUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun retry() {
        _uiState.value = ProjectDetailUiState.Loading
        load()
    }

    private fun load() {
        job?.cancel()
        job =
            viewModelScope.launch {
                _uiState.value =
                    when (val result = repository.getProject(projectId)) {
                        is ApiResult.Success -> ProjectDetailUiState.Loaded(result.data)
                        is ApiResult.Failure -> ProjectDetailUiState.Error(result.error)
                    }
            }
    }

    @AssistedFactory
    interface Factory {
        fun create(projectId: Long): ProjectDetailViewModel
    }
}
