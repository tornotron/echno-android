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

        backStack.showTopLevel(TopLevelDestination.Inspections)

        assertEquals(listOf(Home, InspectionList), backStack)
    }

    @Test
    fun `choosing Home leaves only Home`() {
        val backStack = mutableListOf<NavKey>(Home, TaskList)

        backStack.showTopLevel(TopLevelDestination.Home)

        assertEquals(listOf<NavKey>(Home), backStack)
    }

    @Test
    fun `choosing the section in view keeps the stack as it is`() {
        val backStack = mutableListOf<NavKey>(Home, More)

        backStack.showTopLevel(TopLevelDestination.More)

        assertEquals(listOf(Home, More), backStack)
    }

    @Test
    fun `screens opened from a section are closed when switching`() {
        val backStack = mutableListOf<NavKey>(Home, ProjectList, ProjectDetail(42))

        backStack.showTopLevel(TopLevelDestination.Tasks)

        assertEquals(listOf(Home, TaskList), backStack)
    }

    @Test
    fun `Home is put back at the bottom when it is missing`() {
        val backStack = mutableListOf<NavKey>(ProjectList)

        backStack.showTopLevel(TopLevelDestination.More)

        assertEquals(listOf(Home, More), backStack)
    }

    @Test
    fun `each section is found from its route, other screens from none`() {
        TopLevelDestination.entries.forEach { assertEquals(it, TopLevelDestination.of(it.route)) }
        assertNull(TopLevelDestination.of(ProjectDetail(42)))
        assertNull(TopLevelDestination.of(Profile))
        assertNull(TopLevelDestination.of(null))
    }
}
