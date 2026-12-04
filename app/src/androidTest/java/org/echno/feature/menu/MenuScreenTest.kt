package org.echno.feature.menu

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.AccountActions
import org.echno.feature.menu.ui.MenuScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MenuScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var profileOpens = 0
    private var switches = 0
    private var signOuts = 0

    private fun show(canSwitchOrganization: Boolean) {
        composeRule.setContent {
            EchnoTheme {
                MenuScreen(
                    AccountActions(
                        canSwitchOrganization = canSwitchOrganization,
                        onSwitchOrganization = { switches++ },
                        onSignOut = { signOuts++ },
                        onOpenProfile = { profileOpens++ }
                    )
                )
            }
        }
    }

    @Test
    fun eachRowRunsItsAction() {
        show(canSwitchOrganization = true)

        composeRule.onNodeWithText("Profile").performClick()
        composeRule.onNodeWithText("Switch Organization").performClick()
        composeRule.onNodeWithText("Sign Out").performClick()

        assertEquals(1, profileOpens)
        assertEquals(1, switches)
        assertEquals(1, signOuts)
    }

    @Test
    fun rowsSayWhatIsThere() {
        show(canSwitchOrganization = true)

        composeRule.onNodeWithText("Account").assertIsDisplayed()
        composeRule.onNodeWithText("Your details, contact and work").assertIsDisplayed()
        composeRule.onNodeWithText("Sign out of Echno on this device").assertIsDisplayed()
    }

    @Test
    fun switchingIsHiddenWithOnlyOneOrganization() {
        show(canSwitchOrganization = false)

        composeRule.onNodeWithText("Sign Out").assertIsDisplayed()
        composeRule.onNodeWithText("Switch Organization").assertDoesNotExist()
    }
}
