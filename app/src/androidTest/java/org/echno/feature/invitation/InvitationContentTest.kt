package org.echno.feature.invitation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.feature.invitation.domain.Invitation
import org.echno.feature.invitation.domain.InvitationStatus
import org.echno.feature.invitation.ui.form.InviteDraft
import org.echno.feature.invitation.ui.form.InviteFormActions
import org.echno.feature.invitation.ui.form.InviteFormContent
import org.echno.feature.invitation.ui.form.InviteFormUiState
import org.echno.feature.invitation.ui.form.InviteRoles
import org.echno.feature.invitation.ui.list.InvitationListActions
import org.echno.feature.invitation.ui.list.InvitationListContent
import org.echno.feature.invitation.ui.list.InvitationListUiState
import org.echno.feature.people.domain.Department
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InvitationContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val departments = mutableListOf<Department>()
    private val revoked = mutableListOf<String>()
    private var closes = 0

    private val empty = InviteDraft(LocalDate.of(2026, 12, 29))

    private fun showForm(draft: InviteDraft = empty) {
        composeRule.setContent {
            EchnoTheme {
                InviteFormContent(
                    uiState = InviteFormUiState(initial = empty, draft = draft, roles = Stat.Ready(InviteRoles(emptyList(), null))),
                    actions = InviteFormActions(onClose = { closes++ }, onDepartmentChange = { departments += it }),
                    layoutWidth = LayoutWidth.Compact
                )
            }
        }
    }

    private fun invitation(id: String, status: InvitationStatus) =
        Invitation(id, "$id@example.com", status, "Site Engineer", "humanResources", null, null, null, emailFailed = false)

    @Test
    fun choosesADepartmentFromTheList() {
        showForm()

        composeRule.onNodeWithContentDescription("Department, Choose a department").performScrollTo().performClick()
        composeRule.onNodeWithText("Construction").performClick()

        assertEquals(listOf(Department.Construction), departments)
    }

    @Test
    fun saysWhyRolesCantBeGiven() {
        showForm()

        composeRule.onNodeWithText("None of your roles can give a role to others", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun leavingWithSomethingFilledInAsksFirst() {
        showForm(empty.copy(email = "ravi@example.com"))

        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(0, closes)
        composeRule.onNodeWithText("Discard").performClick()
        assertEquals(1, closes)
    }

    @Test
    fun revokingAsksFirstAndOnlyAPendingOneCanBe() {
        val invitations = listOf(invitation("ravi", InvitationStatus.Pending), invitation("asha", InvitationStatus.Accepted))
        composeRule.setContent {
            EchnoTheme {
                InvitationListContent(
                    uiState = InvitationListUiState(Stat.Ready(invitations)),
                    actions = InvitationListActions(onRevoke = { revoked += it.id }),
                    layoutWidth = LayoutWidth.Compact
                )
            }
        }

        assertEquals(1, composeRule.onAllNodesWithText("Send Again").fetchSemanticsNodes().size)
        composeRule.onNodeWithContentDescription("Revoke the invitation to ravi@example.com").performClick()
        assertTrue(revoked.isEmpty())
        // The button on the card and the one in the dialog say the same; the dialog's is the last.
        composeRule.onNodeWithText("Revoke this invitation?").assertIsDisplayed()
        val buttons = composeRule.onAllNodesWithText("Revoke")
        buttons[buttons.fetchSemanticsNodes().lastIndex].performClick()

        assertEquals(listOf("ravi"), revoked)
    }
}
