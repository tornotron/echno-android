package org.echno.feature.attendance.ui.approvals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.map
import org.echno.core.ui.Stat
import org.echno.core.ui.after
import org.echno.feature.attendance.data.AttendanceRepository
import org.echno.feature.attendance.domain.AttendanceDay
import org.echno.feature.attendance.domain.Correction
import org.echno.feature.people.data.PeopleRepository

/** The two queues. */
enum class ApprovalTab { OffSite, Corrections }

/** A queue as loaded so far; [canLoadMore] while the server has more. */
data class Queue<T>(val items: List<T>, val canLoadMore: Boolean, val loadingMore: Boolean = false)

/**
 * What waits on the user: days held for a punch away from the site, and, for a role that may decide them,
 * requests to correct a day. [deciding] is the item a decision is being sent for; [problem] when one failed.
 */
data class AttendanceApprovalsUiState(
    val tab: ApprovalTab = ApprovalTab.OffSite,
    val canReviewCorrections: Boolean = false,
    val offSite: Stat<Queue<AttendanceDay>> = Stat.Loading,
    val corrections: Stat<Queue<Correction>> = Stat.Loading,
    val deciding: Long? = null,
    val problem: AppError? = null
)

/**
 * The approval queues. Deciding an item removes it from its queue once the backend has recorded the
 * decision. Nobody's own days or requests are in their queue: the backend leaves them out.
 */
@HiltViewModel
class AttendanceApprovalsViewModel @Inject constructor(private val repository: AttendanceRepository, private val people: PeopleRepository) :
    ViewModel() {
    private val _uiState = MutableStateFlow(AttendanceApprovalsUiState())
    val uiState: StateFlow<AttendanceApprovalsUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun retry() = load()

    fun selectTab(tab: ApprovalTab) {
        if (tab == ApprovalTab.Corrections && !_uiState.value.canReviewCorrections) return
        _uiState.update { it.copy(tab = tab) }
    }

    fun loadMoreOffSite() {
        val queue = (_uiState.value.offSite as? Stat.Ready)?.value ?: return
        if (!queue.canLoadMore || queue.loadingMore) return
        _uiState.update { it.copy(offSite = Stat.Ready(queue.copy(loadingMore = true))) }
        viewModelScope.launch {
            val result =
                queue.next(deciding = _uiState.value.deciding != null, id = { it.id }) { page ->
                    repository.getOffSiteDays(page, PAGE_SIZE).map { Queue(it.days, canLoadMore = !it.isLast) }
                }
            _uiState.update { state ->
                val shown = (state.offSite as? Stat.Ready)?.value ?: return@update state
                when (result) {
                    is ApiResult.Success -> state.copy(offSite = Stat.Ready(shown.followedBy(result.data) { it.id }))
                    is ApiResult.Failure -> state.copy(offSite = Stat.Ready(shown.copy(loadingMore = false)), problem = result.error)
                }
            }
        }
    }

    fun loadMoreCorrections() {
        val queue = (_uiState.value.corrections as? Stat.Ready)?.value ?: return
        if (!queue.canLoadMore || queue.loadingMore) return
        _uiState.update { it.copy(corrections = Stat.Ready(queue.copy(loadingMore = true))) }
        viewModelScope.launch {
            val result =
                queue.next(deciding = _uiState.value.deciding != null, id = { it.id }) { page ->
                    repository.getCorrections(page, PAGE_SIZE).map { Queue(it.corrections, canLoadMore = !it.isLast) }
                }
            _uiState.update { state ->
                val shown = (state.corrections as? Stat.Ready)?.value ?: return@update state
                when (result) {
                    is ApiResult.Success -> state.copy(corrections = Stat.Ready(shown.followedBy(result.data) { it.id }))
                    is ApiResult.Failure ->
                        state.copy(corrections = Stat.Ready(shown.copy(loadingMore = false)), problem = result.error)
                }
            }
        }
    }

    /** Accepts or refuses a day held for being off site, with optional [remarks]. */
    fun decideOffSite(attendanceId: Long, approve: Boolean, remarks: String?) {
        if (_uiState.value.deciding != null) return
        _uiState.update { it.copy(deciding = attendanceId, problem = null) }
        viewModelScope.launch {
            val result = repository.decideOffSite(attendanceId, approve, remarks)
            _uiState.update { state ->
                when (result) {
                    is ApiResult.Failure -> state.copy(deciding = null, problem = result.error)
                    is ApiResult.Success -> {
                        val queue = (state.offSite as? Stat.Ready)?.value
                        state.copy(
                            deciding = null,
                            offSite = queue?.let { Stat.Ready(it.without { day -> day.id == attendanceId }) } ?: state.offSite
                        )
                    }
                }
            }
            if (_uiState.value.offSite.isCleared()) loadMoreOffSite()
        }
    }

    /** Approves a correction, or rejects it with [reason]. */
    fun decideCorrection(id: Long, approve: Boolean, reason: String?) {
        if (_uiState.value.deciding != null) return
        _uiState.update { it.copy(deciding = id, problem = null) }
        viewModelScope.launch {
            val result = repository.decideCorrection(id, approve, reason)
            _uiState.update { state ->
                when (result) {
                    is ApiResult.Failure -> state.copy(deciding = null, problem = result.error)
                    is ApiResult.Success -> {
                        val queue = (state.corrections as? Stat.Ready)?.value
                        state.copy(
                            deciding = null,
                            corrections = queue?.let { Stat.Ready(it.without { correction -> correction.id == id }) } ?: state.corrections
                        )
                    }
                }
            }
            if (_uiState.value.corrections.isCleared()) loadMoreCorrections()
        }
    }

    fun dismissProblem() = _uiState.update { it.copy(problem = null) }

    private fun load() {
        job?.cancel()
        _uiState.update { it.copy(offSite = Stat.Loading, corrections = Stat.Loading, problem = null, deciding = null) }
        job =
            viewModelScope.launch {
                launch {
                    val result = repository.getOffSiteDays(page = 0, pageSize = PAGE_SIZE)
                    _uiState.update {
                        val first =
                            Stat.Loading.after(result, keep = false).toQueue { page -> Queue(page.days, canLoadMore = !page.isLast) }
                        it.copy(offSite = first)
                    }
                }
                val canReview = (people.getAccess() as? ApiResult.Success)?.data?.canReviewCorrections == true
                _uiState.update { it.copy(canReviewCorrections = canReview, tab = if (canReview) it.tab else ApprovalTab.OffSite) }
                if (!canReview) {
                    _uiState.update { it.copy(corrections = Stat.NoAccess) }
                    return@launch
                }
                val result = repository.getCorrections(page = 0, pageSize = PAGE_SIZE)
                _uiState.update {
                    val first =
                        Stat.Loading.after(result, keep = false).toQueue { page -> Queue(page.corrections, canLoadMore = !page.isLast) }
                    it.copy(corrections = first)
                }
            }
    }

    companion object {
        const val PAGE_SIZE = 20
    }
}

