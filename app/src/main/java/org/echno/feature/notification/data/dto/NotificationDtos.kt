package org.echno.feature.notification.data.dto

import kotlinx.serialization.Serializable

/**
 * `GET /api/v1/notifications` and `/unread`: the backend's `NotificationDto`, one item in the signed-in
 * user's inbox. Every field but the id may be missing. The recipient is always the caller and
 * [readAt] isn't shown, so both are skipped.
 *
 * [notificationType] is the backend's `NotificationType` name ("LEAVE_APPROVED"). [entityType] and
 * [entityId] name the record it is about ("LEAVE_REQUEST", 241), and [actionUrl] is the web app's path
 * to it ("/leave-requests/241"). [createdAt] is a Java `LocalDateTime` with no offset.
 */
@Serializable
data class NotificationDto(
    val id: Long,
    val notificationType: String? = null,
    val title: String? = null,
    val message: String? = null,
    val entityType: String? = null,
    val entityId: Long? = null,
    val actionUrl: String? = null,
    val isRead: Boolean? = null,
    val createdAt: String? = null
)

/** `GET /api/v1/notifications/unread-count`: `{"count": 3}`. */
@Serializable
data class UnreadCountDto(val count: Long = 0)

/** `POST /api/v1/notifications/mark-all-read`: how many were unread and are now read. */
@Serializable
data class MarkAllReadDto(val markedAsRead: Int = 0)
