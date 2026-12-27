package org.echno.feature.roles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.echno.R
import org.echno.core.designsystem.component.DashboardText
import org.echno.core.designsystem.component.LinkText
import org.echno.core.designsystem.component.cardBorder
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.roles.domain.BoxState
import org.echno.feature.roles.domain.CommonAction
import org.echno.feature.roles.domain.Grant
import org.echno.feature.roles.domain.PermissionArea
import org.echno.feature.roles.domain.PermissionSection
import org.echno.feature.roles.domain.box
import org.echno.feature.roles.domain.canChange
import org.echno.feature.roles.domain.fullBox
import org.echno.feature.roles.domain.holds
import org.echno.feature.roles.domain.reached
import org.echno.feature.roles.domain.scopesIn
import org.echno.feature.roles.domain.toggle
import org.echno.feature.roles.domain.toggleFull
import org.echno.feature.roles.domain.withScope

/**
 * Lets a permission table be changed. [access] is what the user holds, and so may give or take: a box that
 * would need anything else can't be ticked. [enabled] is off while saving.
 */
data class PermissionEditing(val access: PeopleAccess, val enabled: Boolean, val onChange: (Set<Grant>) -> Unit) {
    /** What to do on a tap that turns [before] into [after]; null when the user may not. */
    fun change(before: Set<Grant>, after: Set<Grant>): (() -> Unit)? =
        if (enabled && before != after && access.canChange(before, after)) ({ onChange(after) }) else null
}

/**
 * What a role allows, as a table in the way of Zoho Books: a block per section with a row per module, and
 * across it Full, View, Create, Edit, Delete and Approve. A box the module has no use for is left out. What
 * doesn't fit a column (special actions, which records) is under More Permissions.
 *
 * A section's heading, with the column names, stays at the top while its rows scroll, and folds the section
 * away. Without [editing] the table shows ticks instead of boxes.
 */
internal fun LazyListScope.permissionTable(
    sections: List<PermissionSection>,
    grants: Set<Grant>,
    openSections: Set<String>,
    onToggleSection: (String) -> Unit,
    onOpenMore: (PermissionArea) -> Unit,
    wide: Boolean,
    editing: PermissionEditing? = null
) {
    sections.forEach { section ->
        val open = section.name in openSections
        stickyHeader(key = "section:${section.name}", contentType = "section") {
            SectionHeading(section, grants.reached(section.areas), open, wide, onToggle = { onToggleSection(section.name) })
        }
        if (open) {
            itemsIndexed(section.areas, key = { _, area -> "area:${area.id}" }, contentType = { _, _ -> "area" }) { index, area ->
                AreaRow(area, grants, editing, wide, fromEnd = section.areas.lastIndex - index, onOpenMore = { onOpenMore(area) })
            }
        }
        item(key = "gap:${section.name}", contentType = "gap") { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun SectionHeading(section: PermissionSection, reached: Int, open: Boolean, wide: Boolean, onToggle: () -> Unit) {
    val large = MaterialTheme.shapes.large
    val shape = if (open) large.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)) else large
    val state = stringResource(if (open) R.string.roles_section_open else R.string.roles_section_closed)
    // On the page's own ground, so rows passing under the heading don't show at its rounded corners.
    Surface(color = MaterialTheme.colorScheme.background) {
        Surface(Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceVariant, border = cardBorder()) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onToggle)
                        .semantics(mergeDescendants = true) {
                            heading()
                            stateDescription = state
                        }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        section.name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    MutedText(stringResource(R.string.roles_section_reached, reached, section.areas.size))
                    Icon(
                        painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).rotate(if (open) -90f else 90f),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (open) ColumnNames(wide)
            }
        }
    }
}

