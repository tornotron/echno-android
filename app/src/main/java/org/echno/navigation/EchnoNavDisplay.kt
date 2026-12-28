package org.echno.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import java.time.LocalDate
import org.echno.R
import org.echno.core.auth.SessionState
import org.echno.core.ui.AccountActions
import org.echno.core.ui.ComingSoonScreen
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.currentLayoutWidth
import org.echno.feature.attendance.ui.approvals.AttendanceApprovalsScreen
import org.echno.feature.attendance.ui.history.MyAttendanceScreen
import org.echno.feature.attendance.ui.mark.AttendanceTab
import org.echno.feature.attendance.ui.mark.MarkAttendanceScreen
import org.echno.feature.attendance.ui.overview.AttendanceNavigation
import org.echno.feature.attendance.ui.overview.AttendanceOverviewScreen
import org.echno.feature.attendance.ui.team.TeamAttendanceScreen
import org.echno.feature.auth.ui.register.RegisterScreen
import org.echno.feature.auth.ui.welcome.WelcomeNotice
import org.echno.feature.auth.ui.welcome.WelcomeScreen
import org.echno.feature.home.ui.HomeNavigation
import org.echno.feature.home.ui.HomeScreen
import org.echno.feature.home.ui.QuickAction
import org.echno.feature.invitation.ui.form.InviteFormScreen
import org.echno.feature.invitation.ui.list.InvitationListScreen
import org.echno.feature.menu.ui.MenuFeature
import org.echno.feature.menu.ui.MenuScreen
import org.echno.feature.notification.ui.NotificationListScreen
import org.echno.feature.organization.ui.OrganizationPickerScreen
import org.echno.feature.organization.ui.join.JoinOrganizationScreen
import org.echno.feature.people.ui.PeopleNavigation
import org.echno.feature.people.ui.PeopleScreen
import org.echno.feature.people.ui.PeopleSection
import org.echno.feature.people.ui.employees.EmployeeDetailScreen
import org.echno.feature.people.ui.employees.EmployeeListScreen
import org.echno.feature.people.ui.leave.LeaveRequestListScreen
import org.echno.feature.profile.ui.ProfileScreen
import org.echno.feature.project.ui.ProjectDetailScreen
import org.echno.feature.project.ui.ProjectListScreen
import org.echno.feature.roles.ui.detail.RoleDetailScreen
import org.echno.feature.roles.ui.form.RoleFormScreen
import org.echno.feature.roles.ui.list.RolesScreen
import org.echno.feature.roles.ui.user.UserAccessScreen
import org.echno.feature.splash.ui.SplashScreen

/**
 * App navigation host. The back stack is a plain list we own: push a route with
 * `backStack.add(route)`, go back with `backStack.removeLastOrNull()`.
 * [NavDisplay] shows the last entry and handles the system back gesture.
 *
 * The [sessionState] decides the bottom of the stack (the "root"): Welcome when signed out, the
 * organization picker when signed in without an organization, Home once one is chosen.
 * Screens push on top of it. When the session changes (sign-in, sign-out, an expired session), the
 * stack is replaced, so Back can never lead to a screen of the previous session.
 *
 * While a main section ([TopLevelDestination]) is in view, the navigation bar shows below it (a rail
 * beside it on wide windows). Choosing a section keeps Home at the bottom and puts the section on top
 * of it (see [showTopLevel]). A screen opened from a section (a project, the profile) covers the bar,
 * and Back returns to the section.
 */
