package org.echno.feature.notification.domain

import java.time.LocalDateTime

/**
 * What raised a notification: the backend's `NotificationType`, as [apiValue]. A type the app doesn't
 * know yet is read as no kind at all, and the notification still shows with its own title.
 */
enum class NotificationKind(val apiValue: String, val category: NotificationCategory) {
    LeaveSubmitted("LEAVE_REQUEST_SUBMITTED", NotificationCategory.Leave),
    LeavePendingApproval("LEAVE_PENDING_APPROVAL", NotificationCategory.Leave),
    LeaveApproved("LEAVE_APPROVED", NotificationCategory.Leave),
    LeaveRejected("LEAVE_REJECTED", NotificationCategory.Leave),
    LeaveCancelled("LEAVE_CANCELLED", NotificationCategory.Leave),
    LeaveBalanceLow("LEAVE_BALANCE_LOW", NotificationCategory.Leave),
    LeaveReminder("LEAVE_REMINDER", NotificationCategory.Leave),
    ApprovalDelegated("APPROVAL_DELEGATED", NotificationCategory.Approvals),
    MaterialLowStock("MATERIAL_LOW_STOCK", NotificationCategory.Materials),
    DocumentReversalApproved("DOCUMENT_REVERSAL_APPROVED", NotificationCategory.Documents),
    DocumentReversalRejected("DOCUMENT_REVERSAL_REJECTED", NotificationCategory.Documents)
}

/** The part of the app a notification belongs to, shown beside its time. */
enum class NotificationCategory { Leave, Approvals, Materials, Documents }

/**
 * The record a notification is about, as the backend names it: [type] "LEAVE_REQUEST", "MATERIAL",
 * and its [id]. Kept for opening it from the notification once the app has a screen for it.
 */
data class NotificationSubject(val type: String, val id: Long?)

/**
 * One notification in the user's inbox. [title] is null when the backend sent none, and the screen
 * names it by its [kind]. [createdAt] is the server's local time, null when missing or unreadable.
 */
data class Notification(
    val id: Long,
    val kind: NotificationKind?,
    val title: String?,
    val message: String?,
    val subject: NotificationSubject?,
    val isRead: Boolean,
    val createdAt: LocalDateTime?
)

/** One page of notifications, newest first. */
data class NotificationPage(val notifications: List<Notification>, val isLast: Boolean, val totalCount: Long)
