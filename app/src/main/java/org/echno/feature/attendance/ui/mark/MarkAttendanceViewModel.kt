package org.echno.feature.attendance.ui.mark

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.ui.Stat
import org.echno.core.ui.after
import org.echno.feature.attendance.data.AttendanceRepository
import org.echno.feature.attendance.device.LocationFix
import org.echno.feature.attendance.device.LocationProblem
import org.echno.feature.attendance.device.LocationReader
import org.echno.feature.attendance.domain.AttendanceDay
import org.echno.feature.attendance.domain.AttendanceRules
import org.echno.feature.attendance.domain.ClockEventType
import org.echno.feature.attendance.domain.CorrectionRequest
import org.echno.feature.attendance.domain.DeviceLocation
import org.echno.feature.attendance.domain.Punch
import org.echno.feature.attendance.domain.PunchOutcome
import org.echno.feature.attendance.domain.TeamMember
import org.echno.feature.people.data.PeopleRepository
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.project.data.ProjectRepository

/** The two halves of the screen: marking today, or asking to correct a past day. */
enum class AttendanceTab { Mark, Request }

/** A project to mark attendance at. */
data class ProjectOption(val id: Long, val name: String)

/** Whether the screen can be used: who the user is and where they can mark is known first. */
sealed interface MarkSetup {
    data object Loading : MarkSetup

    data class Failed(val error: AppError) : MarkSetup

    /** The user has no employee record here, so no attendance of their own. */
    data object NoEmployee : MarkSetup

    data object Ready : MarkSetup
}

/** Where the device is, as far as the screen knows. */
sealed interface LocationState {
    data object Idle : LocationState

    data object Finding : LocationState

    data class Found(val location: DeviceLocation, val place: String?) : LocationState

    data class Failed(val problem: LocationProblem) : LocationState
}

/** Why a punch wasn't sent, or was refused. */
sealed interface MarkProblem {
    data object PhotoMissing : MarkProblem

    data object LocationMissing : MarkProblem

    data object ReasonMissing : MarkProblem

    data class Failed(val error: AppError) : MarkProblem
}

/**
 * Marking today. [today] is the chosen person's day at the chosen project: loading, known (null when they
 * haven't checked in there), or failed. [action] is the punch chosen among [available]. [offSite] once the
 * backend said the punch is away from the site and wants [offSiteReason]. [saved] the last punch recorded.
 */
data class MarkForm(
    val forTeam: Boolean = false,
    val projectId: Long? = null,
    val memberId: Long? = null,
    val team: Stat<List<TeamMember>> = Stat.Loading,
    val today: Stat<AttendanceDay?> = Stat.Loading,
    val rules: AttendanceRules = AttendanceRules.Unknown,
    val action: ClockEventType? = null,
    val photo: File? = null,
    val remarks: String = "",
    val offSite: PunchOutcome.ReasonNeeded? = null,
    val offSiteReason: String = "",
    val saving: Boolean = false,
    val problem: MarkProblem? = null,
    val saved: ClockEventType? = null,
    val savedAt: LocalTime? = null
) {
    /** What can be punched next, once the day is known. */
    val available: List<ClockEventType>
        get() {
            val day = (today as? Stat.Ready)?.value
            return when {
                today !is Stat.Ready -> emptyList()
                forTeam && memberId == null -> emptyList()
                day == null -> listOf(ClockEventType.CheckIn)
                else -> day.nextEvents(rules.breaksAllowed)
            }
        }

    /** The photo is the employee's own proof of being on site: asked for only when marking oneself. */
    val photoRequired: Boolean
        get() = !forTeam &&
            when (action) {
                ClockEventType.CheckIn -> rules.photoOnCheckIn
                ClockEventType.CheckOut -> rules.photoOnCheckOut
                else -> false
            }
}

/** The form for another person or project: nothing chosen, nothing refused, no reason asked for. */
private fun MarkForm.cleared() = copy(action = null, offSite = null, offSiteReason = "", problem = null)

/** Why a correction request wasn't sent, or was refused. */
sealed interface RequestProblem {
    data object ReasonMissing : RequestProblem

