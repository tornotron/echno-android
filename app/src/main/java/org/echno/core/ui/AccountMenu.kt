package org.echno.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.echno.R
import org.echno.core.designsystem.theme.EchnoTheme

/**
 * What a signed-in screen can do with the account. Screens don't know about sessions: navigation
 * hands this in, and each screen shows it as fits its layout (a menu on phones, buttons on tablets).
 */
data class AccountActions(
    val canSwitchOrganization: Boolean,
    val onSwitchOrganization: () -> Unit,
    val onSignOut: () -> Unit,
    /** Opens the user's profile; null on the profile itself. */
    val onOpenProfile: (() -> Unit)? = null
) {
    companion object {
        /** For previews and tests. */
        val None = AccountActions(canSwitchOrganization = false, onSwitchOrganization = {}, onSignOut = {})
    }
}

/**
 * The round avatar at the end of a header, opening the account menu: the user's [initials] when the
 * screen knows them, the account icon otherwise. TalkBack reads it as "Account" either way.
 */
@Composable
fun AccountMenu(actions: AccountActions, initials: String? = null) {
    var expanded by remember { mutableStateOf(false) }
    val label = stringResource(R.string.account_menu)
    Box {
        Surface(
            onClick = { expanded = true },
            modifier = Modifier.size(48.dp).semantics { contentDescription = label },
            shape = CircleShape,
            color = EchnoTheme.colors.avatar,
            contentColor = EchnoTheme.colors.onAvatar
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (initials != null) {
                    Text(initials, style = MaterialTheme.typography.labelMedium)
                } else {
                    Icon(painterResource(R.drawable.ic_account), contentDescription = null, modifier = Modifier.size(24.dp))
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            actions.onOpenProfile?.let { onOpenProfile ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_account), contentDescription = null) },
                    onClick = {
                        expanded = false
                        onOpenProfile()
                    }
                )
            }
            if (actions.canSwitchOrganization) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_switch_organization), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_organization), contentDescription = null) },
                    onClick = {
                        expanded = false
                        actions.onSwitchOrganization()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_sign_out), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_sign_out), contentDescription = null) },
                onClick = {
                    expanded = false
                    actions.onSignOut()
                }
            )
        }
    }
}
