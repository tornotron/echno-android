package org.echno.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.echno.core.designsystem.theme.EchnoTheme

// The main sections as a white strip along the bottom, set off by a hairline. The section in view
// has a navy icon, a bold label and a short amber bar above it; the others are grey. Scan sits in
// the middle as a round navy button rising above the strip. Each item is a tab to TalkBack,
// announced with its label and whether it is selected.

/** The main sections along the bottom: phones, and tablets held upright. */
@Composable
fun EchnoNavigationBar(
    selected: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    // A background, not a Surface: a Surface would clip the Scan button where it rises above the strip.
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.navigationBarsPadding().selectableGroup()) {
            TopLevelDestination.entries.forEach { destination ->
                val itemModifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = BarHeight)
                        .selectable(selected = destination == selected, role = Role.Tab, onClick = { onSelect(destination) })
                if (destination.raised) {
                    RaisedItem(destination, destination == selected, itemModifier)
                } else {
                    BarItem(destination, destination == selected, itemModifier)
                }
            }
        }
    }
}

/** An icon over its label, labels on one line across the bar, and the amber mark along the top when selected. */
@Composable
private fun BarItem(destination: TopLevelDestination, selected: Boolean, modifier: Modifier) {
    Box(modifier) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .width(36.dp)
                .height(3.dp)
                .background(
                    if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent,
                    RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp)
                )
        )
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = LabelBottom),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painterResource(destination.iconRes),
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            DestinationLabel(destination, selected)
        }
    }
}

/**
 * The round navy button, raised so its top half stands above the strip, ringed in the bar's white so
 * it looks cut into it. Its label lines up with the others. Only the part inside the strip takes
 * touches, which with the label still makes a target wider and taller than 48dp.
 */
@Composable
private fun RaisedItem(destination: TopLevelDestination, selected: Boolean, modifier: Modifier) {
    Box(modifier) {
        // Its bottom lines up with the other icons' (14dp down, 24dp tall).
        ScanCircle(destination, Modifier.align(Alignment.TopCenter).offset(y = (-26).dp))
        DestinationLabel(destination, selected, Modifier.align(Alignment.BottomCenter).padding(bottom = LabelBottom))
    }
}

@Composable
private fun ScanCircle(destination: TopLevelDestination, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(64.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        border = BorderStroke(5.dp, MaterialTheme.colorScheme.surfaceContainerLowest),
        shadowElevation = 4.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(destination.iconRes), contentDescription = null, modifier = Modifier.size(26.dp))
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
        NavigationRail(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            // The raised section (Scan) heads the rail, like a floating action button.
            header = {
                TopLevelDestination.entries.filter { it.raised }.forEach { destination ->
                    Column(
                        Modifier
                            .padding(top = 16.dp, bottom = 12.dp)
                            .selectable(selected = destination == selected, role = Role.Tab, onClick = { onSelect(destination) }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ScanCircle(destination)
                        DestinationLabel(destination, destination == selected)
                    }
                }
            }
        ) {
            TopLevelDestination.entries.filterNot { it.raised }.forEach { destination ->
                NavigationRailItem(
                    selected = destination == selected,
                    onClick = { onSelect(destination) },
                    icon = { Icon(painterResource(destination.iconRes), contentDescription = null) },
                    label = { DestinationLabel(destination, destination == selected) },
                    colors = colors
                )
            }
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** 14sp, the smallest text the app uses; one line, so a long label on a narrow phone is cut short rather than wrapped. */
@Composable
private fun DestinationLabel(destination: TopLevelDestination, selected: Boolean, modifier: Modifier = Modifier) {
    Text(
        stringResource(destination.labelRes),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** The strip's height, not counting the system navigation bar below it. */
private val BarHeight = 72.dp

/** Space under the labels, the same for every item so they share a baseline. */
private val LabelBottom = 10.dp

@Preview(name = "Light", showBackground = true, backgroundColor = 0xFFF5F7FB, heightDp = 120)
@Preview(name = "Dark", showBackground = true, heightDp = 120, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NavigationBarPreview() {
    EchnoTheme {
        Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.BottomCenter) {
            EchnoNavigationBar(selected = TopLevelDestination.Projects, onSelect = {})
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF5F7FB, heightDp = 520)
@Composable
private fun NavigationRailPreview() {
    EchnoTheme { EchnoNavigationRail(selected = TopLevelDestination.Home, onSelect = {}) }
}
