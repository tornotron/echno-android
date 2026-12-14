package org.echno.feature.notification.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.echno.R
import org.echno.core.designsystem.component.TagTone
import org.echno.feature.notification.domain.NotificationCategory
import org.echno.feature.notification.domain.NotificationKind

/** The heading a notification is listed under. */
enum class DayGroup { Today, Yesterday, Earlier }

/** When a notification came, said the way it reads best: "Just now", "5 min ago", "Yesterday, 9:16 AM". */
sealed interface TimeAgo {
    data object JustNow : TimeAgo

    data class Minutes(val minutes: Int) : TimeAgo

    data class Hours(val hours: Int) : TimeAgo

    data class Yesterday(val at: LocalDateTime) : TimeAgo

    data class OnDate(val at: LocalDateTime) : TimeAgo
}

/**
 * The backend sends times without a zone, in its own local time; they are read as the device's. One
 * that seems to be in the future (the clocks differ) is today, just now.
 */
fun dayGroup(createdAt: LocalDateTime?, now: LocalDateTime): DayGroup {
    val day = createdAt?.toLocalDate() ?: return DayGroup.Earlier
    val today = now.toLocalDate()
    return when {
        !day.isBefore(today) -> DayGroup.Today
        day == today.minusDays(1) -> DayGroup.Yesterday
        else -> DayGroup.Earlier
    }
}

fun timeAgo(createdAt: LocalDateTime?, now: LocalDateTime): TimeAgo? {
    if (createdAt == null) return null
    val minutes = Duration.between(createdAt, now).toMinutes()
    return when (dayGroup(createdAt, now)) {
        DayGroup.Today ->
            when {
                minutes < 1 -> TimeAgo.JustNow
                minutes < 60 -> TimeAgo.Minutes(minutes.toInt())
                else -> TimeAgo.Hours((minutes / 60).toInt())
            }
        // Within the hour still reads as minutes, even across midnight.
        DayGroup.Yesterday -> if (minutes < 60) TimeAgo.Minutes(minutes.toInt()) else TimeAgo.Yesterday(createdAt)
        DayGroup.Earlier -> TimeAgo.OnDate(createdAt)
    }
}

@StringRes
fun DayGroup.labelRes(): Int = when (this) {
    DayGroup.Today -> R.string.notifications_group_today
    DayGroup.Yesterday -> R.string.notifications_group_yesterday
    DayGroup.Earlier -> R.string.notifications_group_earlier
}

@Composable
fun TimeAgo.label(now: LocalDateTime): String {
    val locale = LocalConfiguration.current.locales[0]
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    return when (this) {
        TimeAgo.JustNow -> stringResource(R.string.notifications_time_just_now)
        is TimeAgo.Minutes -> pluralStringResource(R.plurals.notifications_time_minutes, minutes, minutes)
        is TimeAgo.Hours -> pluralStringResource(R.plurals.notifications_time_hours, hours, hours)
        is TimeAgo.Yesterday -> stringResource(R.string.notifications_time_yesterday, at.format(time))
        is TimeAgo.OnDate -> {
            val datePattern = if (at.year == now.year) "d MMM" else "d MMM yyyy"
            stringResource(
                R.string.notifications_time_date,
                at.format(DateTimeFormatter.ofPattern(datePattern, locale)),
                at.format(time)
            )
        }
    }
}

@StringRes
fun NotificationCategory.labelRes(): Int = when (this) {
    NotificationCategory.Leave -> R.string.notifications_category_leave
    NotificationCategory.Approvals -> R.string.notifications_category_approvals
    NotificationCategory.Materials -> R.string.notifications_category_materials
    NotificationCategory.Documents -> R.string.notifications_category_documents
}

/** The name of a notification that came without a title. */
@StringRes
fun NotificationKind?.titleRes(): Int = when (this) {
    NotificationKind.LeaveSubmitted -> R.string.notifications_kind_leave_submitted
    NotificationKind.LeavePendingApproval -> R.string.notifications_kind_leave_pending
    NotificationKind.LeaveApproved -> R.string.notifications_kind_leave_approved
    NotificationKind.LeaveRejected -> R.string.notifications_kind_leave_rejected
    NotificationKind.LeaveCancelled -> R.string.notifications_kind_leave_cancelled
    NotificationKind.LeaveBalanceLow -> R.string.notifications_kind_leave_balance_low
    NotificationKind.LeaveReminder -> R.string.notifications_kind_leave_reminder
    NotificationKind.ApprovalDelegated -> R.string.notifications_kind_approval_delegated
    NotificationKind.MaterialLowStock -> R.string.notifications_kind_low_stock
    NotificationKind.DocumentReversalApproved -> R.string.notifications_kind_reversal_approved
    NotificationKind.DocumentReversalRejected -> R.string.notifications_kind_reversal_rejected
    null -> R.string.notifications_untitled
}

@DrawableRes
fun NotificationKind?.iconRes(): Int = when (this) {
    NotificationKind.LeavePendingApproval, NotificationKind.ApprovalDelegated -> R.drawable.ic_approvals
    NotificationKind.MaterialLowStock -> R.drawable.ic_materials
    NotificationKind.DocumentReversalApproved, NotificationKind.DocumentReversalRejected -> R.drawable.ic_documents
    null -> R.drawable.ic_notifications
    else -> R.drawable.ic_calendar
}

/** Good news green, bad news red, something to act on amber, the rest blue; grey when it's unknown or moot. */
fun NotificationKind?.tone(): TagTone = when (this) {
    NotificationKind.LeaveApproved, NotificationKind.DocumentReversalApproved -> TagTone.Success
    NotificationKind.LeaveRejected, NotificationKind.DocumentReversalRejected -> TagTone.Danger
    NotificationKind.LeavePendingApproval, NotificationKind.LeaveBalanceLow, NotificationKind.MaterialLowStock -> TagTone.Warning
    NotificationKind.LeaveSubmitted, NotificationKind.LeaveReminder, NotificationKind.ApprovalDelegated -> TagTone.Info
    NotificationKind.LeaveCancelled, null -> TagTone.Neutral
}
