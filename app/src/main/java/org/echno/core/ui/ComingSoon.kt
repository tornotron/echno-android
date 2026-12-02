package org.echno.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import org.echno.R
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.HorizonHeader
import org.echno.core.designsystem.theme.EchnoTheme

/**
 * A main section that isn't built yet: its header, and a note on what will appear there.
 * Each use is a stand-in for the section's real screen, to be replaced when the feature lands.
 */
@Composable
fun ComingSoonScreen(title: String, message: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            HorizonHeader {
                Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            }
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
    EchnoTheme { ComingSoonScreen(title = "Tasks", message = "Tasks assigned to you will appear here.") }
}
