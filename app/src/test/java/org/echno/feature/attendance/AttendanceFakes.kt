package org.echno.feature.attendance

import java.time.LocalDate
import java.time.LocalDateTime
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.attendance.data.AttendanceRepository
import org.echno.feature.attendance.device.LocationFix
import org.echno.feature.attendance.device.LocationReader
import org.echno.feature.attendance.domain.AttendanceDay
import org.echno.feature.attendance.domain.AttendancePage
import org.echno.feature.attendance.domain.AttendanceRules
import org.echno.feature.attendance.domain.CalendarDay
import org.echno.feature.attendance.domain.ClockEvent
import org.echno.feature.attendance.domain.ClockEventType
import org.echno.feature.attendance.domain.Correction
import org.echno.feature.attendance.domain.CorrectionPage
import org.echno.feature.attendance.domain.CorrectionRequest
import org.echno.feature.attendance.domain.DeviceLocation
import org.echno.feature.attendance.domain.MonthSummary
import org.echno.feature.attendance.domain.Punch
import org.echno.feature.attendance.domain.PunchOutcome
import org.echno.feature.attendance.domain.TeamMember

/** Answers with whatever the test set, and records what was asked. */
class FakeAttendanceRepository : AttendanceRepository {
    /** Each employee's days today; an employee not set has none. */
    val days = mutableMapOf<Long, ApiResult<List<AttendanceDay>>>()
    val rules = mutableMapOf<Long, AttendanceRules>()
    val teams = mutableMapOf<Long, ApiResult<List<TeamMember>>>()

    /** Answers to punches, in turn; once used up, each punch is recorded as given. */
    val punchAnswers = ArrayDeque<ApiResult<PunchOutcome>>()
    var correctionAnswer: ApiResult<Unit> = ApiResult.Success(Unit)

    /** The approval queues as the server holds them: a decided item leaves, and the rest move up. */
    val offSiteQueue = mutableListOf<AttendanceDay>()
    val correctionQueue = mutableListOf<Correction>()

    val punches = mutableListOf<Punch>()
    val corrections = mutableListOf<CorrectionRequest>()

    override suspend fun getDays(employeeId: Long, from: LocalDate, to: LocalDate, pageSize: Int): ApiResult<List<AttendanceDay>> =
        days[employeeId] ?: ApiResult.Success(emptyList())

    override suspend fun getRules(projectId: Long): ApiResult<AttendanceRules> =
        ApiResult.Success(rules[projectId] ?: AttendanceRules.Unknown)

    override suspend fun getTeam(projectId: Long): ApiResult<List<TeamMember>> = teams[projectId] ?: ApiResult.Success(emptyList())

    override suspend fun punch(punch: Punch): ApiResult<PunchOutcome> {
        punches += punch
        return punchAnswers.removeFirstOrNull() ?: ApiResult.Success(PunchOutcome.Recorded(dayAfter(punch)))
    }

    override suspend fun requestCorrection(request: CorrectionRequest): ApiResult<Unit> {
        corrections += request
        return correctionAnswer
    }

    override suspend fun getCalendar(employeeId: Long, year: Int, month: Int): ApiResult<List<CalendarDay>> = ApiResult.Success(emptyList())

    override suspend fun getSummary(employeeId: Long, year: Int, month: Int): ApiResult<MonthSummary> = ApiResult.Failure(AppError.Network)

    override suspend fun getOffSiteDays(page: Int, pageSize: Int): ApiResult<AttendancePage> = ApiResult.Success(
        AttendancePage(
            offSiteQueue.drop(page * pageSize).take(pageSize),
            isLast = (page + 1) * pageSize >= offSiteQueue.size,
            totalCount = offSiteQueue.size.toLong()
        )
    )

    override suspend fun getOffSiteCount(): ApiResult<Long> = ApiResult.Success(0)

    override suspend fun decideOffSite(attendanceId: Long, approve: Boolean, remarks: String?): ApiResult<Unit> {
        offSiteQueue.removeAll { it.id == attendanceId }
        return ApiResult.Success(Unit)
    }

    override suspend fun getCorrections(page: Int, pageSize: Int): ApiResult<CorrectionPage> = ApiResult.Success(
        CorrectionPage(
            correctionQueue.drop(page * pageSize).take(pageSize),
            isLast = (page + 1) * pageSize >= correctionQueue.size,
            totalCount = correctionQueue.size.toLong()
        )
    )

    override suspend fun decideCorrection(id: Long, approve: Boolean, reason: String?): ApiResult<Unit> {
        correctionQueue.removeAll { it.id == id }
        return ApiResult.Success(Unit)
    }

    override suspend fun getProjectDay(projectId: Long, date: LocalDate, page: Int, pageSize: Int): ApiResult<AttendancePage> =
        ApiResult.Success(AttendancePage(emptyList(), isLast = true, totalCount = 0))

    /** The day as the backend would return it after [punch]: the punches so far, and this one. */
    private fun dayAfter(punch: Punch): AttendanceDay {
        val before = (days[punch.employeeId] as? ApiResult.Success)?.data?.firstOrNull { it.projectId == punch.projectId }
        val events = before?.events.orEmpty() + event(punch.type, punch.time)
        return attendanceDay(id = before?.id ?: 100, employeeId = punch.employeeId, projectId = punch.projectId, events = events)
    }
}

/** Always finds the device at the same place. */
class FakeLocationReader(var fix: LocationFix = LocationFix.Found(DeviceLocation(10.217, 76.4195, 8.0, null))) : LocationReader {
    var reads = 0

    override suspend fun current(): LocationFix {
        reads++
        return fix
    }

    override suspend fun placeName(latitude: Double, longitude: Double): String? = "Kakkanad, Kerala"
}

fun event(type: ClockEventType, time: LocalDateTime? = null) = ClockEvent(type, time, withinSite = true, null, null, null, false)

fun attendanceDay(id: Long = 1, employeeId: Long = 42, projectId: Long = 7, events: List<ClockEvent> = emptyList()) = AttendanceDay(
    id = id,
    employeeId = employeeId,
    employeeName = "Employee $employeeId",
    date = null,
    projectId = projectId,
    projectName = "Project $projectId",
    status = null,
    events = events,
    workMinutes = null,
    breakMinutes = null,
    late = false,
    leftEarly = false,
    offSiteDecision = null
)
