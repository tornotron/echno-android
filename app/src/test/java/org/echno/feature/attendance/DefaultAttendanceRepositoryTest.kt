package org.echno.feature.attendance

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.feature.attendance.data.AttendanceApi
import org.echno.feature.attendance.data.DefaultAttendanceRepository
import org.echno.feature.attendance.domain.AttendanceRules
import org.echno.feature.attendance.domain.AttendanceStatus
import org.echno.feature.attendance.domain.ClockEventType
import org.echno.feature.attendance.domain.CorrectionRequest
import org.echno.feature.attendance.domain.DayState
import org.echno.feature.attendance.domain.Decision
import org.echno.feature.attendance.domain.DeviceLocation
import org.echno.feature.attendance.domain.Punch
import org.echno.feature.attendance.domain.PunchOutcome
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

class DefaultAttendanceRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private lateinit var repository: DefaultAttendanceRepository

    private val nine = LocalDateTime.of(2026, 12, 23, 9, 2, 41)
    private val here = DeviceLocation(10.217, 76.4195, 8.5, 12.0)

    @Before
    fun setUp() {
        server.start()
        val api =
            Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(NetworkJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create<AttendanceApi>()
        repository = DefaultAttendanceRepository(api)
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun punch(type: ClockEventType, attendanceId: Long? = null, photo: File? = null, reason: String? = null) = Punch(
        type = type,
        employeeId = 42,
        projectId = 7,
        attendanceId = attendanceId,
        time = nine,
        location = here,
        photo = photo,
        remarks = " On time ",
        offSiteReason = reason
    )

    @Test
    fun `a check-in sends its details as the data part and the photo as photoUrl`() = runTest {
        server.enqueue(json(DAY))
        val photo = folder.newFile("site.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        val outcome = (repository.punch(punch(ClockEventType.CheckIn, photo = photo)) as ApiResult.Success).data

        val request = server.takeRequest()
        assertEquals("/api/v1/attendance/check-in", request.target)
        val body = request.body!!.utf8()
        assertTrue(body.contains("name=\"data\""))
        // The site's wall-clock time to the second, with no offset; trimmed remarks; the platform.
        assertTrue(body.contains("\"eventTimestamp\":\"2026-12-23T09:02:41\""))
        assertTrue(body.contains("\"latitude\":10.217"))
        assertTrue(body.contains("\"gpsAccuracy\":8.5"))
        assertTrue(body.contains("\"remarks\":\"On time\""))
        assertTrue(body.contains("\"devicePlatform\":\"ANDROID\""))
        assertFalse(body.contains("geofenceExceptionReason"))
        assertTrue(body.contains("name=\"photoUrl\"; filename=\"site.jpg\""))
        assertTrue(body.contains("Content-Type: image/jpeg"))
        val day = (outcome as PunchOutcome.Recorded).day
        assertEquals(5L, day.id)
        assertEquals(AttendanceStatus.PendingRegularization, day.status)
        assertEquals(listOf(ClockEventType.CheckIn), day.events.map { it.type })
        assertEquals(LocalDateTime.of(2026, 12, 23, 9, 2), day.timeOf(ClockEventType.CheckIn))
    }

    @Test
    fun `a later punch goes to the open day, its photo as photo`() = runTest {
        server.enqueue(json(DAY))
        val photo = folder.newFile("out.jpg")

        repository.punch(punch(ClockEventType.CheckOut, attendanceId = 5, photo = photo, reason = "Client office"))

        val request = server.takeRequest()
        assertEquals("/api/v1/attendance/clock-event", request.target)
        val body = request.body!!.utf8()
        assertTrue(body.contains("\"attendanceId\":5"))
        assertTrue(body.contains("\"eventType\":\"EVENING_CLOCK_OUT\""))
        assertTrue(body.contains("\"geofenceExceptionReason\":\"Client office\""))
        assertTrue(body.contains("name=\"photo\"; filename=\"out.jpg\""))
    }

    @Test
    fun `away from the site without a reason, the backend asks for one`() = runTest {
        server.enqueue(
            problem(
                422,
                """{"title":"Geofence Exception Reason Required","detail":"Outside the site",
                |"distanceMeters":742.5,"geofenceRadiusMeters":200}
                """.trimMargin()
            )
        )

        val outcome = (repository.punch(punch(ClockEventType.CheckIn)) as ApiResult.Success).data

        assertEquals(PunchOutcome.ReasonNeeded(distanceMeters = 742.5, radiusMeters = 200), outcome)
    }

    @Test
    fun `any other refusal keeps the backend's words`() = runTest {
        server.enqueue(problem(422, """{"title":"Validation Failed","detail":"A photo is required to check in for this project"}"""))

        val error = (repository.punch(punch(ClockEventType.CheckIn)) as ApiResult.Failure).error

        assertEquals(AppError.Validation("A photo is required to check in for this project"), error)
    }

    @Test
    fun `reads one day of an employee's attendance`() = runTest {
        server.enqueue(json("""{"content":[$DAY],"totalElements":1,"last":true}"""))

        val days = (repository.getDays(42, LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 23)) as ApiResult.Success).data

        assertEquals(
            "/api/v1/attendance/employee/42?startDate=2026-12-23&endDate=2026-12-23&pageNo=0&pageSize=20",
            server.takeRequest().target
        )
        assertEquals(1, days.size)
        assertEquals("Riverside Housing", days.first().projectName)
        assertEquals(true, days.first().events.first().withinSite)
    }

    @Test
    fun `an off-site day follows its decision, though the flag stays set, and an on-site day has none`() = runTest {
        val offSite = DAY.replace("\"requiresGeofenceApproval\":false", "\"requiresGeofenceApproval\":true")
        val approved = offSite.replace("\"approvalStatus\":\"PENDING\"", "\"approvalStatus\":\"APPROVED\"")
        val rejected = offSite.replace("\"approvalStatus\":\"PENDING\"", "\"approvalStatus\":\"REJECTED\"")
        server.enqueue(json("""{"content":[$DAY,$offSite,$approved,$rejected],"totalElements":4,"last":true}"""))

        val days = (repository.getDays(42, LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 23)) as ApiResult.Success).data

        assertEquals(listOf(null, Decision.Pending, Decision.Approved, Decision.Rejected), days.map { it.offSiteDecision })
    }

    @Test
    fun `a second cycle allows a break, and a role that can't read the rules gets the open ones`() = runTest {
        server.enqueue(
            json("""{"checkInOutCycles":2,"photoRequiredOnCheckIn":true,"geolocationRequired":true,"geofenceRadiusMeters":200}""")
        )
        server.enqueue(problem(403, """{"title":"Forbidden","detail":"No"}"""))

        val rules = (repository.getRules(7) as ApiResult.Success).data
        val unknown = (repository.getRules(8) as ApiResult.Success).data

        assertEquals(
            AttendanceRules(
                photoOnCheckIn = true,
                photoOnCheckOut = false,
                locationRequired = true,
                siteRadiusMeters = 200,
                breaksAllowed = true,
                selfCorrectionAllowed = true
            ),
            rules
        )
        assertEquals(AttendanceRules.Unknown, unknown)
    }

    @Test
    fun `a correction request names the day and the times worked`() = runTest {
        server.enqueue(json("""{"id":9,"status":"PENDING"}"""))

        repository.requestCorrection(
            CorrectionRequest(42, 7, LocalDate.of(2026, 12, 19), LocalTime.of(9, 0), LocalTime.of(18, 30), " Forgot to check in ")
        )

        val request = server.takeRequest()
        assertEquals("/api/v1/attendance-regularizations/request-by-date", request.target)
        assertEquals(
            """{"employeeId":42,"projectId":7,"attendanceDate":"2026-12-19","reason":"Forgot to check in",
            |"clockInTime":"09:00:00","clockOutTime":"18:30:00"}
            """.trimMargin().replace("\n", ""),
            request.body!!.utf8()
        )
    }

    @Test
    fun `reads the month's calendar, leaving out days it can't place`() = runTest {
        server.enqueue(
            json(
                """[{"date":"2026-12-01","state":"COMPLETE","actionable":false},
                |{"date":"2026-12-02","state":"MISSING","actionable":true,"regularizationStatus":"REJECTED","rejectionReason":"No proof"},
                |{"date":"bad","state":"COMPLETE"}]
                """.trimMargin()
            )
        )

        val days = (repository.getCalendar(42, 2026, 12) as ApiResult.Success).data

        assertEquals("/api/v1/attendance-regularizations/calendar?employeeId=42&year=2026&month=12", server.takeRequest().target)
        assertEquals(listOf(DayState.Complete, DayState.Missing), days.map { it.state })
        assertTrue(days[1].actionable)
        assertEquals("No proof", days[1].rejectionReason)
    }

    @Test
    fun `a rejected correction carries its reason, and an approved one none`() = runTest {
        repeat(2) { server.enqueue(json("""{"id":9}""")) }

        repository.decideCorrection(9, approve = false, reason = " No proof ")
        repository.decideCorrection(9, approve = true, reason = "ignored")

        assertEquals("""{"status":"REJECTED","rejectionReason":"No proof"}""", server.takeRequest().body!!.utf8())
        assertEquals("""{"status":"APPROVED"}""", server.takeRequest().body!!.utf8())
    }

    private fun json(body: String) = MockResponse.Builder().addHeader("Content-Type", "application/json").body(body).build()

    private fun problem(code: Int, body: String) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/problem+json").body(body).build()

    private companion object {
        const val DAY =
            """{"id":5,"employeeId":42,"employeeName":"Asha Menon","attendanceDate":"2026-12-23","projectId":7,
            "projectName":"Riverside Housing",
            "status":"PENDING_REGULARIZATION","clockEvents":[{"id":1,"eventType":"MORNING_CLOCK_IN","eventTimestamp":"2026-12-23T09:02:00",
            "isWithinGeofence":true,"distanceFromProject":12.0}],"approvalStatus":"PENDING","requiresGeofenceApproval":false}"""
    }
}
