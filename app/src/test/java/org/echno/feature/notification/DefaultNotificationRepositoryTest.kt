package org.echno.feature.notification

import java.time.LocalDateTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.feature.notification.data.DefaultNotificationRepository
import org.echno.feature.notification.data.NotificationApi
import org.echno.feature.notification.domain.Notification
import org.echno.feature.notification.domain.NotificationKind
import org.echno.feature.notification.domain.NotificationSubject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

class DefaultNotificationRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repository: DefaultNotificationRepository

    @Before
    fun setUp() {
        server.start()
        val api =
            Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(NetworkJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create<NotificationApi>()
        repository = DefaultNotificationRepository(api)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `reads a page of the inbox`() = runTest {
        server.enqueue(
            json(
                """{"content":[{"id":7710,"recipientId":5,"notificationType":"LEAVE_PENDING_APPROVAL",
                |"title":" Leave request pending your approval ","message":"Ravi Kumar has requested 2.5 days of Casual Leave",
                |"entityType":"LEAVE_REQUEST","entityId":241,"actionUrl":"/leave-requests/241","isRead":false,"readAt":null,
                |"createdAt":"2026-12-14T09:16:00"},
                |{"id":7711,"notificationType":"SOMETHING_NEW","title":" ","message":"","isRead":true,"createdAt":"yesterday"},
                |{"id":7712}],
                |"totalElements":45,"totalPages":3,"number":0,"size":20,"first":true,"last":false}
                """.trimMargin()
            )
        )

        val page = (repository.getNotifications(page = 0, pageSize = 20, unreadOnly = false) as ApiResult.Success).data

        assertEquals("/api/v1/notifications?pageNo=0&pageSize=20", server.takeRequest().target)
        assertFalse(page.isLast)
        assertEquals(45L, page.totalCount)
        assertEquals(
            listOf(
                Notification(
                    id = 7710,
                    kind = NotificationKind.LeavePendingApproval,
                    title = "Leave request pending your approval",
                    message = "Ravi Kumar has requested 2.5 days of Casual Leave",
                    subject = NotificationSubject("LEAVE_REQUEST", 241),
                    isRead = false,
                    createdAt = LocalDateTime.of(2026, 12, 14, 9, 16)
                ),
                // Unknown or unreadable values are left out, not a failed inbox.
                Notification(7711, kind = null, title = null, message = null, subject = null, isRead = true, createdAt = null),
                // One that doesn't say whether it was read never holds the badge up.
                Notification(7712, kind = null, title = null, message = null, subject = null, isRead = true, createdAt = null)
            ),
            page.notifications
        )
    }

    @Test
    fun `the unread ones come from their own listing`() = runTest {
        server.enqueue(json("""{"content":[],"totalElements":0,"totalPages":0,"number":2,"size":20,"first":false,"last":true}"""))

        val page = (repository.getNotifications(page = 2, pageSize = 20, unreadOnly = true) as ApiResult.Success).data

        assertEquals("/api/v1/notifications/unread?pageNo=2&pageSize=20", server.takeRequest().target)
        assertTrue(page.isLast)
        assertTrue(page.notifications.isEmpty())
    }

    @Test
    fun `counts the unread`() = runTest {
        server.enqueue(json("""{"count":3}"""))

        assertEquals(ApiResult.Success(3L), repository.getUnreadCount())
        assertEquals("/api/v1/notifications/unread-count", server.takeRequest().target)
    }

    @Test
    fun `marks one read, then all of them`() = runTest {
        server.enqueue(json("""{"message":"Notification marked as read"}"""))
        server.enqueue(json("""{"markedAsRead":4}"""))

        assertEquals(ApiResult.Success(Unit), repository.markAsRead(7710))
        val one = server.takeRequest()
        assertEquals("PATCH", one.method)
        assertEquals("/api/v1/notifications/7710/read", one.target)

        assertEquals(ApiResult.Success(4), repository.markAllAsRead())
        val all = server.takeRequest()
        assertEquals("POST", all.method)
        assertEquals("/api/v1/notifications/mark-all-read", all.target)
    }

    @Test
    fun `no employee record here is told apart from a failure`() = runTest {
        server.enqueue(MockResponse.Builder().code(403).build())

        val result = repository.getNotifications(page = 0, pageSize = 20, unreadOnly = false)

        assertTrue((result as ApiResult.Failure).error is AppError.Forbidden)
    }

    private fun json(body: String) = MockResponse.Builder().addHeader("Content-Type", "application/json").body(body).build()
}
