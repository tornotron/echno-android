package org.echno.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import org.echno.R
import org.echno.core.designsystem.theme.Atkinson
import org.echno.core.designsystem.theme.EchnoTheme

// The pieces the dashboards (Home, People) are drawn from: their own type scale, figure chips, bars,
// tiles and cards, and a grid that shows fewer across when the text grows.

/**
 * The dashboards' own type scale, set to the reference designs. A dashboard packs four figures and five
 * shortcuts across a phone, so it goes below the app's usual 14sp floor (to 11sp for chips and tile
 * labels). Sizes are in sp, so the system font size still scales them; the grids fall back to fewer
 * columns when the text grows (see [AdaptiveGrid]). Everything else in the app keeps the theme's scale.
 */
object DashboardText {
    private fun sans(size: Float, line: Float, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = Atkinson, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

    /** "Good Morning, Asha", "People": the page's serif title. */
    val greeting =
        TextStyle(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 25.sp,
            lineHeight = 31.sp,
            letterSpacing = (-0.01).em
        )
    val subtitle = sans(13.5f, 19f)
    val sectionTitle = sans(17f, 22f, FontWeight.Bold)
    val cardTitle = sans(15f, 20f, FontWeight.Bold)
    val link = sans(13f, 18f, FontWeight.Medium)
    val segment = sans(13f, 18f, FontWeight.Medium)
    val figure = sans(20f, 24f, FontWeight.Bold)
    val bigFigure = sans(24f, 28f, FontWeight.Bold)
    val label = sans(12f, 16f)
    val body = sans(13f, 18f)
    val bodyStrong = sans(13f, 18f, FontWeight.Bold)
    val small = sans(11.5f, 15f)
    val chip = sans(11f, 14f, FontWeight.Bold)
    val tile = sans(11f, 13.5f, FontWeight.Medium)
}

/** Horizontal page margin. */
val PagePadding = 16.dp

/** Corners of the cards and tiles. */
val CardShape = RoundedCornerShape(12.dp)
val TileShape = RoundedCornerShape(10.dp)

/** A section's bold title, read as a heading, with an optional blue link on the right ("View All ›"). */
@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    style: TextStyle = DashboardText.sectionTitle
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = style,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (action != null && onAction != null) LinkText(action, onAction)
    }
}

/** "View Report ›": blue words and a chevron, the whole of it the touch target. */
@Composable
fun LinkText(text: String, onClick: () -> Unit) {
    val blue = EchnoTheme.colors.info
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(start = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = DashboardText.link, color = blue, maxLines = 1)
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, modifier = Modifier.size(16.dp), tint = blue)
    }
}

/**
 * A small pill under a figure: [text] on a pale tint of [color], with an up or down arrow when it is a
 * change ([up] true or false), none when it is a plain fact.
 */
@Composable
fun FigureChip(text: String, color: Color, container: Color, modifier: Modifier = Modifier, up: Boolean? = null) {
    Surface(modifier = modifier, shape = RoundedCornerShape(6.dp), color = container, contentColor = color) {
        Row(
            Modifier.heightIn(min = 22.dp).padding(horizontal = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (up != null) {
                Icon(
                    painterResource(if (up) R.drawable.ic_trend_up else R.drawable.ic_trend_down),
                    contentDescription = null,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(text, style = DashboardText.chip, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * "Coming soon", sized for the dashboard's small type: stands where a figure would be, for one the
 * backend can't give yet. Not clickable. The design system's ComingSoonTag, at the dashboard's scale.
 */
@Composable
fun SmallComingSoonTag(modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(
            stringResource(R.string.coming_soon_title),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = DashboardText.chip,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/**
 * A rounded bar: [percent] of it filled with [color] on the grey track, [height] thick. The reference fills
 * the portfolio's bar navy and each project's green. TalkBack reads the percentage.
 */
@Composable
fun FillBar(percent: Int, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val fraction = percent.coerceIn(0, 100) / 100f
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) }
    ) {
        if (fraction > 0f) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(color))
        }
    }
}

/** A tinted square with an icon in it. */
@Composable
fun IconTile(icon: Int, container: Color, tint: Color, size: Dp, iconSize: Dp = size * 0.6f) {
    Surface(modifier = Modifier.size(size), shape = RoundedCornerShape(size * 0.22f), color = container, contentColor = tint) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
fun Chevron(size: Dp = 18.dp) {
    Icon(
        painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        modifier = Modifier.size(size),
        tint = MaterialTheme.colorScheme.onSurface
    )
}

// Cards and layout

/** A white card on the page, set off by the hairline. */
@Composable
fun WhiteCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Column { content() }
    }
}

/** A sentence in a white card, for a section with nothing to list. */
@Composable
fun NoteCard(text: String) {
    WhiteCard { CardNote(text) }
}

@Composable
fun CardNote(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        style = DashboardText.body,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** What failed, why, and Retry, in place of a section. */
@Composable
fun ErrorCard(title: String, message: String, onRetry: () -> Unit) {
    WhiteCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(
                    R.drawable.ic_warning,
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                    size = 36.dp,
                    iconSize = 20.dp
                )
                Text(title, style = DashboardText.cardTitle)
            }
            Text(message, style = DashboardText.body)
            OutlineButton(stringResource(R.string.action_retry), onClick = onRetry, height = 48.dp)
        }
    }
}

/** A spinner holding a section's place while it loads. */
@Composable
fun SectionLoading(height: Dp = 220.dp) {
    Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
    }
}

/**
 * Four across as in the design, while each card keeps room for its words at the user's text size;
 * otherwise two by two.
 */
@Composable
fun fourOrTwo(): (Dp) -> Int {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    return { width -> if ((width - 8.dp * 3) / 4 >= 82.dp * fontScale) 4 else 2 }
}

/**
 * [count] cells in rows of equal width and equal height, as many across as [columns] says for the width
 * available. A short last row keeps the cells' width, so they line up with the rows above.
 */
@Composable
fun AdaptiveGrid(columns: (Dp) -> Int, count: Int, gap: Dp, cell: @Composable (index: Int, modifier: Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = columns(maxWidth).coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            (0 until count).chunked(across).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { index -> cell(index, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Whole numbers grouped the way the device's language writes them ("2,840", "2.840"). */
@Composable
fun rememberNumberFormat(): NumberFormat = remember { NumberFormat.getIntegerInstance() }
