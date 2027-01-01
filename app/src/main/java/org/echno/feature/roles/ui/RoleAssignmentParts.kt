package org.echno.feature.roles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.echno.R
import org.echno.core.designsystem.component.PrimaryButton
import org.echno.core.designsystem.component.RowActionButton
import org.echno.core.designsystem.component.cardBorder
import org.echno.feature.roles.domain.AssignableRole
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.domain.ProjectName

// Giving someone roles: shared by a person's own page and the form that invites them.

/** A role and where it holds. [onRemove] null when the user may not take it away. */
@Composable
internal fun HeldRoleCard(name: String, place: String, onRemove: (() -> Unit)?) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                MutedText(place)
            }
            if (onRemove != null) {
                RowActionButton(
                    stringResource(R.string.roles_remove),
                    stringResource(R.string.roles_remove_description, name, place),
                    onRemove
                )
            }
        }
    }
}

/**
 * Choose a role, then where it holds: the whole organization, or one project for a role that can be given
 * on one (null [projects] couldn't be read). Add is off until the choice is one not already in [held].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddRoleSheet(
    roles: List<AssignableRole>,
    projects: List<ProjectName>?,
    held: List<HeldRole>,
    onAdd: (String, Long?) -> Unit,
    onDismiss: () -> Unit
) {
    var chosen by remember { mutableStateOf<AssignableRole?>(null) }
    var projectId by remember { mutableStateOf<Long?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            // Only the choices scroll, so Add stays in reach under a long list.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.roles_add), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                roles.forEach { role ->
                    ChoiceRow(role.name, role.description, selected = role.id == chosen?.id) {
                        chosen = role
                        projectId = null
                    }
                }
                chosen?.let { role ->
                    Text(
                        stringResource(R.string.roles_place_title),
                        Modifier.padding(top = 16.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall
                    )
                    ChoiceRow(stringResource(R.string.roles_place_organization), null, selected = projectId == null) { projectId = null }
                    when {
                        role.organizationWideOnly -> MutedText(stringResource(R.string.roles_place_organization_only))
                        projects == null -> MutedText(stringResource(R.string.roles_place_projects_error))
                        else ->
                            projects.forEach { project ->
                                ChoiceRow(project.name, null, selected = projectId == project.id) { projectId = project.id }
                            }
                    }
                }
            }
            val choice = chosen?.let { HeldRole(it.id, projectId) }
            val already = choice in held
            if (already) MutedText(stringResource(R.string.roles_add_already), Modifier.padding(top = 8.dp))
            PrimaryButton(
                stringResource(R.string.roles_add),
                onClick = { choice?.let { onAdd(it.roleId, it.projectId) } },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                enabled = choice != null && !already,
                height = 52.dp
            )
        }
    }
}

@Composable
private fun ChoiceRow(text: String, detail: String?, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 52.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            detail?.let { MutedText(it) }
        }
    }
}
