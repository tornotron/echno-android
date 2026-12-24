package org.echno.feature.attendance.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.core.network.safeApiCall
import org.echno.feature.attendance.data.dto.AttendanceApprovalDto
import org.echno.feature.attendance.data.dto.AttendanceDto
import org.echno.feature.attendance.data.dto.AttendanceSettingsDto
import org.echno.feature.attendance.data.dto.AttendanceSummaryDto
import org.echno.feature.attendance.data.dto.CalendarDayDto
import org.echno.feature.attendance.data.dto.CheckInRequestDto
import org.echno.feature.attendance.data.dto.ClockEventDto
import org.echno.feature.attendance.data.dto.ClockEventRequestDto
import org.echno.feature.attendance.data.dto.OffSiteProblemDto
import org.echno.feature.attendance.data.dto.RegularizationActionDto
import org.echno.feature.attendance.data.dto.RegularizationByDateDto
import org.echno.feature.attendance.data.dto.RegularizationDto
import org.echno.feature.attendance.data.dto.TeamMemberDto
import org.echno.feature.attendance.domain.AttendanceDay
import org.echno.feature.attendance.domain.AttendancePage
import org.echno.feature.attendance.domain.AttendanceRules
import org.echno.feature.attendance.domain.AttendanceStatus
import org.echno.feature.attendance.domain.CalendarDay
import org.echno.feature.attendance.domain.ClockEvent
import org.echno.feature.attendance.domain.ClockEventType
import org.echno.feature.attendance.domain.Correction
import org.echno.feature.attendance.domain.CorrectionPage
import org.echno.feature.attendance.domain.CorrectionRequest
import org.echno.feature.attendance.domain.DayState
import org.echno.feature.attendance.domain.Decision
import org.echno.feature.attendance.domain.MonthSummary
import org.echno.feature.attendance.domain.Punch
import org.echno.feature.attendance.domain.PunchOutcome
import org.echno.feature.attendance.domain.TeamMember
import retrofit2.HttpException

interface AttendanceRepository {
    /** An employee's days between [from] and [to], inclusive, latest first: the first page of [pageSize]. */
    suspend fun getDays(employeeId: Long, from: LocalDate, to: LocalDate, pageSize: Int = 20): ApiResult<List<AttendanceDay>>

    /** What [projectId] asks of a punch. A role that can't read the settings gets [AttendanceRules.Unknown]. */
    suspend fun getRules(projectId: Long): ApiResult<AttendanceRules>

    suspend fun getTeam(projectId: Long): ApiResult<List<TeamMember>>

    /** Records a check-in (no attendance id yet) or a later punch on the open day. */
    suspend fun punch(punch: Punch): ApiResult<PunchOutcome>

    suspend fun requestCorrection(request: CorrectionRequest): ApiResult<Unit>

    suspend fun getCalendar(employeeId: Long, year: Int, month: Int): ApiResult<List<CalendarDay>>

    suspend fun getSummary(employeeId: Long, year: Int, month: Int): ApiResult<MonthSummary>

    /** Days held for being off site that the user may decide, newest first. */
    suspend fun getOffSiteDays(page: Int, pageSize: Int): ApiResult<AttendancePage>

    suspend fun getOffSiteCount(): ApiResult<Long>

    suspend fun decideOffSite(attendanceId: Long, approve: Boolean, remarks: String?): ApiResult<Unit>

    /** Correction requests waiting for a decision, each with the day it is for. */
    suspend fun getCorrections(page: Int, pageSize: Int): ApiResult<CorrectionPage>

    /** Approves, or rejects with [reason]. */
    suspend fun decideCorrection(id: Long, approve: Boolean, reason: String?): ApiResult<Unit>

    /** Everyone's day at a project, by name. */
    suspend fun getProjectDay(projectId: Long, date: LocalDate, page: Int, pageSize: Int): ApiResult<AttendancePage>
}

class DefaultAttendanceRepository @Inject constructor(private val api: AttendanceApi) : AttendanceRepository {
    override suspend fun getDays(employeeId: Long, from: LocalDate, to: LocalDate, pageSize: Int): ApiResult<List<AttendanceDay>> =
        safeApiCall {
            api.getEmployeeAttendance(employeeId, from.toString(), to.toString(), pageSize = pageSize).content.map { it.toDomain() }
        }

