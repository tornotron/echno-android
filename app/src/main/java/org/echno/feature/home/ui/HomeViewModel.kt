package org.echno.feature.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.session.SelectedOrganization
import org.echno.feature.home.data.HomeRepository
import org.echno.feature.home.domain.IssueCounts
import org.echno.feature.home.domain.PeriodCount
import org.echno.feature.home.domain.Portfolio
import org.echno.feature.home.domain.PortfolioScope
import org.echno.feature.notification.data.UnreadNotifications
import org.echno.feature.profile.data.ProfileRepository
import org.echno.feature.profile.domain.Profile

/** A figure on the dashboard that loads on its own, so one that fails leaves the others standing. */
sealed interface Stat<out T> {
    data object Loading : Stat<Nothing>

    data class Ready<out T>(val value: T) : Stat<T>

    /** 403: the user's role doesn't cover it, or the module is switched off for the organization. */
    data object NoAccess : Stat<Nothing>

    data class Failed(val error: AppError) : Stat<Nothing>
}

/** The periods "Across Your Portfolio" can cover. */
enum class TimeRange(val days: Long) {
    Week(7),
    Month(30),
    Quarter(90)
}

/** Which greeting the header uses, from the device's clock. */
enum class DayPart { Morning, Afternoon, Evening }

/**
 * Everything the dashboard shows. [profile] and [unreadNotifications] are null until they load (and if
 * they can't); the rest says whether it is loading, loaded, not for this user, or failed. [scope] limits
 * the project figures (cards, progress, overview, open issues); [range] is the period of the activity
 * figures. [refreshing] while a pull-to-refresh runs; [refreshFailed] when a refresh couldn't reach
 * everything, so some figures are the earlier ones.
 */
data class HomeUiState(
    val dayPart: DayPart = DayPart.Morning,
    val profile: Profile? = null,
    val unreadNotifications: Long? = null,
    val portfolio: Stat<Portfolio> = Stat.Loading,
    val scope: PortfolioScope = PortfolioScope.All,
    val issues: Stat<IssueCounts> = Stat.Loading,
    val leaveApprovals: Stat<Long> = Stat.Loading,
    val attendanceApprovals: Stat<Long> = Stat.Loading,
    val expiringDocuments: Stat<Long> = Stat.Loading,
    val range: TimeRange = TimeRange.Week,
    val grns: Stat<PeriodCount> = Stat.Loading,
    val refreshing: Boolean = false,
    val refreshFailed: Boolean = false
)