    data object OutBeforeIn : RequestProblem

    data class Failed(val error: AppError) : RequestProblem
}

/** Asking to correct a past day of one's own: when, where, the times worked, and why. */
data class RequestForm(
    val date: LocalDate,
    val projectId: Long? = null,
    val clockIn: LocalTime = DEFAULT_CLOCK_IN,
    val clockOut: LocalTime? = DEFAULT_CLOCK_OUT,
    val reason: String = "",
    val sending: Boolean = false,
    val problem: RequestProblem? = null,
    val sent: Boolean = false
)

data class MarkAttendanceUiState(
    val today: LocalDate,
    val tab: AttendanceTab,
    val setup: MarkSetup = MarkSetup.Loading,
    val access: PeopleAccess? = null,
    val projects: List<ProjectOption> = emptyList(),
    val location: LocationState = LocationState.Idle,
    val mark: MarkForm = MarkForm(),
    val request: RequestForm
) {
    val canMarkForOthers: Boolean get() = access?.canMarkForOthers == true
}

/**
 * Mark Attendance and Request Attendance. Marking is for today only, at the device's time: a check-in, a
 * break, or the check-out, for oneself (with the site photo) or, for a role that may, for someone on the
 * project's team. The device's position goes with every punch; away from the site, the backend asks for a
 * reason and holds the day for approval. Past days go through a correction request instead.
 */
