package org.echno.feature.roles

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.roles.domain.Grant
import org.echno.feature.roles.domain.PermissionArea
import org.echno.feature.roles.domain.PermissionSection
import org.echno.feature.roles.domain.RoleDirectory
import org.echno.feature.roles.ui.form.RoleDraft
import org.echno.feature.roles.ui.form.RoleFormActions
import org.echno.feature.roles.ui.form.RoleFormContent
import org.echno.feature.roles.ui.form.RoleFormContext
import org.echno.feature.roles.ui.form.RoleFormUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoleFormContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val changes = mutableListOf<Set<Grant>>()
    private var closes = 0

    private val finance =
        PermissionArea("finance", "Finance", setOf("read", "create", "approve", "configure"), listOf(AccessScope.All))

    /** Holds all of Finance but approving. */
    private val access =
        PeopleAccess(5, 1, listOf("finance:read", "finance:create", "finance:configure").associateWith { setOf(AccessScope.All) })
    private val context =
        RoleFormContext(
            directory = RoleDirectory(access, emptyList()),
            sections = listOf(PermissionSection("Money", listOf(finance))),
            grantableRoles = emptyList(),
            canEditDetails = true,
            canEditGrants = true,
            canEditGrantableRoles = true
        )

    private fun show(draft: RoleDraft = RoleDraft()) {
        composeRule.setContent {
            EchnoTheme {
                RoleFormContent(
                    uiState = RoleFormUiState(creating = true, context = Stat.Ready(context), draft = draft),
                    actions = RoleFormActions.None.copy(onClose = { closes++ }, onGrantsChange = { changes += it }),
                    layoutWidth = LayoutWidth.Compact
                )
            }
        }
    }

    @Test
    fun tickingABoxGivesThePermissionAndView() {
        show()

        composeRule.onNodeWithContentDescription("Finance, Create").performClick()

        assertEquals(
            listOf(setOf(Grant("finance", "read", AccessScope.All), Grant("finance", "create", AccessScope.All))),
            changes
        )
    }

    @Test
    fun aPermissionTheUserDoesNotHoldCannotBeGiven() {
        show()

        composeRule.onNodeWithContentDescription("Finance, Approve").assertIsNotEnabled()
        // The module has nothing to delete, so there is no box.
        composeRule.onNodeWithContentDescription("Finance, Delete").assertDoesNotExist()
    }

    @Test
    fun specialActionsAreUnderMorePermissions() {
        show()

        composeRule.onNodeWithText("More Permissions").performClick()
        composeRule.onNodeWithText("Configure").performClick()

        assertEquals(
            listOf(setOf(Grant("finance", "read", AccessScope.All), Grant("finance", "configure", AccessScope.All))),
            changes
        )
    }

    @Test
    fun leavingWithChangesAsksFirst() {
        show(RoleDraft(name = "Surveyor"))

        // The header's own cancel is an icon button; this is the one beside Save.
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Discard your changes?").assertIsDisplayed()
        assertEquals(0, closes)

        composeRule.onNodeWithText("Discard").performClick()
        assertEquals(1, closes)
    }
}