/**
 * Loads the dashboard: who you are, the portfolio, its open issues, what waits on you and the activity
 * over the chosen period, all at once and each on its own, so the page fills in as answers arrive.
 *
 * Home stays at the bottom of the back stack, so this ViewModel lives while other sections are opened
 * on top. When Home comes back into view, [refreshIfStale] reloads quietly if the figures are older
 * than a minute; pulling down [refresh]es at any time. Switching organization goes back through the
 * picker, which clears the stack, so a new ViewModel loads the new organization. The unread count is
 * shared with the Notifications screen through [UnreadNotifications], so the bell follows what is read there.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: HomeRepository,
    private val profileRepository: ProfileRepository,
    private val selectedOrganization: SelectedOrganization,
    private val unreadNotifications: UnreadNotifications,
    private val clock: Clock
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState(dayPart = dayPart()))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var issuesJob: Job? = null
    private var grnJob: Job? = null

    // Figures already read since the last load, so going back to a scope or a period asks nothing again.
    private val issueCache = mutableMapOf<PortfolioScope, IssueCounts>()
    private val grnCache = mutableMapOf<TimeRange, PeriodCount>()

    /** When the last load finished, in epoch millis; null until the first one has. */
    private var loadedAt: Long? = null

    init {
        // Notifications read on their own screen clear the bell here at once, without asking the server.
        viewModelScope.launch {
            unreadNotifications.count.collect { count ->
                if (count != null) _uiState.update { it.copy(unreadNotifications = count) }
            }
        }
        load(LoadKind.First)
    }

    /** Starts over, as on first opening: for the error card's Retry. */
    fun retry() = load(LoadKind.First)

    /** Pull to refresh: reloads everything, keeping the figures on screen until the new ones arrive. */
    fun refresh() = load(LoadKind.Pull)

    /** Reloads quietly when the figures are older than [STALE_AFTER_MS]; the screen calls it each time it comes into view. */
    fun refreshIfStale() {
        val at = loadedAt ?: return
        if (loadJob?.isActive == true || clock.millis() - at < STALE_AFTER_MS) return
        load(LoadKind.Quiet)
    }

    fun selectScope(scope: PortfolioScope) {
        val state = _uiState.value
        val portfolio = (state.portfolio as? Stat.Ready)?.value ?: return
        if (scope == state.scope || !portfolio.contains(scope)) return
        _uiState.update { it.copy(scope = scope) }
        loadIssues(portfolio, scope)
    }

    fun selectRange(range: TimeRange) {
        if (range == _uiState.value.range) return
        _uiState.update { it.copy(range = range) }
        loadGrns(range)
    }

    private fun load(kind: LoadKind) {
        loadJob?.cancel()
        issuesJob?.cancel()
        grnJob?.cancel()
        issueCache.clear()
        grnCache.clear()
        val keep = kind != LoadKind.First
        _uiState.update {
            if (keep) {
                it.copy(dayPart = dayPart(), refreshing = kind == LoadKind.Pull, refreshFailed = false)
            } else {
                HomeUiState(dayPart = dayPart(), scope = it.scope, range = it.range)
            }
        }
        val range = _uiState.value.range
        loadJob =
            viewModelScope.launch {
                // Only touched on the main thread: every child below resumes there.
                var failed = false

                // Notes a failure (other than "not for you") on the way, for the refresh notice.
                fun <T> Stat<T>.afterLoad(result: ApiResult<T>): Stat<T> {
                    if (result is ApiResult.Failure && result.error !is AppError.Forbidden) failed = true
                    return after(result, keep)
                }

                coroutineScope {
                    launch {
                        // Without the profile the greeting has no name; nothing else depends on it.
                        val result = profileRepository.getMyProfile(selectedOrganization.id.value)
                        if (result is ApiResult.Success) _uiState.update { it.copy(profile = result.data) }
                    }
                    launch {
                        val result = repository.getUnreadNotificationCount()
                        if (result is ApiResult.Success) unreadNotifications.set(result.data)
                        _uiState.update {
                            it.copy(unreadNotifications = (result as? ApiResult.Success)?.data ?: it.unreadNotifications.takeIf { keep })
                        }
                    }
                    launch {
                        val result = repository.getPendingLeaveApprovalCount()
                        _uiState.update { it.copy(leaveApprovals = it.leaveApprovals.afterLoad(result)) }
                    }
                    launch {
                        val result = repository.getPendingAttendanceApprovalCount()
                        _uiState.update { it.copy(attendanceApprovals = it.attendanceApprovals.afterLoad(result)) }
                    }
                    launch {
                        val result = repository.getExpiringAssetDocumentCount(EXPIRING_WITHIN_DAYS)
                        _uiState.update { it.copy(expiringDocuments = it.expiringDocuments.afterLoad(result)) }
                    }
                    launch {
                        val result = fetchGrns(range)
                        if (result is ApiResult.Success) grnCache[range] = result.data
                        // Another period chosen meanwhile loads on its own.
                        _uiState.update { if (it.range != range) it else it.copy(grns = it.grns.afterLoad(result)) }
                    }
                    launch {
                        val result = repository.getPortfolio()
                        _uiState.update { state ->
                            val portfolio = (result as? ApiResult.Success)?.data
                            state.copy(
                                portfolio = state.portfolio.afterLoad(result),
                                // A project or site deleted since it was chosen falls back to everything.
                                scope = if (portfolio == null || portfolio.contains(state.scope)) state.scope else PortfolioScope.All
                            )
                        }
                        val portfolio = (result as? ApiResult.Success)?.data ?: return@launch
                        val scope = _uiState.value.scope
                        val issues = fetchIssues(portfolio, scope)
                        if (issues is ApiResult.Success) issueCache[scope] = issues.data
                        _uiState.update { if (it.scope != scope) it else it.copy(issues = it.issues.afterLoad(issues)) }
                    }
                }
                loadedAt = clock.millis()
                _uiState.update { it.copy(refreshing = false, refreshFailed = keep && failed) }
            }
    }

    private fun loadIssues(portfolio: Portfolio, scope: PortfolioScope) {
        issuesJob?.cancel()
        val cached = issueCache[scope]
        _uiState.update { it.copy(issues = if (cached != null) Stat.Ready(cached) else Stat.Loading) }
        if (cached != null) return
        issuesJob =
            viewModelScope.launch {
                val result = fetchIssues(portfolio, scope)
                if (result is ApiResult.Success) issueCache[scope] = result.data
                _uiState.update { if (it.scope != scope) it else it.copy(issues = Stat.Loading.after(result, keep = false)) }
            }
    }

    private fun loadGrns(range: TimeRange) {
        grnJob?.cancel()
        val cached = grnCache[range]
        _uiState.update { it.copy(grns = if (cached != null) Stat.Ready(cached) else Stat.Loading) }
        if (cached != null) return
        grnJob =
            viewModelScope.launch {
                val result = fetchGrns(range)
                if (result is ApiResult.Success) grnCache[range] = result.data
                _uiState.update { if (it.range != range) it else it.copy(grns = Stat.Loading.after(result, keep = false)) }
            }
    }

    /** One count for the organization or a project; a site adds up its projects', asked for together. */
    private suspend fun fetchIssues(portfolio: Portfolio, scope: PortfolioScope): ApiResult<IssueCounts> = when (scope) {
        PortfolioScope.All -> repository.getIssueCounts(null)
        is PortfolioScope.OneProject -> repository.getIssueCounts(scope.projectId)
        is PortfolioScope.OneSite ->
            coroutineScope {
                val results = portfolio.projectsIn(scope).map { async { repository.getIssueCounts(it.id) } }.awaitAll()
                results.firstOrNull { it is ApiResult.Failure }
                    ?: ApiResult.Success(results.total())
            }
    }

    /** Adds up results that all succeeded. */
    private fun List<ApiResult<IssueCounts>>.total(): IssueCounts =
        fold(IssueCounts(open = 0, blocked = 0)) { total, result -> total + (result as ApiResult.Success).data }

    /** GRNs over the last [range], and over the same length of time before it for the trend. */
    private suspend fun fetchGrns(range: TimeRange): ApiResult<PeriodCount> = coroutineScope {
        val now = LocalDateTime.now(localClock())
        val start = now.minusDays(range.days)
        val current = async { repository.getGrnCount(start, now) }
        val previous = async { repository.getGrnCount(start.minusDays(range.days), start) }
        when (val result = current.await()) {
            is ApiResult.Failure -> result
            // Without the earlier period there is no trend, but the count still shows.
            is ApiResult.Success -> ApiResult.Success(PeriodCount(result.data, (previous.await() as? ApiResult.Success)?.data))
        }
    }

    private fun dayPart(): DayPart = when (LocalTime.now(localClock()).hour) {
        in 5..11 -> DayPart.Morning
        in 12..16 -> DayPart.Afternoon
        else -> DayPart.Evening
    }

    /** The injected clock is UTC; greetings and periods follow the device's time zone. */
    private fun localClock(): Clock = clock.withZone(ZoneId.systemDefault())

    private enum class LoadKind {
        /** Opening, or Retry: everything shows as loading. */
        First,

        /** Pull to refresh: the spinner shows, the figures stay until replaced. */
        Pull,

        /** Back in view after a while: no spinner, the figures stay until replaced. */
        Quiet
    }

    companion object {
        /** Figures older than this are reloaded when Home comes back into view. */
        const val STALE_AFTER_MS = 60_000L

        /** How far ahead the Attention card looks for asset documents lapsing. */
        const val EXPIRING_WITHIN_DAYS = 7
    }
}

/**
 * The figure after a load: the new value; 403 as [Stat.NoAccess]; any other failure as [Stat.Failed],
 * unless [keep] (a refresh) and a value is already shown, which then stays.
 */
private fun <T> Stat<T>.after(result: ApiResult<T>, keep: Boolean): Stat<T> = when (result) {
    is ApiResult.Success -> Stat.Ready(result.data)
    is ApiResult.Failure ->
        when {
            result.error is AppError.Forbidden -> Stat.NoAccess
            keep && this is Stat.Ready -> this
            else -> Stat.Failed(result.error)
        }
}
