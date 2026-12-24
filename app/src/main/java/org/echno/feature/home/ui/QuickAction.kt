package org.echno.feature.home.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.echno.R

/**
 * The shortcuts on the dashboard, in the order the grid shows them. Most of their workflows aren't built in
 * the app yet: navigation opens a "Coming soon" page for each, except [ViewReports] (the Reports place of
 * the Menu), [ManageWorkforce] (People), [MarkAttendance] (Mark Attendance) and [MoreActions] (the Menu itself). When a workflow lands,
 * navigation sends its action there.
 */
enum class QuickAction(@param:StringRes val titleRes: Int, @param:DrawableRes val iconRes: Int) {
    MarkAttendance(R.string.home_action_attendance, R.drawable.ic_scan),
    CreateInspection(R.string.home_action_inspection, R.drawable.ic_inspections),
    LogSafetyObservation(R.string.home_action_observation, R.drawable.ic_hard_hat),
    RaiseIssue(R.string.home_action_issue, R.drawable.ic_issue),
    MaterialRequisition(R.string.home_action_requisition, R.drawable.ic_materials),
    RecordGrn(R.string.home_action_grn, R.drawable.ic_materials),
    ManageWorkforce(R.string.home_action_workforce, R.drawable.ic_account),
    RequestLeave(R.string.home_action_leave, R.drawable.ic_calendar),
    ViewReports(R.string.home_action_reports, R.drawable.ic_reports),
    MoreActions(R.string.home_action_more, R.drawable.ic_grid)
}

/**
 * Where the dashboard leads. Home doesn't know the other features: navigation hands these in and decides
 * what each one opens (a section, a project, a "Coming soon" page).
 */
data class HomeNavigation(
    val onOpenNotifications: () -> Unit,
    val onOpenProjects: () -> Unit,
    val onOpenProject: (Long) -> Unit,
    /** The reports behind "View Report". */
    val onOpenReports: () -> Unit,
    /** The approvals waiting on the user: the Attention card's "View All" and its leave and attendance rows. */
    val onOpenApprovals: () -> Unit,
    /** The asset register, where the expiring documents are. */
    val onOpenAssets: () -> Unit,
    val onQuickAction: (QuickAction) -> Unit
) {
    companion object {
        /** For previews and tests. */
        val None = HomeNavigation({}, {}, {}, {}, {}, {}, {})
    }
}
