package org.echno.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.echno.R
import org.echno.core.designsystem.theme.EchnoTheme

/**
 * A [FormField] filled by choosing rather than typing: tapping it opens whatever [onClick] shows. [value] is the
 * choice in words, or what to do when there is none. TalkBack reads it as one button, label first.
 */
@Composable
fun SelectField(
    value: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    hint: String? = null,
    enabled: Boolean = true,
    @DrawableRes icon: Int = R.drawable.ic_chevron_right
) {
    Box(modifier) {
        FormField(
            value = value,
            onValueChange = {},
            label = label,
            modifier = Modifier.clearAndSetSemantics {},
            error = error,
            hint = hint,
            enabled = enabled,
            readOnly = true,
            trailingIcon = {
                // The chevron points down, at the list it opens.
                val turn = if (icon == R.drawable.ic_chevron_right) 90f else 0f
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.rotate(turn))
            }
        )
        // A read-only text field doesn't react to taps, so a transparent layer on top takes them.
        Box(
            Modifier
                .matchParentSize()
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics {
                    contentDescription = listOfNotNull(label, value, hint.takeIf { error == null }).joinToString(", ")
                    if (error != null) error(error)
                }
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF5F7FB)
@Composable
private fun SelectFieldPreview() {
    EchnoTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SelectField("Construction", "Department", onClick = {})
            SelectField("Choose a manager", "Reports To", onClick = {}, error = "Required")
        }
    }
}