/**
 * The items after the ones shown. An item leaves the server's queue once it is decided and the rest move up, so
 * the page to ask for follows from how many are shown, not from how many pages were read. While a decision is
 * being sent ([deciding]), the server may have moved up already. What is shown is left out of the answer, and a
 * page with nothing else in it (new items pushed the rest down) is followed by the next.
 */
private suspend fun <T> Queue<T>.next(
    deciding: Boolean,
    id: (T) -> Long,
    load: suspend (page: Int) -> ApiResult<Queue<T>>
): ApiResult<Queue<T>> {
    val known = items.mapTo(HashSet(), id)
    val settled = if (deciding) (items.size - 1).coerceAtLeast(0) else items.size
    var page = settled / AttendanceApprovalsViewModel.PAGE_SIZE
    while (true) {
        when (val result = load(page)) {
            is ApiResult.Failure -> return result
            is ApiResult.Success -> {
                val fresh = result.data.items.filterNot { id(it) in known }
                if (fresh.isNotEmpty() || !result.data.canLoadMore) return ApiResult.Success(result.data.copy(items = fresh))
                page++
            }
        }
    }
}

/** The queue with [more] after it, each item once. */
private fun <T> Queue<T>.followedBy(more: Queue<T>, id: (T) -> Long): Queue<T> {
    val known = items.mapTo(HashSet(), id)
    return Queue(items + more.items.filterNot { id(it) in known }, canLoadMore = more.canLoadMore)
}

/** Everything shown has been decided. */
private fun Stat<Queue<*>>.isCleared() = this is Stat.Ready && value.items.isEmpty()

/** The queue without the items [decided] picks out. */
private fun <T> Queue<T>.without(decided: (T) -> Boolean) = copy(items = items.filterNot(decided))

/** A loaded page as the first part of a queue; anything else as it is. */
private fun <P, T> Stat<P>.toQueue(first: (P) -> Queue<T>): Stat<Queue<T>> = when (this) {
    is Stat.Ready -> Stat.Ready(first(value))
    Stat.Loading -> Stat.Loading
    Stat.NoAccess -> Stat.NoAccess
    is Stat.Failed -> this
}
