package org.echno.feature.menu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.echno.R
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.AccountActions

/**
 * The last section of the navigation bar: a list of places to go, grouped under a label. For now it
 * holds the account (the profile, switching organization when there is another to switch to,
 * signing out); other groups join it as their features land. It has no data of its own, so no
 * ViewModel: it is stateless, and previews and tests use it directly.
 */
@Composable
fun MenuScreen(account: AccountActions, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ScreenHeader(stringResource(R.string.nav_menu), Modifier.widthIn(max = 680.dp))
            Column(
                Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GroupLabel(stringResource(R.string.menu_section_account))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = cardBorder()
                ) {
                    Column {
                        account.onOpenProfile?.let { onOpenProfile ->
                            MenuRow(
                                painterResource(R.drawable.ic_account),
                                stringResource(R.string.profile_title),
                                stringResource(R.string.menu_profile_description),
                                tone = RowTone.Info,
                                onClick = onOpenProfile
                            )
                            RowRule()
                        }
                        if (account.canSwitchOrganization) {
                            MenuRow(
                                painterResource(R.drawable.ic_organization),
                                stringResource(R.string.action_switch_organization),
                                stringResource(R.string.menu_switch_organization_description),
                                tone = RowTone.Warning,
                                onClick = account.onSwitchOrganization
                            )
                            RowRule()
                        }
                        MenuRow(
                            painterResource(R.drawable.ic_sign_out),
                            stringResource(R.string.action_sign_out),
                            stringResource(R.string.menu_sign_out_description),
                            tone = RowTone.Danger,
                            onClick = account.onSignOut
                        )
                    }
                }
            }
        }
    }
}

/** The muted label over a group of rows ("Account"). TalkBack reads it as a heading. */
@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** The colour of a row's icon tile. It only sets rows apart; the words say what each one does. */
private enum class RowTone { Info, Warning, Danger }

/**
 * One place to go: a tinted icon tile, the name over a line on what's there, and a chevron. The whole
 * row is the touch target, at least 64dp tall, and TalkBack reads it as one button.
 */
@Composable
private fun MenuRow(icon: Painter, title: String, description: String, tone: RowTone, onClick: () -> Unit) {
    val colors = EchnoTheme.colors
    val (tile, tint) =
        when (tone) {
            RowTone.Info -> colors.infoContainer to colors.info
            RowTone.Warning -> colors.warningContainer to colors.amberText
            RowTone.Danger -> colors.dangerContainer to colors.danger
        }
    Row(
        modifier =
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, tile, tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun IconTile(icon: Painter, container: Color, tint: Color) {
    Surface(modifier = Modifier.size(40.dp), shape = MaterialTheme.shapes.extraSmall, color = container, contentColor = tint) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        }
    }
}

/** The hairline between rows, starting under the text as in a list. */
@Composable
private fun RowRule() {
    HorizontalDivider(Modifier.padding(start = 70.dp), color = EchnoTheme.colors.cardRule)
}

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MenuPreview() {
    EchnoTheme {
        MenuScreen(AccountActions(canSwitchOrganization = true, onSwitchOrganization = {}, onSignOut = {}, onOpenProfile = {}))
    }
}
