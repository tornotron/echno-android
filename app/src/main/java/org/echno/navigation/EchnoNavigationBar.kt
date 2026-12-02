package org.echno.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.echno.core.designsystem.theme.EchnoTheme

// The main sections as a white strip on the paper ground, set off by a hairline. The section in view
// sits in a navy-tint pill; amber is kept for each screen's main action. Each item is a tab to TalkBack,
// announced with its label and whether it is selected.

/** The main sections along the bottom: phones, and tablets held upright. */
@Composable
fun EchnoNavigationBar(
    selected: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors =
        NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    Column(modifier) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 0.dp) {
            TopLevelDestination.entries.forEach { destination ->
                NavigationBarItem(
                    selected = destination == selected,
                    onClick = { onSelect(destination) },
                    icon = { Icon(painterResource(destination.iconRes), contentDescription = null) },
                    label = { DestinationLabel(destination) },
                    colors = colors
                )
            }
        }
    }
}

/** The main sections down the start edge: tablets on their side, where a bottom bar would stretch too far. */
@Composable
fun EchnoNavigationRail(
    selected: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors =
        NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    Row(modifier.fillMaxHeight()) {
        NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Spacer(Modifier.height(12.dp))
            TopLevelDestination.entries.forEach { destination ->
                NavigationRailItem(
                    selected = destination == selected,
                    onClick = { onSelect(destination) },
                    icon = { Icon(painterResource(destination.iconRes), contentDescription = null) },
                    label = { DestinationLabel(destination) },
                    colors = colors
                )
            }
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** 14sp, the smallest text the app uses; one line, so a long label on a narrow phone is cut short rather than wrapped. */
@Composable
private fun DestinationLabel(destination: TopLevelDestination) {
    Text(
        stringResource(destination.labelRes),
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Preview(name = "Light", showBackground = true, backgroundColor = 0xFFF5F2EC)
@Preview(name = "Dark", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NavigationBarPreview() {
    EchnoTheme { EchnoNavigationBar(selected = TopLevelDestination.Projects, onSelect = {}) }
}

@Preview(showBackground = true, backgroundColor = 0xFFF5F2EC, heightDp = 480)
@Composable
private fun NavigationRailPreview() {
    EchnoTheme { EchnoNavigationRail(selected = TopLevelDestination.Home, onSelect = {}) }
}
