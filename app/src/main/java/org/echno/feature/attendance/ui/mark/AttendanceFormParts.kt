package org.echno.feature.attendance.ui.mark

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.echno.R
import org.echno.core.designsystem.theme.EchnoTheme

// The pieces the attendance forms are built from, drawn to the check-in reference design.

/** A field's label above it, with a muted note beside it ("Site Photo (Required)"). Read as a heading. */
@Composable
internal fun FieldLabel(text: String, note: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) { heading() }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text,
            modifier = Modifier.alignByBaseline(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (note != null) {
            Text(
                note,
                modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * A white field showing a choice, with a chevron: tapping it opens the list to choose from. [onClick] null
 * shows the value only (today's date on Mark Attendance), without the chevron.
 */
@Composable
internal fun PickerField(
    value: String,
    @DrawableRes icon: Int?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val content: @Composable () -> Unit = {
        Row(
            Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                value,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (onClick != null) {
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).rotate(90f),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            enabled = enabled,
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = border,
            content = content
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = border,
            content = content
        )
    }
}

/**
 * A punch to choose, as a card with its icon and a radio dot: tinted and outlined in blue when chosen.
 * TalkBack reads the cards as a group of radio buttons.
 */
@Composable
internal fun CaptureOption(label: String, @DrawableRes icon: Int, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchnoTheme.colors
    Surface(
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.infoContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) colors.info else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(start = 14.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2)
            RadioButton(selected = selected, onClick = null)
        }
    }
}

/** One choice in an [OptionSheet]. */
internal data class SheetOption(val id: Long, val title: String, val detail: String? = null)

/** A list to choose one from, in a sheet from the bottom. The one in use is ticked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OptionSheet(title: String, options: List<SheetOption>, selected: Long?, onSelect: (Long) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                title,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            LazyColumn(Modifier.selectableGroup(), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(options, key = { it.id }) { option ->
                    val isSelected = option.id == selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option.id) })
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                option.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            option.detail?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (isSelected) {
                            Icon(
                                painterResource(R.drawable.ic_approvals),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = EchnoTheme.colors.cardRule)
                }
            }
        }
    }
}

/** A sentence on a pale tint: green for good news, amber for a warning, red for a problem. TalkBack announces it. */
@Composable
internal fun Banner(text: String, kind: BannerKind, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null) {
    val colors = EchnoTheme.colors
    val (tint, container) =
        when (kind) {
            BannerKind.Good -> colors.success to colors.successContainer
            BannerKind.Warning -> colors.amberText to colors.warningContainer
            BannerKind.Problem -> colors.danger to colors.dangerContainer
        }
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = container, contentColor = tint) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = if (kind == BannerKind.Good) colors.success else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

internal enum class BannerKind { Good, Warning, Problem }