    override suspend fun getRules(projectId: Long): ApiResult<AttendanceRules> {
        val result = safeApiCall { api.getProjectSettings(projectId).toDomain() }
        // Not being allowed to read the rules doesn't stop anyone marking: the backend applies them anyway.
        return if (result is ApiResult.Failure && result.error is AppError.Forbidden) {
            ApiResult.Success(AttendanceRules.Unknown)
        } else {
            result
        }
    }

    override suspend fun getTeam(projectId: Long): ApiResult<List<TeamMember>> = safeApiCall {
        api.getProjectTeam(projectId).content.map { it.toDomain() }
    }

    override suspend fun punch(punch: Punch): ApiResult<PunchOutcome> = safeApiCall {
        try {
            val day =
                if (punch.type == ClockEventType.CheckIn) {
                    api.checkIn(jsonPart(punch.toCheckIn()), photoPart(punch, CHECK_IN_PHOTO_PART))
                } else {
                    val attendanceId = requireNotNull(punch.attendanceId) { "A ${punch.type} needs the open day's id" }
                    api.recordClockEvent(jsonPart(punch.toClockEvent(attendanceId)), photoPart(punch, CLOCK_EVENT_PHOTO_PART))
                }
            PunchOutcome.Recorded(day.toDomain())
        } catch (e: HttpException) {
            e.offSiteOrNull() ?: throw e
        }
    }

    override suspend fun requestCorrection(request: CorrectionRequest): ApiResult<Unit> = safeApiCall {
        api.requestByDate(
            RegularizationByDateDto(
                employeeId = request.employeeId,
                projectId = request.projectId,
                attendanceDate = request.date.toString(),
                reason = request.reason.trim(),
                clockInTime = request.clockIn.toWire(),
                clockOutTime = request.clockOut?.toWire()
            )
        )
        Unit
    }

    override suspend fun getCalendar(employeeId: Long, year: Int, month: Int): ApiResult<List<CalendarDay>> = safeApiCall {
        api.getCalendar(employeeId, year, month).mapNotNull { it.toDomain() }
    }

    override suspend fun getSummary(employeeId: Long, year: Int, month: Int): ApiResult<MonthSummary> =
        safeApiCall { api.getSummary(employeeId, month = month, year = year).toDomain() }

    override suspend fun getOffSiteDays(page: Int, pageSize: Int): ApiResult<AttendancePage> = safeApiCall {
        val result = api.getOffSiteApprovals(page, pageSize)
        AttendancePage(result.content.map { it.toDomain() }, isLast = result.isLast, totalCount = result.totalElements)
    }

    override suspend fun getOffSiteCount(): ApiResult<Long> = safeApiCall { api.getOffSiteApprovalCount().count }

    override suspend fun decideOffSite(attendanceId: Long, approve: Boolean, remarks: String?): ApiResult<Unit> = safeApiCall {
        api.decideOffSite(attendanceId, AttendanceApprovalDto(decisionOf(approve), remarks?.trim()?.ifEmpty { null }))
        Unit
    }

    override suspend fun getCorrections(page: Int, pageSize: Int): ApiResult<CorrectionPage> = safeApiCall {
        val result = api.getPendingCorrections(page, pageSize)
        // A request names only its day's record; read each so the list can say whose day, and which.
        val days =
            coroutineScope {
                result.content.map { request ->
                    async { request.attendanceId?.let { id -> (safeApiCall { api.getAttendance(id) } as? ApiResult.Success)?.data } }
                }.awaitAll()
            }
        CorrectionPage(
            result.content.zip(days) { request, day -> request.toDomain(day?.toDomain()) },
            isLast = result.isLast,
            totalCount = result.totalElements
        )
    }

    override suspend fun decideCorrection(id: Long, approve: Boolean, reason: String?): ApiResult<Unit> = safeApiCall {
        api.decideCorrection(id, RegularizationActionDto(decisionOf(approve), reason?.trim()?.ifEmpty { null }.takeIf { !approve }))
        Unit
    }

