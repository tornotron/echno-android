package org.echno.feature.more.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.echno.R
import org.echno.core.designsystem.component.HorizonHeader
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.AccountActions

/**
 * The last section of the navigation bar: the account, as a card of rows (the profile, switching
 * organization when there is another to switch to, signing out). It has no data of its own, so
 * no ViewModel: it is stateless, and previews and tests use it directly.
 */
@Composable
fun MoreScreen(account: AccountActions, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            HorizonHeader {
                Text(
                    stringResource(R.string.nav_more),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            Column(
                modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Column {
                        account.onOpenProfile?.let { onOpenProfile ->
                            MoreRow(painterResource(R.drawable.ic_account), stringResource(R.string.profile_title), onOpenProfile)
                            RowRule()
                        }
                        if (account.canSwitchOrganization) {
                            MoreRow(
                                painterResource(R.drawable.ic_organization),
                                stringResource(R.string.action_switch_organization),
                                account.onSwitchOrganization
                            )
                            RowRule()
                        }
                        MoreRow(painterResource(R.drawable.ic_sign_out), stringResource(R.string.action_sign_out), account.onSignOut)
                    }
                }
            }
        }
    }
}

/** One action: the whole row is the touch target, at least 56dp tall. */
@Composable
private fun MoreRow(icon: Painter, label: String, onClick: () -> Unit) {
    Row(
        modifier =
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** The hairline between rows, starting under the labels as in a list. */
@Composable
private fun RowRule() {
    HorizontalDivider(Modifier.padding(start = 56.dp), color = EchnoTheme.colors.cardRule)
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MorePreview() {
    EchnoTheme {
        MoreScreen(AccountActions(canSwitchOrganization = true, onSwitchOrganization = {}, onSignOut = {}, onOpenProfile = {}))
    }
}
