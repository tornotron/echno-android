package org.echno.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import org.echno.R

/**
 * The main sections of the signed-in app, in the order the navigation bar shows them. [raised] marks
 * the one drawn as a round navy button in the middle of the bar (at the top of the rail), not a tab.
 */
enum class TopLevelDestination(
    val route: NavKey,
    @param:DrawableRes val iconRes: Int,
    @param:StringRes val labelRes: Int,
    val raised: Boolean = false
) {
    // Qualified where the route shares the entry's name.
    Home(org.echno.navigation.Home, R.drawable.ic_home, R.string.nav_home),
    Projects(ProjectList, R.drawable.ic_projects, R.string.nav_projects),
    Scan(org.echno.navigation.Scan, R.drawable.ic_scan, R.string.nav_scan, raised = true),
    Notifications(NotificationList, R.drawable.ic_notifications, R.string.nav_notifications),
    Menu(org.echno.navigation.Menu, R.drawable.ic_menu, R.string.nav_menu);

    companion object {
        /** The section whose own screen is [route], or null for any other screen (a project, the profile). */
        fun of(route: NavKey?): TopLevelDestination? = entries.firstOrNull { it.route == route }
    }
}

/**
 * Switches this back stack to [destination]. Home always stays at the bottom, so Back from another
 * section returns to Home, and Back from Home leaves the app. Selecting the section already shown
 * does nothing.
 */
fun MutableList<NavKey>.showTopLevel(destination: TopLevelDestination) {
    if (lastOrNull() == destination.route) return
    if (firstOrNull() != Home) {
        clear()
        add(Home)
    }
    while (size > 1) removeLastOrNull()
    if (destination != TopLevelDestination.Home) add(destination.route)
}
