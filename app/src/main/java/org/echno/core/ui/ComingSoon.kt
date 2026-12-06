package org.echno.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import org.echno.R
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.theme.EchnoTheme

/**
 * A place that isn't built yet: its header, and a note on what will appear there. A main section
 * passes its [account] menu; a page opened from the Menu passes [onBack] for a back arrow and its
 * description as [subtitle]. Each use is a stand-in for the real screen, to be replaced when the
 * feature lands.
 */
@Composable
fun ComingSoonScreen(
    title: String,
    message: String,
    account: AccountActions?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            ScreenHeader(title, subtitle = subtitle, onBack = onBack, actions = { account?.let { AccountMenu(it) } })
            EmptyState(
                title = stringResource(R.string.coming_soon_title),
                message = message,
                modifier = Modifier.weight(1f).navigationBarsPadding()
            )
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun ComingSoonPreview() {
    EchnoTheme {
        ComingSoonScreen(title = "Notifications", message = "Updates from your projects will appear here.", account = AccountActions.None)
    }
}

@Preview(showSystemUi = true)
@Composable
private fun ComingSoonPagePreview() {
    EchnoTheme {
        ComingSoonScreen(
            title = "Inspections & QA/QC",
            message = "Inspections & QA/QC will be available in a later update.",
            account = null,
            subtitle = "Inspections, NCRs, observations and approvals",
            onBack = {}
        )
    }
}
