package org.echno.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import org.echno.feature.attendance.ui.mark.AttendanceTab
import org.echno.feature.home.ui.QuickAction
import org.echno.feature.menu.ui.MenuFeature

// Each destination is a type. Arguments become constructor properties
// (e.g. `data class ProjectDetail(val id: Long) : NavKey`), so they are checked at compile time.
// @Serializable lets the back stack survive process death and rotation.

@Serializable
data object Splash : NavKey

/**
 * The signed-out home. [registeredUsername] is set right after registering, to welcome the user
 * and pre-fill the login page.
 */
@Serializable
data class Welcome(val registeredUsername: String? = null) : NavKey

/** The registration form, opened from Welcome. */
@Serializable
data object Register : NavKey

/** Signed in, but no organization chosen yet. */
@Serializable
data object OrganizationPicker : NavKey

/** Enter an invitation code to join an organization, opened from the picker when you're in none. */
@Serializable
data object JoinOrganization : NavKey

// The main sections, one per item in the navigation bar (TopLevelDestination).

/** The portfolio dashboard: the first screen once signed in and working in an organization. */
@Serializable
data object Home : NavKey

/** The organization's projects. */
@Serializable
data object ProjectList : NavKey

/** Scanning on site, the raised button in the middle of the navigation bar. */
@Serializable
data object Scan : NavKey

/** The People dashboard: today's figures, leave and the way into each part of People. */
@Serializable
data object People : NavKey

/** Everything else, and the account: the profile, switching organization, signing out. */
@Serializable
data object Menu : NavKey

/** One project's details, opened by tapping it in the list. */
@Serializable
data class ProjectDetail(val projectId: Long) : NavKey

/** The signed-in user's profile, opened from the Account menu. */
@Serializable
data object Profile : NavKey

/** A place in the Menu that isn't built yet: a "Coming soon" page for [feature], opened from its row. */
@Serializable
data class ComingSoon(val feature: MenuFeature) : NavKey

/** A Home quick action whose workflow isn't built yet: a "Coming soon" page for [action], opened from its tile. */
@Serializable
data class QuickActionComingSoon(val action: QuickAction) : NavKey

/** The user's notifications (leave, approvals, low stock and the like), opened from Home's bell. */
@Serializable
data object NotificationList : NavKey

// The parts of People, opened from its dashboard.

/** The organization's employees, searchable and filtered by status. */
@Serializable
data object EmployeeList : NavKey

/** One employee's page, opened from the employee list. */
@Serializable
data class EmployeeDetail(val employeeId: Long) : NavKey

/** Leave requests: everyone's, those waiting for the user, or their own. */
@Serializable
data object LeaveRequestList : NavKey

/** Inviting someone by email to join the organization, opened from Add Employee. */
@Serializable
data object InviteForm : NavKey

/** The invitations sent and where each stands, opened from the employee list and after sending one. */
@Serializable
data object InvitationList : NavKey

// Attendance, a part of People.

/** The Attendance section: today so far, marking and requesting, and the way to the month and approvals. */
@Serializable
data object AttendanceOverview : NavKey

/**
 * Mark Attendance, or Request Attendance with [tab]. [requestEpochDay] pre-fills the request's date (a day
 * from the month that needs correcting).
 */
@Serializable
data class MarkAttendance(val tab: AttendanceTab = AttendanceTab.Mark, val requestEpochDay: Long? = null) : NavKey

/** The user's month, day by day. */
@Serializable
data object MyAttendance : NavKey

/** Off-site days and correction requests waiting on the user. */
@Serializable
data object AttendanceApprovals : NavKey

/** Everyone's day at a project. */
@Serializable
data object TeamAttendance : NavKey

// Roles & Permissions, a part of People.

/** The organization's roles, and its people with the roles they hold. */
@Serializable
data object RoleList : NavKey

/** One role: what it allows and who holds it. */
@Serializable
data class RoleDetail(val roleId: String) : NavKey

/** The form for a role: a new one when [roleId] is null. */
@Serializable
data class RoleForm(val roleId: String? = null) : NavKey

/** One person's roles, opened from the list of people or from their employee page. */
@Serializable
data class UserAccess(val employeeId: Long) : NavKey
