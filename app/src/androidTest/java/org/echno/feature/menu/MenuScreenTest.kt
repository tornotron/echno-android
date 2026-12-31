package org.echno.feature.menu

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.AccountActions
import org.echno.feature.auth.domain.AccountRole
import org.echno.feature.menu.ui.MenuContent
import org.echno.feature.menu.ui.MenuFeature
import org.echno.feature.menu.ui.MenuUiState
import org.echno.feature.organization.domain.Organization
import org.echno.feature.profile.domain.Profile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MenuScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var profileOpens = 0
    private var projectOpens = 0
    private var peopleOpens = 0
    private var switches = 0
    private var signOuts = 0
    private val openedFeatures = mutableListOf<MenuFeature>()

    private fun show(uiState: MenuUiState = loaded, canSwitchOrganization: Boolean = true) {
        composeRule.setContent {
            EchnoTheme {
                MenuContent(
                    uiState = uiState,
                    account =
                    AccountActions(
                        canSwitchOrganization = canSwitchOrganization,
                        onSwitchOrganization = { switches++ },
                        onSignOut = { signOuts++ },
                        onOpenProfile = { profileOpens++ }
                    ),
                    onOpenProjects = { projectOpens++ },
                    onOpenPeople = { peopleOpens++ },
                    onOpenFeature = { openedFeatures += it }
                )
            }
        }
    }

    @Test
    fun cardsShowWhoAndWhere() {
        show()

        composeRule.onNodeWithText("Asha Menon").assertIsDisplayed()
        composeRule.onNodeWithText("HR Manager").assertIsDisplayed()
        composeRule.onNodeWithText("Tornotron Builders").assertIsDisplayed()
        composeRule.onNodeWithText("2 projects").assertIsDisplayed()
    }

    @Test
    fun eachPlaceRunsItsAction() {
        show()

        composeRule.onNodeWithText("Asha Menon").performClick()
        composeRule.onNodeWithText("Tornotron Builders").performClick()
        composeRule.onNodeWithText("Projects").performScrollTo().performClick()
        composeRule.onNodeWithText("People").performScrollTo().performClick()
        composeRule.onNodeWithText("Sign Out").performScrollTo().performClick()

        assertEquals(1, profileOpens)
        assertEquals(1, switches)
        assertEquals(1, projectOpens)
        assertEquals(1, peopleOpens)
        assertEquals(1, signOuts)
    }

    @Test
    fun placesNotBuiltYetOpenTheirComingSoonPage() {
        show()

        composeRule.onNodeWithText("Inspections & QA/QC").performScrollTo().performClick()
        composeRule.onNodeWithText("Offline & Sync").performScrollTo().performClick()
        composeRule.onNodeWithText("About Echno").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Settings").performScrollTo().performClick()

        assertEquals(
            listOf(MenuFeature.Inspections, MenuFeature.Offline, MenuFeature.About, MenuFeature.Settings),
            openedFeatures
        )
    }

    @Test
    fun everyGroupIsListed() {
        show()

        listOf("Workspace", "Reporting", "My Echno", "Settings", "Account").forEach {
            composeRule.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun beforeTheProfileLoadsTheCardsKeepTheirWays() {
        show(uiState = MenuUiState())

        composeRule.onNodeWithText("Profile").performClick()
        composeRule.onNodeWithText("Switch Organization").performClick()

        assertEquals(1, profileOpens)
        assertEquals(1, switches)
    }

    @Test
    fun withOneOrganizationItsCardDoesNothing() {
        show(canSwitchOrganization = false)

        composeRule.onNodeWithText("Tornotron Builders").performClick()

        assertEquals(0, switches)
        composeRule.onNodeWithText("Switch Organization").assertDoesNotExist()
    }

    @Test
    fun withOneOrganizationAndNoProfileTheCardIsLeftOut() {
        show(uiState = MenuUiState(), canSwitchOrganization = false)

        composeRule.onNodeWithText("Profile").assertIsDisplayed()
        composeRule.onNodeWithText("Switch Organization").assertDoesNotExist()
    }

    private val loaded =
        MenuUiState(
            profile =
            Profile(
                id = 42,
                name = "Asha Menon",
                email = null,
                phone = null,
                role = AccountRole.HrManager,
                gender = null,
                dateOfBirth = null,
                bloodGroup = null,
                address = null,
                emergencyContact = null,
                qualification = null,
                experienceYears = null,
                skills = emptyList(),
                certifications = emptyList(),
                memberSince = null,
                organization = Organization(5, "Tornotron Builders", null, isActive = true)
            ),
            projectCount = 2
        )
}