    override suspend fun getProjectDay(projectId: Long, date: LocalDate, page: Int, pageSize: Int): ApiResult<AttendancePage> =
        safeApiCall {
            val result = api.getProjectAttendance(projectId, date.toString(), page, pageSize)
            AttendancePage(result.content.map { it.toDomain() }, isLast = result.isLast, totalCount = result.totalElements)
        }

    companion object {
        /** The backend's names for the photo part of each call. */
        private const val CHECK_IN_PHOTO_PART = "photoUrl"
        private const val CLOCK_EVENT_PHOTO_PART = "photo"
    }
}

private fun decisionOf(approve: Boolean) = if (approve) Decision.Approved.apiValue else Decision.Rejected.apiValue

/** The JSON `data` part. Sent as plain text: the backend reads it as a form field and parses it itself. */
private inline fun <reified T> jsonPart(value: T) = NetworkJson.encodeToString(value).toRequestBody("text/plain".toMediaType())

private fun photoPart(punch: Punch, name: String): MultipartBody.Part? =
    punch.photo?.let { MultipartBody.Part.createFormData(name, it.name, it.asRequestBody("image/jpeg".toMediaType())) }

private fun Punch.toCheckIn() = CheckInRequestDto(
    employeeId = employeeId,
    projectId = projectId,
    eventTimestamp = time.toWire(),
    latitude = location?.latitude,
    longitude = location?.longitude,
    gpsAccuracy = location?.accuracyMeters,
    altitude = location?.altitude,
    devicePlatform = DEVICE_PLATFORM,
    remarks = remarks?.trim()?.ifEmpty { null },
    geofenceExceptionReason = offSiteReason?.trim()?.ifEmpty { null }
)

private fun Punch.toClockEvent(attendanceId: Long) = ClockEventRequestDto(
    attendanceId = attendanceId,
    eventType = type.apiValue,
    eventTimestamp = time.toWire(),
    latitude = location?.latitude,
    longitude = location?.longitude,
    gpsAccuracy = location?.accuracyMeters,
    altitude = location?.altitude,
    devicePlatform = DEVICE_PLATFORM,
    remarks = remarks?.trim()?.ifEmpty { null },
    geofenceExceptionReason = offSiteReason?.trim()?.ifEmpty { null }
)

private const val DEVICE_PLATFORM = "ANDROID"

/** Site-local wall-clock time without an offset, to the second: the only form the backend accepts. */
private fun LocalDateTime.toWire(): String = truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

private fun LocalTime.toWire(): String = truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_LOCAL_TIME)

/**
 * The backend's 422 for a punch away from the site without a reason, as a [PunchOutcome.ReasonNeeded];
 * null for any other failure. Reads a copy of the body, so the usual error mapping can still read it.
 */
private fun HttpException.offSiteOrNull(): PunchOutcome.ReasonNeeded? {
    if (code() != 422) return null
    val body =
        response()?.errorBody()?.source()?.let { source ->
            source.request(Long.MAX_VALUE)
            source.buffer.clone().readUtf8()
        } ?: return null
    val problem = runCatching { NetworkJson.decodeFromString<OffSiteProblemDto>(body) }.getOrNull() ?: return null
    if (problem.title != OFF_SITE_TITLE) return null
    return PunchOutcome.ReasonNeeded(problem.distanceMeters, problem.geofenceRadiusMeters)
}

/** The title the backend gives that 422; nothing else marks it apart from other validation failures. */
private const val OFF_SITE_TITLE = "Geofence Exception Reason Required"

// Lenient like the other mappers: a value the app doesn't recognise is left out rather than failing the screen.

