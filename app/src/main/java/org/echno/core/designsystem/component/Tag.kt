package org.echno.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.echno.R
import org.echno.core.designsystem.theme.EchnoTheme

/**
 * What a tag says about its item. The word on the tag carries the meaning; colour only backs it up.
 * [Neutral] is a plain label (a skill, "Inactive"); the others are statuses.
 */
enum class TagTone { Neutral, Info, Warning, Success, Danger }

/**
 * A pill with a word on it: a status ("● On Hold") on a pale tint of its colour, with a dot in the
 * full colour, or a plain grey label for [TagTone.Neutral]. The text is always ink, so it reads on
 * every tint.
 */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier, tone: TagTone = TagTone.Neutral) {
    val colors = EchnoTheme.colors
    val (container, dot) =
        when (tone) {
            TagTone.Neutral -> MaterialTheme.colorScheme.surfaceVariant to null
            TagTone.Info -> colors.infoContainer to colors.info
            TagTone.Warning -> colors.warningContainer to colors.warning
            TagTone.Success -> colors.successContainer to colors.success
            TagTone.Danger -> colors.dangerContainer to colors.danger
        }
    Surface(modifier = modifier, shape = CircleShape, color = container, contentColor = MaterialTheme.colorScheme.onSurface) {
        Row(
            modifier = Modifier.heightIn(min = 30.dp).padding(start = if (dot != null) 10.dp else 12.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dot != null) StatusDot(dot)
            Text(text, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/**
 * "Coming soon", in place of something the app will have but the backend can't give it yet: a figure,
 * a row, an action. It stands where the value would be, so the layout keeps its shape; it does nothing
 * when tapped.
 */
@Composable
fun ComingSoonTag(modifier: Modifier = Modifier) {
    Tag(stringResource(R.string.coming_soon_title), modifier)
}

/** The small filled circle that colours a status: on a [Tag], or before a line of text. */
@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).background(color, CircleShape))
}

@Preview(showBackground = true)
@Composable
private fun TagPreview() {
    EchnoTheme {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag("Open", tone = TagTone.Info)
            Tag("On Hold", tone = TagTone.Warning)
            Tag("Completed", tone = TagTone.Success)
            Tag("AutoCAD")
        }
    }
}