@HiltViewModel(assistedFactory = MarkAttendanceViewModel.Factory::class)
class MarkAttendanceViewModel @AssistedInject constructor(
    @Assisted startTab: AttendanceTab,
    @Assisted requestDate: LocalDate?,
    private val repository: AttendanceRepository,
    private val people: PeopleRepository,
    private val projects: ProjectRepository,
    private val locationReader: LocationReader,
    private val clock: Clock
) : ViewModel() {
    private val todayDate = LocalDate.now(localClock())

    private val _uiState =
        MutableStateFlow(
            MarkAttendanceUiState(
                today = todayDate,
                tab = startTab,
                request = RequestForm(date = requestDate?.takeIf { !it.isAfter(todayDate) } ?: todayDate.minusDays(1))
            )
        )
    val uiState: StateFlow<MarkAttendanceUiState> = _uiState.asStateFlow()

    private var setupJob: Job? = null
    private var todayJob: Job? = null
    private var rulesJob: Job? = null
    private var teamJob: Job? = null
    private var locationJob: Job? = null

    init {
        loadSetup()
    }

    fun retrySetup() = loadSetup()

    fun selectTab(tab: AttendanceTab) = _uiState.update { it.copy(tab = tab) }

    // Marking

    fun setForTeam(forTeam: Boolean) {
        val state = _uiState.value
        if (forTeam == state.mark.forTeam || (forTeam && !state.canMarkForOthers)) return
        discardPhoto()
        _uiState.update {
            it.copy(mark = MarkForm(forTeam = forTeam, projectId = it.mark.projectId, rules = it.mark.rules, team = Stat.Loading))
        }
        val projectId = state.mark.projectId ?: return
        if (forTeam) {
            loadTeam(projectId)
            _uiState.update { it.copy(mark = it.mark.copy(today = Stat.Ready(null))) }
        } else {
            loadToday(projectId)
        }
    }

    fun selectProject(projectId: Long) {
        if (projectId == _uiState.value.mark.projectId) return
        _uiState.update {
            it.copy(
                mark = it.mark.copy(projectId = projectId, memberId = null).cleared(),
                // The request form follows the project chosen for marking until it is changed there.
                request = if (it.request.projectId == null) it.request.copy(projectId = projectId) else it.request
            )
        }
        loadRules(projectId)
        if (_uiState.value.mark.forTeam) {
            loadTeam(projectId)
            _uiState.update { it.copy(mark = it.mark.copy(today = Stat.Ready(null))) }
        } else {
            loadToday(projectId)
        }
    }

    fun selectMember(memberId: Long) {
        val mark = _uiState.value.mark
        if (!mark.forTeam || memberId == mark.memberId) return
        _uiState.update { it.copy(mark = it.mark.copy(memberId = memberId).cleared()) }
        mark.projectId?.let { loadToday(it) }
    }

    fun retryToday() {
        val mark = _uiState.value.mark
        val projectId = mark.projectId ?: return
        if (mark.forTeam && mark.team !is Stat.Ready) loadTeam(projectId)
        if (!mark.forTeam || mark.memberId != null) loadToday(projectId)
    }

    fun selectAction(action: ClockEventType) {
        if (action !in _uiState.value.mark.available) return
        _uiState.update { it.copy(mark = it.mark.copy(action = action, problem = null, offSite = null, offSiteReason = "")) }
    }

    /** A photo just taken replaces any earlier one, which is deleted. */
    fun setPhoto(photo: File) {
        discardPhoto()
        _uiState.update { it.copy(mark = it.mark.copy(photo = photo, problem = null)) }
    }

    fun retakePhoto() {
        discardPhoto()
        _uiState.update { it.copy(mark = it.mark.copy(photo = null)) }
    }

    fun setRemarks(remarks: String) = _uiState.update { it.copy(mark = it.mark.copy(remarks = remarks.take(REMARKS_MAX))) }

    fun setOffSiteReason(reason: String) =
        _uiState.update { it.copy(mark = it.mark.copy(offSiteReason = reason.take(OFF_SITE_REASON_MAX), problem = null)) }

    /** Reads the device's position. The screen calls it once location permission is granted, and on Try Again. */
    fun locate() {
        if (locationJob?.isActive == true) return
        _uiState.update { it.copy(location = LocationState.Finding) }
        locationJob =
            viewModelScope.launch {
                val state =
                    when (val fix = locationReader.current()) {
                        is LocationFix.Failed -> LocationState.Failed(fix.problem)
                        is LocationFix.Found -> {
                            // The position is shown at once; the place name follows if the device can find one.
                            _uiState.update { it.copy(location = LocationState.Found(fix.location, place = null)) }
                            LocationState.Found(fix.location, locationReader.placeName(fix.location.latitude, fix.location.longitude))
                        }
                    }
                _uiState.update { it.copy(location = state) }
            }
    }

    /** The user refused location: say so, and offer the settings. */
    fun locationRefused() = _uiState.update { it.copy(location = LocationState.Failed(LocationProblem.NoPermission)) }

    fun save() {
        val state = _uiState.value
        val mark = state.mark
        val employeeId = (if (mark.forTeam) mark.memberId else state.access?.employeeId) ?: return
        val projectId = mark.projectId ?: return
        val action = mark.action ?: return
        if (mark.saving || action !in mark.available) return
        val location = (state.location as? LocationState.Found)?.location
        val problem =
            when {
                mark.photoRequired && mark.photo == null -> MarkProblem.PhotoMissing
                mark.rules.locationRequired && location == null -> MarkProblem.LocationMissing
                mark.offSite != null && mark.offSiteReason.isBlank() -> MarkProblem.ReasonMissing
                else -> null
            }
        if (problem != null) {
            _uiState.update { it.copy(mark = it.mark.copy(problem = problem)) }
            return
        }
        val punch =
            Punch(
                type = action,
                employeeId = employeeId,
                projectId = projectId,
                attendanceId = (mark.today as? Stat.Ready)?.value?.id,
                time = LocalDateTime.now(localClock()),
                location = location,
                photo = mark.photo.takeIf { !mark.forTeam },
                remarks = mark.remarks,
                offSiteReason = mark.offSiteReason.takeIf { mark.offSite != null }
            )
        _uiState.update { it.copy(mark = it.mark.copy(saving = true, problem = null, saved = null)) }
        viewModelScope.launch {
            val result = repository.punch(punch)
            when (result) {
                is ApiResult.Failure ->
                    _uiState.update { it.copy(mark = it.mark.copy(saving = false, problem = MarkProblem.Failed(result.error))) }
                is ApiResult.Success ->
                    when (val outcome = result.data) {
                        is PunchOutcome.ReasonNeeded -> _uiState.update { it.copy(mark = it.mark.copy(saving = false, offSite = outcome)) }
                        is PunchOutcome.Recorded -> {
                            discardPhoto()
                            _uiState.update { current ->
                                // Another person or project chosen meanwhile keeps its own day.
                                if (current.mark.projectId != projectId || current.mark.memberId != mark.memberId) {
                                    return@update current.copy(mark = current.mark.copy(saving = false))
                                }
                                val updated =
                                    current.mark.copy(
                                        today = Stat.Ready(outcome.day),
                                        photo = null,
                                        remarks = "",
                                        offSite = null,
                                        offSiteReason = "",
                                        saving = false,
                                        saved = action,
                                        savedAt = punch.time.toLocalTime()
                                    )
                                current.copy(mark = updated.copy(action = updated.available.firstOrNull()))
                            }
                        }
                    }
            }
        }
    }

    fun dismissSaved() = _uiState.update { it.copy(mark = it.mark.copy(saved = null, savedAt = null)) }

    // Requesting a correction

    fun setRequestDate(date: LocalDate) {
        if (date.isAfter(todayDate)) return
        _uiState.update { it.copy(request = it.request.copy(date = date, problem = null, sent = false)) }
    }

    fun setRequestProject(projectId: Long) = _uiState.update { it.copy(request = it.request.copy(projectId = projectId, sent = false)) }

    fun setClockIn(time: LocalTime) = _uiState.update { it.copy(request = it.request.copy(clockIn = time, problem = null, sent = false)) }

    fun setClockOut(time: LocalTime?) =
        _uiState.update { it.copy(request = it.request.copy(clockOut = time, problem = null, sent = false)) }

    fun setReason(reason: String) =
        _uiState.update { it.copy(request = it.request.copy(reason = reason.take(REQUEST_REASON_MAX), problem = null, sent = false)) }

    fun sendRequest() {
        val state = _uiState.value
        val form = state.request
        val employeeId = state.access?.employeeId ?: return
        val projectId = form.projectId ?: return
        if (form.sending) return
        val problem =
            when {
                form.reason.isBlank() -> RequestProblem.ReasonMissing
                form.clockOut != null && !form.clockOut.isAfter(form.clockIn) -> RequestProblem.OutBeforeIn
                else -> null
            }
        if (problem != null) {
            _uiState.update { it.copy(request = it.request.copy(problem = problem)) }
            return
        }
        _uiState.update { it.copy(request = it.request.copy(sending = true, problem = null)) }
        viewModelScope.launch {
            val request = CorrectionRequest(employeeId, projectId, form.date, form.clockIn, form.clockOut, form.reason)
            val result = repository.requestCorrection(request)
            _uiState.update {
                when (result) {
                    is ApiResult.Success -> it.copy(request = it.request.copy(sending = false, sent = true, reason = ""))
                    is ApiResult.Failure ->
                        it.copy(request = it.request.copy(sending = false, problem = RequestProblem.Failed(result.error)))
                }
            }
        }
    }

    // Loading

    private fun loadSetup() {
        setupJob?.cancel()
        _uiState.update { it.copy(setup = MarkSetup.Loading) }
        setupJob =
            viewModelScope.launch {
                val accessCall = async { people.getAccess() }
                val projectsCall = async { projects.getProjects(page = 0, pageSize = PROJECT_PAGE) }
                val access =
                    when (val result = accessCall.await()) {
                        is ApiResult.Success -> result.data
                        is ApiResult.Failure -> {
                            _uiState.update { it.copy(setup = MarkSetup.Failed(result.error)) }
                            return@launch
                        }
                    }
                val employeeId = access.employeeId
                if (employeeId == null) {
                    _uiState.update { it.copy(access = access, setup = MarkSetup.NoEmployee) }
                    return@launch
                }
                val options =
                    when (val result = projectsCall.await()) {
                        is ApiResult.Success -> result.data.projects.map { ProjectOption(it.id, it.name) }.sortedBy { it.name.lowercase() }
                        is ApiResult.Failure -> {
                            _uiState.update { it.copy(setup = MarkSetup.Failed(result.error)) }
                            return@launch
                        }
                    }
                // Start where the user is already checked in today, if anywhere; else the first project.
                val mine = (repository.getDays(employeeId, todayDate, todayDate) as? ApiResult.Success)?.data.orEmpty()
                val ids = options.mapTo(HashSet()) { it.id }
                val open =
                    mine.firstOrNull { day ->
                        day.projectId in ids && day.events.isNotEmpty() && day.nextEvents(breaksAllowed = true).isNotEmpty()
                    }
                val start = open?.projectId ?: options.firstOrNull()?.id
                _uiState.update {
                    it.copy(
                        access = access,
                        projects = options,
                        setup = MarkSetup.Ready,
                        request = it.request.copy(projectId = it.request.projectId ?: start)
                    )
                }
                if (start != null) selectProject(start)
            }
    }

    private fun loadRules(projectId: Long) {
        rulesJob?.cancel()
        rulesJob =
            viewModelScope.launch {
                val rules = (repository.getRules(projectId) as? ApiResult.Success)?.data ?: AttendanceRules.Unknown
                _uiState.update { state ->
                    if (state.mark.projectId != projectId) return@update state
                    val mark = state.mark.copy(rules = rules)
                    state.copy(mark = mark.copy(action = mark.action?.takeIf { it in mark.available } ?: mark.available.firstOrNull()))
                }
            }
    }

    private fun loadTeam(projectId: Long) {
        teamJob?.cancel()
        _uiState.update { it.copy(mark = it.mark.copy(team = Stat.Loading)) }
        teamJob =
            viewModelScope.launch {
                val self = _uiState.value.access?.employeeId
                val result = repository.getTeam(projectId)
                _uiState.update { state ->
                    if (state.mark.projectId != projectId) return@update state
                    val others = (result as? ApiResult.Success)?.data?.filter { it.id != self }
                    val team = if (others != null) Stat.Ready(others) else Stat.Loading.after(result, keep = false)
                    state.copy(mark = state.mark.copy(team = team))
                }
            }
    }

    /** The chosen person's day at [projectId]; the action moves to the first punch it allows. */
    private fun loadToday(projectId: Long) {
        val state = _uiState.value
        val employeeId = (if (state.mark.forTeam) state.mark.memberId else state.access?.employeeId) ?: return
        todayJob?.cancel()
        _uiState.update { it.copy(mark = it.mark.copy(today = Stat.Loading, action = null)) }
        todayJob =
            viewModelScope.launch {
                val result = repository.getDays(employeeId, todayDate, todayDate)
                _uiState.update { current ->
                    val person = if (current.mark.forTeam) current.mark.memberId else current.access?.employeeId
                    if (current.mark.projectId != projectId || person != employeeId) return@update current
                    val today =
                        when (result) {
                            is ApiResult.Success -> Stat.Ready(result.data.firstOrNull { it.projectId == projectId })
                            is ApiResult.Failure -> Stat.Loading.after(result, keep = false)
                        }
                    val mark = current.mark.copy(today = today)
                    current.copy(mark = mark.copy(action = mark.available.firstOrNull()))
                }
            }
    }

    private fun discardPhoto() {
        _uiState.value.mark.photo?.delete()
    }

    override fun onCleared() {
        discardPhoto()
    }

    /** The injected clock is UTC; a punch carries the site's wall-clock time, which is the device's. */
    private fun localClock(): Clock = clock.withZone(ZoneId.systemDefault())

    @AssistedFactory
    interface Factory {
        fun create(startTab: AttendanceTab, requestDate: LocalDate?): MarkAttendanceViewModel
    }

    companion object {
        const val REMARKS_MAX = 200
        const val OFF_SITE_REASON_MAX = 500
        const val REQUEST_REASON_MAX = 1000

        /** As many projects as one request brings; the picker lists them by name. */
        const val PROJECT_PAGE = 200
    }
}

private val DEFAULT_CLOCK_IN: LocalTime = LocalTime.of(9, 0)
private val DEFAULT_CLOCK_OUT: LocalTime = LocalTime.of(18, 0)