@Composable
fun EchnoNavDisplay(
    sessionState: SessionState,
    canSwitchOrganization: Boolean,
    onSwitchOrganization: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backStack = rememberNavBackStack(Splash)
    // Saveable: survives rotation and process death together with the back stack.
    var splashFinished by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(splashFinished, sessionState) {
        if (!splashFinished) return@LaunchedEffect
        val root = rootFor(sessionState) ?: return@LaunchedEffect // still reading the stored session
        if (backStack.firstOrNull()?.javaClass != root.javaClass) {
            backStack.clear()
            backStack.add(root)
        }
    }

    // The account as the main sections offer it: with a way to the profile.
    val account = AccountActions(canSwitchOrganization, onSwitchOrganization, onSignOut, onOpenProfile = { backStack.add(Profile) })
    val currentSection = TopLevelDestination.of(backStack.lastOrNull())
    val wide = currentLayoutWidth() == LayoutWidth.Expanded
    val showRail = currentSection != null && wide
    val showBar = currentSection != null && !wide
    val onSelectSection: (TopLevelDestination) -> Unit = { backStack.showTopLevel(it) }

    // The same layout whether or not the bar or rail shows, so NavDisplay keeps its place in the tree.
    Row(modifier) {
        if (showRail) EchnoNavigationRail(currentSection, onSelectSection)
        Column(Modifier.weight(1f)) {
            NavDisplay(
                backStack = backStack,
                // The bar or rail already keeps clear of the system bar on its edge; screens needn't pad for it again.
                modifier =
                Modifier.weight(1f).then(
                    when {
                        showBar -> Modifier.consumeWindowInsets(WindowInsets.systemBars.only(WindowInsetsSides.Bottom))
                        showRail -> Modifier.consumeWindowInsets(WindowInsets.systemBars.only(WindowInsetsSides.Start))
                        else -> Modifier
                    }
                ),
                onBack = { backStack.removeLastOrNull() },
                entryDecorators =
                listOf(
                    // Keeps each screen's remembered UI state while it is on the stack.
                    rememberSaveableStateHolderNavEntryDecorator(),
                    // Gives each screen its own ViewModels, cleared when the screen is popped.
                    rememberViewModelStoreNavEntryDecorator()
                ),
                entryProvider =
                entryProvider {
                    // The splash stays up until both its minimum time has passed and the session is known;
                    // the LaunchedEffect above then replaces it, so Back never returns to it.
                    entry<Splash> { SplashScreen(onFinished = { splashFinished = true }) }
                    entry<Welcome> { route ->
                        val notice =
                            when {
                                route.registeredUsername != null -> WelcomeNotice.AccountCreated(route.registeredUsername)
                                (sessionState as? SessionState.SignedOut)?.sessionExpired == true -> WelcomeNotice.SessionExpired
                                else -> null
                            }
                        WelcomeScreen(notice = notice, onCreateAccount = { backStack.add(Register) })
                    }
                    entry<Register> {
                        RegisterScreen(
                            onBack = { backStack.removeLastOrNull() },
                            // Replace the stack so Back from Welcome can't reopen the finished form.
                            onRegistered = { username ->
                                backStack.clear()
                                backStack.add(Welcome(registeredUsername = username))
                            }
                        )
                    }
                    entry<OrganizationPicker> { OrganizationPickerScreen(onJoinOrganization = { backStack.add(JoinOrganization) }) }
                    // Once the code is redeemed the organization is selected, and the session change replaces the stack with Home.
                    entry<JoinOrganization> { JoinOrganizationScreen(onBack = { backStack.removeLastOrNull() }) }

                    // The main sections. Scan is a stand-in until its feature is built.
                    entry<Home> {
                        HomeScreen(
                            account = account,
                            navigation =
                            HomeNavigation(
                                onOpenNotifications = { backStack.add(NotificationList) },
                                onOpenProjects = { backStack.showTopLevel(TopLevelDestination.Projects) },
                                onOpenProject = { id -> backStack.add(ProjectDetail(id)) },
                                onOpenReports = { backStack.add(ComingSoon(MenuFeature.Reports)) },
                                onOpenApprovals = { backStack.add(ComingSoon(MenuFeature.Approvals)) },
                                onOpenAssets = { backStack.add(ComingSoon(MenuFeature.Assets)) },
                                onQuickAction = { action ->
                                    when (action) {
                                        QuickAction.MoreActions -> backStack.showTopLevel(TopLevelDestination.Menu)
                                        QuickAction.ViewReports -> backStack.add(ComingSoon(MenuFeature.Reports))
                                        QuickAction.ManageWorkforce -> backStack.showTopLevel(TopLevelDestination.People)
                                        QuickAction.MarkAttendance -> backStack.add(MarkAttendance())
                                        else -> backStack.add(QuickActionComingSoon(action))
                                    }
                                }
                            )
                        )
                    }
                    entry<ProjectList> {
                        ProjectListScreen(account = account, onOpenProject = { id -> backStack.add(ProjectDetail(id)) })
                    }
                    entry<Scan> {
                        ComingSoonScreen(stringResource(R.string.nav_scan), stringResource(R.string.scan_coming_soon), account)
                    }
                    entry<Menu> {
                        MenuScreen(
                            account = account,
                            onOpenProjects = { backStack.showTopLevel(TopLevelDestination.Projects) },
                            onOpenPeople = { backStack.showTopLevel(TopLevelDestination.People) },
                            onOpenFeature = { feature -> backStack.add(ComingSoon(feature)) }
                        )
                    }

                    entry<ProjectDetail> { route ->
                        ProjectDetailScreen(projectId = route.projectId, onBack = { backStack.removeLastOrNull() })
                    }
                    // Menu places not built yet. Replace with the feature's own route when it lands.
                    entry<ComingSoon> { route ->
                        val title = stringResource(route.feature.titleRes)
                        ComingSoonScreen(
                            title = title,
                            message = stringResource(R.string.menu_coming_soon_message, title),
                            account = null,
                            subtitle = stringResource(route.feature.descriptionRes),
                            onBack = { backStack.removeLastOrNull() }
                        )
                    }
                    // Home quick actions not built yet. Send the action to its workflow's route when it lands.
                    entry<QuickActionComingSoon> { route ->
                        val title = stringResource(route.action.titleRes)
                        ComingSoonScreen(
                            title = title,
                            message = stringResource(R.string.menu_coming_soon_message, title),
                            account = null,
                            onBack = { backStack.removeLastOrNull() }
                        )
                    }
                    entry<People> {
                        PeopleScreen(
                            account = account,
                            navigation =
                            PeopleNavigation(
                                onOpenSection = { section ->
                                    backStack.add(
                                        when (section) {
                                            PeopleSection.Employees -> EmployeeList
                                            PeopleSection.Leaves -> LeaveRequestList
                                            PeopleSection.Attendance -> AttendanceOverview
                                            PeopleSection.RolesPermissions -> RoleList
                                        }
                                    )
                                },
                                onAddEmployee = { backStack.add(InviteForm) }
                            )
                        )
                    }
                    entry<NotificationList> { NotificationListScreen(onBack = { backStack.removeLastOrNull() }) }
                    entry<EmployeeList> {
                        EmployeeListScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onOpenEmployee = { id -> backStack.add(EmployeeDetail(id)) },
                            onOpenInvitations = { backStack.add(InvitationList) }
                        )
                    }
                    entry<EmployeeDetail> { route ->
                        EmployeeDetailScreen(
                            employeeId = route.employeeId,
                            onBack = { backStack.removeLastOrNull() },
                            onManageRoles = { backStack.add(UserAccess(route.employeeId)) }
                        )
                    }
                    entry<LeaveRequestList> { LeaveRequestListScreen(onBack = { backStack.removeLastOrNull() }) }
                    entry<AttendanceOverview> {
                        AttendanceOverviewScreen(
                            navigation =
                            AttendanceNavigation(
                                onBack = { backStack.removeLastOrNull() },
                                onMark = { backStack.add(MarkAttendance()) },
                                onRequest = { backStack.add(MarkAttendance(tab = AttendanceTab.Request)) },
                                onOpenHistory = { backStack.add(MyAttendance) },
                                onOpenApprovals = { backStack.add(AttendanceApprovals) },
                                onOpenTeam = { backStack.add(TeamAttendance) }
                            )
                        )
                    }
                    entry<MarkAttendance> { route ->
                        MarkAttendanceScreen(
                            startTab = route.tab,
                            requestDate = route.requestEpochDay?.let { LocalDate.ofEpochDay(it) },
                            onBack = { backStack.removeLastOrNull() }
                        )
                    }
                    entry<MyAttendance> {
                        MyAttendanceScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onRequestCorrection = { date -> backStack.add(MarkAttendance(AttendanceTab.Request, date.toEpochDay())) }
                        )
                    }
                    entry<AttendanceApprovals> { AttendanceApprovalsScreen(onBack = { backStack.removeLastOrNull() }) }
                    entry<TeamAttendance> { TeamAttendanceScreen(onBack = { backStack.removeLastOrNull() }) }
                    entry<RoleList> {
                        RolesScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onNewRole = { backStack.add(RoleForm()) },
                            onOpenRole = { id -> backStack.add(RoleDetail(id)) },
                            onOpenUser = { id -> backStack.add(UserAccess(id)) }
                        )
                    }
                    entry<RoleDetail> { route ->
                        RoleDetailScreen(
                            roleId = route.roleId,
                            onBack = { backStack.removeLastOrNull() },
                            onEdit = { backStack.add(RoleForm(route.roleId)) }
                        )
                    }
                    entry<RoleForm> { route -> RoleFormScreen(roleId = route.roleId, onClose = { backStack.removeLastOrNull() }) }
                    entry<UserAccess> { route ->
                        UserAccessScreen(employeeId = route.employeeId, onClose = { backStack.removeLastOrNull() })
                    }
                    entry<InviteForm> {
                        InviteFormScreen(
                            onClose = { backStack.removeLastOrNull() },
                            onSent = {
                                // The form gives way to the list that shows the new invitation, already below it or not.
                                backStack.removeLastOrNull()
                                if (backStack.lastOrNull() != InvitationList) backStack.add(InvitationList)
                            }
                        )
                    }
                    entry<InvitationList> {
                        InvitationListScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onInvite = { backStack.add(InviteForm) }
                        )
                    }
                    entry<Profile> {
                        ProfileScreen(
                            account = AccountActions(canSwitchOrganization, onSwitchOrganization, onSignOut),
                            onBack = { backStack.removeLastOrNull() }
                        )
                    }
                }
            )
            if (showBar) EchnoNavigationBar(currentSection, onSelectSection)
        }
    }
}

/** The screen at the bottom of the stack for [state]; null while the stored session is being read. */
private fun rootFor(state: SessionState): NavKey? = when (state) {
    SessionState.Loading -> null
    is SessionState.SignedOut -> Welcome()
    is SessionState.SignedIn -> if (state.organizationId == null) OrganizationPicker else Home
}
