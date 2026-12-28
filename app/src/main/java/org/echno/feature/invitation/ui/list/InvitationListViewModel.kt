package org.echno.feature.invitation.ui.list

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
import org.echno.feature.invitation.data.InvitationRepository
import org.echno.feature.invitation.domain.Invitation

/** How the last thing done to an invitation, or the last attempt to load more, turned out. */
sealed interface InvitationNotice {
    data class Resent(val email: String) : InvitationNotice

    data class Revoked(val email: String) : InvitationNotice

    data class Failed(val error: AppError) : InvitationNotice
}

/** [busyId] is the invitation being sent again or revoked. [refreshing] during a pull to refresh. */
data class InvitationListUiState(
    val content: Stat<List<Invitation>> = Stat.Loading,
    val canLoadMore: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshing: Boolean = false,
    val busyId: String? = null,
    val notice: InvitationNotice? = null
)

/**
 * The organization's invitations, newest first. The screen stays on the back stack under the invite form, and
 * emails go out and get accepted meanwhile, so it reloads quietly each time it comes back into view.
 */
@HiltViewModel
class InvitationListViewModel @Inject constructor(private val repository: InvitationRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(InvitationListUiState())
    val uiState: StateFlow<InvitationListUiState> = _uiState.asStateFlow()

    private var nextPage = 0
    private var job: Job? = null

    init {
        load(keep = false)
    }

    fun retry() {
        _uiState.update { it.copy(content = Stat.Loading) }
        load(keep = false)
    }

    fun refresh() {
        if (_uiState.value.busyId != null) return
        _uiState.update { it.copy(refreshing = true, notice = null) }
        load(keep = true)
    }

    /** The screen came into view: reload what it already shows. */
    fun onShown() {
        val state = _uiState.value
        if (job?.isActive != true && state.busyId == null && state.content is Stat.Ready) load(keep = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (!state.canLoadMore || state.busyId != null || job?.isActive == true) return
        _uiState.update { it.copy(loadingMore = true, notice = null) }
        job =
            viewModelScope.launch {
                val result = repository.getInvitations(nextPage, PAGE_SIZE)
                _uiState.update { current ->
                    when (result) {
                        is ApiResult.Success -> {
                            nextPage++
                            // One sent since the last page shifts the rest along, so a page can repeat one already shown.
                            val shown = current.shown()
                            current.copy(
                                content = Stat.Ready(shown + result.data.invitations.without(shown)),
                                canLoadMore = !result.data.isLast,
                                loadingMore = false
                            )
                        }
                        is ApiResult.Failure -> current.copy(loadingMore = false, notice = InvitationNotice.Failed(result.error))
                    }
                }
            }
    }

    fun resend(invitation: Invitation) = change(invitation, InvitationNotice.Resent(invitation.email)) { repository.resend(it) }

    fun revoke(invitation: Invitation) = change(invitation, InvitationNotice.Revoked(invitation.email)) { repository.revoke(it) }

    private fun change(invitation: Invitation, success: InvitationNotice, call: suspend (String) -> ApiResult<Invitation>) {
        if (_uiState.value.busyId != null) return
        // A list read before the change would put the invitation back as it was.
        job?.cancel()
        _uiState.update { it.copy(busyId = invitation.id, notice = null, refreshing = false, loadingMore = false) }
        viewModelScope.launch {
            val result = call(invitation.id)
            _uiState.update { state ->
                when (result) {
                    is ApiResult.Success ->
                        state.copy(
                            content = Stat.Ready(state.shown().map { if (it.id == result.data.id) result.data else it }),
                            busyId = null,
                            notice = success
                        )
                    is ApiResult.Failure -> state.copy(busyId = null, notice = InvitationNotice.Failed(result.error))
                }
            }
            // Refused because it changed meanwhile, most likely: they accepted it. Show how it stands.
            if (result is ApiResult.Failure && result.error is AppError.Validation) load(keep = true)
        }
    }

    /** The newest invitations. [keep] leaves the list as it is if that fails, and keeps the older pages under it. */
    private fun load(keep: Boolean) {
        job?.cancel()
        _uiState.update { it.copy(loadingMore = false) }
        job =
            viewModelScope.launch {
                val result = repository.getInvitations(page = 0, pageSize = PAGE_SIZE)
                _uiState.update { state ->
                    val older = keep && nextPage > 1
                    val merged =
                        result.map { page ->
                            if (older) page.invitations + state.shown().without(page.invitations) else page.invitations
                        }
                    if (result is ApiResult.Success && !older) nextPage = 1
                    state.copy(
                        content = state.content.after(merged, keep),
                        canLoadMore = if (result is ApiResult.Success && !older) !result.data.isLast else state.canLoadMore,
                        refreshing = false
                    )
                }
            }
    }

    private fun InvitationListUiState.shown(): List<Invitation> = (content as? Stat.Ready)?.value.orEmpty()

    private fun List<Invitation>.without(others: List<Invitation>): List<Invitation> {
        val ids = others.mapTo(HashSet()) { it.id }
        return filterNot { it.id in ids }
    }

    companion object {
        const val PAGE_SIZE = 30
    }
}
