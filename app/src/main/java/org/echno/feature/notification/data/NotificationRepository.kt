package org.echno.feature.notification.data

import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import javax.inject.Inject
import org.echno.core.network.ApiResult
import org.echno.core.network.safeApiCall
import org.echno.feature.notification.data.dto.NotificationDto
import org.echno.feature.notification.domain.Notification
import org.echno.feature.notification.domain.NotificationKind
import org.echno.feature.notification.domain.NotificationPage
import org.echno.feature.notification.domain.NotificationSubject

interface NotificationRepository {
    /** One page of the user's notifications, newest first, or only the unread ones. [page] is zero-based. */
    suspend fun getNotifications(page: Int, pageSize: Int, unreadOnly: Boolean): ApiResult<NotificationPage>

    suspend fun getUnreadCount(): ApiResult<Long>

    suspend fun markAsRead(id: Long): ApiResult<Unit>

    /** Marks every unread notification read; answers how many there were. */
    suspend fun markAllAsRead(): ApiResult<Int>
}

class DefaultNotificationRepository @Inject constructor(private val api: NotificationApi) : NotificationRepository {
    override suspend fun getNotifications(page: Int, pageSize: Int, unreadOnly: Boolean): ApiResult<NotificationPage> = safeApiCall {
        val result =
            if (unreadOnly) {
                api.getUnreadNotifications(pageNo = page, pageSize = pageSize)
            } else {
                api.getNotifications(pageNo = page, pageSize = pageSize)
            }
        NotificationPage(result.content.map { it.toDomain() }, isLast = result.last, totalCount = result.totalElements)
    }

    override suspend fun getUnreadCount(): ApiResult<Long> = safeApiCall { api.getUnreadCount().count.coerceAtLeast(0) }

    override suspend fun markAsRead(id: Long): ApiResult<Unit> = safeApiCall {
        api.markAsRead(id)
        Unit
    }

    override suspend fun markAllAsRead(): ApiResult<Int> = safeApiCall { api.markAllAsRead().markedAsRead.coerceAtLeast(0) }
}

/** Lenient like the other mappers: a value the app doesn't recognise is left out rather than failing the inbox. */
internal fun NotificationDto.toDomain() = Notification(
    id = id,
    kind = NotificationKind.entries.firstOrNull { it.apiValue.equals(notificationType?.trim(), ignoreCase = true) },
    title = title.orBlankNull(),
    message = message.orBlankNull(),
    subject = entityType.orBlankNull()?.let { NotificationSubject(it, entityId) },
    // A notification that doesn't say is treated as read, so it never holds the badge up.
    isRead = isRead != false,
    createdAt = createdAt.toLocalDateTimeOrNull()
)

private fun String?.orBlankNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private fun String?.toLocalDateTimeOrNull(): LocalDateTime? = this?.let {
    try {
        LocalDateTime.parse(it)
    } catch (e: DateTimeParseException) {
        null
    }
}
