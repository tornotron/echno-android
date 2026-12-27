package org.echno.feature.people.ui.employees

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.people.data.PeopleRepository
import org.echno.feature.people.domain.EmployeeDetail

sealed interface EmployeeDetailUiState {
    data object Loading : EmployeeDetailUiState

    data class Error(val error: AppError) : EmployeeDetailUiState

    /** [canSeeRoles] when the user may open the employee's roles. */
    data class Loaded(val detail: EmployeeDetail, val canSeeRoles: Boolean = false) : EmployeeDetailUiState
}

/**
 * Loads one employee when their page opens. The page is popped when the user goes back, which clears this
 * ViewModel, so opening the employee again loads them afresh.
 */
@HiltViewModel(assistedFactory = EmployeeDetailViewModel.Factory::class)
class EmployeeDetailViewModel @AssistedInject constructor(
    @Assisted private val employeeId: Long,
    private val repository: PeopleRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow<EmployeeDetailUiState>(EmployeeDetailUiState.Loading)
    val uiState: StateFlow<EmployeeDetailUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun retry() {
        _uiState.value = EmployeeDetailUiState.Loading
        load()
    }

    private fun load() {
        job?.cancel()
        job =
            viewModelScope.launch {
                val access = async { repository.getAccess() }
                _uiState.value =
                    when (val result = repository.getEmployee(employeeId)) {
                        // Not knowing the user's access only leaves out the way to the roles.
                        is ApiResult.Success ->
                            EmployeeDetailUiState.Loaded(
                                result.data,
                                canSeeRoles = (access.await() as? ApiResult.Success)?.data?.canSeeRoles == true
                            )
                        is ApiResult.Failure -> EmployeeDetailUiState.Error(result.error)
                    }
            }
    }

    @AssistedFactory
    interface Factory {
        fun create(employeeId: Long): EmployeeDetailViewModel
    }
}
