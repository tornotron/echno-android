package org.echno.feature.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import org.echno.R
import org.echno.core.designsystem.theme.Atkinson
import org.echno.core.designsystem.theme.EchnoTheme

/**
 * The dashboard's own type scale, set to the reference design. The dashboard packs four figures and five
 * shortcuts across a phone, so it goes below the app's usual 14sp floor (to 11sp for chips and tile
 * labels). Sizes are in sp, so the system font size still scales them; the grids fall back to fewer
 * columns when the text grows (see [AdaptiveGrid]). Everything else in the app keeps the theme's scale.
 */
internal object HomeText {
    private fun sans(size: Float, line: Float, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = Atkinson, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

    /** "Good Morning, Asha": the page's serif title. */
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
internal val PagePadding = 16.dp

/** Corners of the cards and tiles. */
internal val CardShape = RoundedCornerShape(12.dp)
internal val TileShape = RoundedCornerShape(10.dp)

/** A section's bold title, read as a heading, with an optional blue link on the right ("View All ›"). */
@Composable
internal fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    style: TextStyle = HomeText.sectionTitle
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
internal fun LinkText(text: String, onClick: () -> Unit) {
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
        Text(text, style = HomeText.link, color = blue, maxLines = 1)
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, modifier = Modifier.size(16.dp), tint = blue)
    }
}

/**
 * A small pill under a figure: [text] on a pale tint of [color], with an up or down arrow when it is a
 * change ([up] true or false), none when it is a plain fact.
 */
@Composable
internal fun FigureChip(text: String, color: Color, container: Color, modifier: Modifier = Modifier, up: Boolean? = null) {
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
            Text(text, style = HomeText.chip, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * "Coming soon", sized for the dashboard's small type: stands where a figure would be, for one the
 * backend can't give yet. Not clickable. The design system's ComingSoonTag, at the dashboard's scale.
 */
@Composable
internal fun SmallComingSoonTag(modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(
            stringResource(R.string.coming_soon_title),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = HomeText.chip,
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
internal fun FillBar(percent: Int, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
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
internal fun IconTile(icon: Int, container: Color, tint: Color, size: Dp, iconSize: Dp = size * 0.6f) {
    Surface(modifier = Modifier.size(size), shape = RoundedCornerShape(size * 0.22f), color = container, contentColor = tint) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
internal fun Chevron(size: Dp = 18.dp) {
    Icon(
        painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        modifier = Modifier.size(size),
        tint = MaterialTheme.colorScheme.onSurface
    )
}