/** The names over the boxes. TalkBack skips them: each box says its own. */
@Composable
private fun ColumnNames(wide: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = RowPadding).padding(bottom = 8.dp).clearAndSetSemantics {}) {
        if (wide) {
            Text(
                stringResource(R.string.roles_column_module),
                modifier = Modifier.weight(MODULE_WEIGHT).padding(start = 8.dp),
                style = DashboardText.label,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        (listOf(stringResource(R.string.roles_action_full)) + CommonAction.columns.map { actionLabel(it) }).forEach { name ->
            Text(
                name,
                modifier = Modifier.weight(1f),
                style = DashboardText.label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * A module: its name over its boxes on a phone, beside them on a wide window. [fromEnd] is how many rows
 * follow it in its section.
 */
@Composable
private fun AreaRow(
    area: PermissionArea,
    grants: Set<Grant>,
    editing: PermissionEditing?,
    wide: Boolean,
    fromEnd: Int,
    onOpenMore: () -> Unit
) {
    val last = fromEnd == 0
    val line = MaterialTheme.colorScheme.outlineVariant
    val large = MaterialTheme.shapes.large
    val shape = if (last) large.copy(topStart = CornerSize(0.dp), topEnd = CornerSize(0.dp)) else RectangleShape
    // Rows share one outline: the last closes it with its rounded corners, the others draw only their sides.
    val sides =
        if (last) {
            Modifier
        } else {
            Modifier.drawBehind {
                val half = 0.5.dp.toPx()
                drawLine(line, Offset(half, 0f), Offset(half, size.height), 1.dp.toPx())
                drawLine(line, Offset(size.width - half, 0f), Offset(size.width - half, size.height), 1.dp.toPx())
            }
        }
    Surface(
        Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = if (last) cardBorder() else null
    ) {
        Column(sides) {
            if (wide) {
                Row(Modifier.padding(horizontal = RowPadding, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(MODULE_WEIGHT).padding(start = 8.dp)) { AreaName(area, grants, onOpenMore) }
                    Boxes(area, grants, editing, Modifier.weight(BOXES_WEIGHT))
                }
            } else {
                Column(Modifier.padding(horizontal = RowPadding).padding(top = 10.dp, bottom = 4.dp)) {
                    Column(Modifier.padding(horizontal = 8.dp)) { AreaName(area, grants, onOpenMore = null) }
                    Boxes(area, grants, editing)
                    if (area.hasMore) Box(Modifier.padding(start = 2.dp)) { LinkText(stringResource(R.string.roles_more), onOpenMore) }
                }
            }
            // The last row's own outline is the rule above it.
            if (fromEnd > 1) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = line)
        }
    }
}

/** The module, the records it reaches when that isn't all of them, and any special actions held. */
@Composable
private fun AreaName(area: PermissionArea, grants: Set<Grant>, onOpenMore: (() -> Unit)?) {
    Text(area.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    val scopes = grants.scopesIn(area)
    val special = area.moreActions.filter { grants.holds(area, it) }.map { actionLabel(it) }
    val records =
        when {
            scopes.isEmpty() || scopes == setOf(AccessScope.All) -> null
            else -> scopes.sorted().map { stringResource(it.labelRes()) }.joinToString(", ")
        }
    val note = (listOfNotNull(records) + special).joinToString(" · ")
    if (note.isNotEmpty()) MutedText(note)
    if (area.hasMore && onOpenMore != null) LinkText(stringResource(R.string.roles_more), onOpenMore)
}

@Composable
private fun Boxes(area: PermissionArea, grants: Set<Grant>, editing: PermissionEditing?, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        PermissionBox(
            state = grants.fullBox(area),
            name = stringResource(R.string.roles_box_description, area.label, stringResource(R.string.roles_action_full)),
            editable = editing != null,
            onClick = editing?.let { it.change(grants, grants.toggleFull(area, it.access)) },
            modifier = Modifier.weight(1f)
        )
        CommonAction.columns.forEach { action ->
            PermissionBox(
                state = grants.box(area, action),
                name = stringResource(R.string.roles_box_description, area.label, actionLabel(action)),
                editable = editing != null,
                onClick = editing?.change(grants, grants.toggle(area, action)),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** One box, its whole cell the touch target. Read-only, a tick where the role may and a dash where it may not. */
@Composable
private fun PermissionBox(state: BoxState, name: String, editable: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val cell = modifier.height(48.dp)
    if (state == BoxState.Unavailable) {
        Spacer(cell)
        return
    }
    val toggle =
        when (state) {
            BoxState.On -> ToggleableState.On
            BoxState.Partial -> ToggleableState.Indeterminate
            else -> ToggleableState.Off
        }
    if (editable) {
        Box(
            cell
                .clip(MaterialTheme.shapes.extraSmall)
                .triStateToggleable(state = toggle, enabled = onClick != null, role = Role.Checkbox, onClick = onClick ?: {})
                .semantics { contentDescription = name },
            contentAlignment = Alignment.Center
        ) {
            TriStateCheckbox(
                state = toggle,
                onClick = null,
                enabled = onClick != null,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
            )
        }
    } else {
        val allowed =
            stringResource(
                when (state) {
                    BoxState.On -> R.string.roles_box_allowed
                    BoxState.Partial -> R.string.roles_box_partly
                    else -> R.string.roles_box_not_allowed
                }
            )
        Box(
            cell.clearAndSetSemantics {
                contentDescription = name
                stateDescription = allowed
            },
            contentAlignment = Alignment.Center
        ) {
            if (state == BoxState.On) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.tertiary
                )
            } else {
                val color = if (state == BoxState.Partial) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline
                Box(Modifier.size(width = 10.dp, height = 2.dp).background(color))
            }
        }
    }
}

/**
 * "More Permissions" for one module: the special actions it has beyond the table's columns, and which
 * records everything the role holds on it covers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MorePermissionsSheet(area: PermissionArea, grants: Set<Grant>, editing: PermissionEditing?, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(area.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            MutedText(stringResource(R.string.roles_more))
            area.moreActions.forEach { action ->
                val held = grants.holds(area, action)
                val onClick = editing?.change(grants, grants.toggle(area, action))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .triStateToggleable(ToggleableState(held), enabled = onClick != null, role = Role.Checkbox, onClick = onClick ?: {})
                        .heightIn(min = 52.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TriStateCheckbox(ToggleableState(held), onClick = null, enabled = onClick != null)
                    Text(actionLabel(action), style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (area.scopes.size > 1) RecordChoice(area, grants, editing)
            if (editing != null) MutedText(stringResource(R.string.roles_give_only_held), Modifier.padding(top = 8.dp))
        }
    }
}

/** Which records the module's permissions cover. Offered once the role holds something on it. */
@Composable
private fun RecordChoice(area: PermissionArea, grants: Set<Grant>, editing: PermissionEditing?) {
    val scopes = grants.scopesIn(area)
    Text(
        stringResource(R.string.roles_records_title),
        Modifier.padding(top = 12.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall
    )
    when {
        scopes.isEmpty() -> MutedText(stringResource(R.string.roles_records_none))
        scopes.size > 1 -> MutedText(stringResource(R.string.roles_records_mixed))
    }
    Column(Modifier.selectableGroup()) {
        area.scopes.forEach { scope ->
            val selected = scopes == setOf(scope)
            val onClick = if (scopes.isEmpty()) null else editing?.change(grants, grants.withScope(area, scope))
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected, enabled = onClick != null || selected, role = Role.RadioButton, onClick = onClick ?: {})
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected, onClick = null, enabled = onClick != null || selected)
                Text(stringResource(scope.labelRes()), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private val RowPadding = 6.dp

/** On a wide window, the module's name takes as much room as three and a half of the six boxes beside it. */
private const val MODULE_WEIGHT = 3.5f
private const val BOXES_WEIGHT = 6f