internal fun AttendanceDto.toDomain() = AttendanceDay(
    id = id,
    employeeId = employeeId,
    employeeName = employeeName.orBlankNull() ?: "#${employeeId ?: id}",
    date = attendanceDate.toLocalDateOrNull(),
    projectId = projectId,
    projectName = projectName.orBlankNull(),
    status = AttendanceStatus.entries.firstOrNull { it.apiValue == status },
    events = clockEvents.orEmpty().mapNotNull { it.toDomain() }.sortedBy { it.time ?: LocalDateTime.MAX },
    workMinutes = totalWorkMinutes?.takeIf { it >= 0 },
    breakMinutes = breakDurationMinutes?.takeIf { it >= 0 },
    late = isLateArrival == true,
    leftEarly = isEarlyCheckout == true,
    // The flag stays set once the day is decided, and an on-site day reads PENDING too: it takes both.
    offSiteDecision = Decision.entries.firstOrNull { it.apiValue == approvalStatus }.takeIf { requiresGeofenceApproval == true }
)

private fun ClockEventDto.toDomain(): ClockEvent? {
    val type = ClockEventType.entries.firstOrNull { it.apiValue == eventType } ?: return null
    return ClockEvent(
        type = type,
        time = eventTimestamp.toLocalDateTimeOrNull(),
        withinSite = isWithinGeofence,
        distanceMeters = distanceFromProject?.takeIf { it.isFinite() && it >= 0 },
        offSiteReason = geofenceExceptionReason.orBlankNull(),
        recordedBy = recordedByName.orBlankNull(),
        corrected = isRegularized == true
    )
}

internal fun AttendanceSettingsDto.toDomain() = AttendanceRules(
    photoOnCheckIn = photoRequiredOnCheckIn == true,
    photoOnCheckOut = photoRequiredOnCheckOut == true,
    locationRequired = geolocationRequired == true,
    siteRadiusMeters = geofenceRadiusMeters?.takeIf { it > 0 },
    // One cycle is a check-in and a check-out; a second allows the lunch break between them.
    breaksAllowed = (checkInOutCycles ?: 1) >= 2,
    selfCorrectionAllowed = allowSelfRegularization != false
)

private fun TeamMemberDto.toDomain() = TeamMember(
    id = id,
    name = employeeName.orBlankNull() ?: emailAddress.orBlankNull() ?: "#$id",
    designation = designation.orBlankNull()
)

private fun CalendarDayDto.toDomain(): CalendarDay? {
    val day = date.toLocalDateOrNull() ?: return null
    return CalendarDay(
        date = day,
        state = DayState.entries.firstOrNull { it.apiValue == state },
        actionable = actionable,
        projectId = projectId,
        projectName = projectName.orBlankNull(),
        leaveType = leaveType.orBlankNull(),
        correctionStatus = Decision.entries.firstOrNull { it.apiValue == regularizationStatus },
        rejectionReason = rejectionReason.orBlankNull()
    )
}

private fun AttendanceSummaryDto.toDomain() = MonthSummary(
    workingDays = totalWorkingDays,
    presentDays = presentDays,
    absentDays = absentDays,
    halfDays = halfDays,
    lateDays = lateDays,
    leaveDays = leaveDays,
    attendancePercent = attendancePercentage?.takeIf { it.isFinite() }?.coerceIn(0.0, 100.0),
    hoursWorked = totalHoursWorked?.takeIf { it.isFinite() && it >= 0 },
    overtimeHours = totalOvertimeHours?.takeIf { it.isFinite() && it >= 0 }
)

private fun RegularizationDto.toDomain(day: AttendanceDay?) = Correction(
    id = id,
    requestedBy = requestedBy.orBlankNull(),
    requestedAt = requestedAt.toLocalDateTimeOrNull(),
    reason = reason.orBlankNull(),
    missing = missingEvents.orEmpty().mapNotNull { name -> ClockEventType.entries.firstOrNull { it.apiValue == name } },
    day = day
)

private fun String?.orBlankNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private fun String?.toLocalDateOrNull(): LocalDate? = orBlankNull()?.let {
    try {
        if ('T' in it) LocalDateTime.parse(it).toLocalDate() else LocalDate.parse(it)
    } catch (e: DateTimeParseException) {
        null
    }
}

private fun String?.toLocalDateTimeOrNull(): LocalDateTime? = orBlankNull()?.let {
    try {
        LocalDateTime.parse(it)
    } catch (e: DateTimeParseException) {
        null
    }
}
