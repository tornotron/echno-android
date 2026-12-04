package org.echno.navigation

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TopLevelDestinationTest {
    @Test
    fun `a section goes on top of Home`() {
        val backStack = mutableListOf<NavKey>(Home)

        backStack.showTopLevel(TopLevelDestination.Projects)

        assertEquals(listOf(Home, ProjectList), backStack)
    }

    @Test
    fun `switching sections replaces the one on top of Home`() {
        val backStack = mutableListOf<NavKey>(Home, ProjectList)

        backStack.showTopLevel(TopLevelDestination.Notifications)

        assertEquals(listOf(Home, NotificationList), backStack)
    }

    @Test
    fun `choosing Home leaves only Home`() {
        val backStack = mutableListOf<NavKey>(Home, Scan)

        backStack.showTopLevel(TopLevelDestination.Home)

        assertEquals(listOf<NavKey>(Home), backStack)
    }

    @Test
    fun `choosing the section in view keeps the stack as it is`() {
        val backStack = mutableListOf<NavKey>(Home, Menu)

        backStack.showTopLevel(TopLevelDestination.Menu)

        assertEquals(listOf(Home, Menu), backStack)
    }

    @Test
    fun `screens opened from a section are closed when switching`() {
        val backStack = mutableListOf<NavKey>(Home, ProjectList, ProjectDetail(42))

        backStack.showTopLevel(TopLevelDestination.Scan)

        assertEquals(listOf(Home, Scan), backStack)
    }

    @Test
    fun `Home is put back at the bottom when it is missing`() {
        val backStack = mutableListOf<NavKey>(ProjectList)

        backStack.showTopLevel(TopLevelDestination.Menu)

        assertEquals(listOf(Home, Menu), backStack)
    }

    @Test
    fun `each section is found from its route, other screens from none`() {
        TopLevelDestination.entries.forEach { assertEquals(it, TopLevelDestination.of(it.route)) }
        assertNull(TopLevelDestination.of(ProjectDetail(42)))
        assertNull(TopLevelDestination.of(Profile))
        assertNull(TopLevelDestination.of(null))
    }

    @Test
    fun `Scan is the one raised section, in the middle of the bar`() {
        assertEquals(listOf(TopLevelDestination.Scan), TopLevelDestination.entries.filter { it.raised })
        assertEquals(TopLevelDestination.entries.size / 2, TopLevelDestination.Scan.ordinal)
    }
}
