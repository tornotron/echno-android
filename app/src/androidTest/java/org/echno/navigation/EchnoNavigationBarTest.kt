package org.echno.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.echno.core.designsystem.theme.EchnoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EchnoNavigationBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val selections = mutableListOf<TopLevelDestination>()
    private val labels = listOf("Home", "Projects", "Scan", "Notifications", "Menu")

    @Test
    fun barShowsEverySectionAndMarksTheCurrentOne() {
        composeRule.setContent {
            EchnoTheme { EchnoNavigationBar(selected = TopLevelDestination.Projects, onSelect = { selections += it }) }
        }

        labels.forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onNodeWithText("Projects").assertIsSelected()
        composeRule.onNodeWithText("Home").assertIsNotSelected()
    }

    @Test
    fun barReportsTheChosenSection() {
        composeRule.setContent {
            EchnoTheme { EchnoNavigationBar(selected = TopLevelDestination.Home, onSelect = { selections += it }) }
        }

        composeRule.onNodeWithText("Notifications").performClick()
        composeRule.onNodeWithText("Scan").performClick()

        assertEquals(listOf(TopLevelDestination.Notifications, TopLevelDestination.Scan), selections)
    }

    @Test
    fun railShowsEverySectionAndReportsTheChosenOne() {
        composeRule.setContent {
            EchnoTheme { EchnoNavigationRail(selected = TopLevelDestination.Home, onSelect = { selections += it }) }
        }

        labels.forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onNodeWithText("Home").assertIsSelected()
        composeRule.onNodeWithText("Menu").performClick()
        composeRule.onNodeWithText("Scan").performClick()

        assertEquals(listOf(TopLevelDestination.Menu, TopLevelDestination.Scan), selections)
    }
}
