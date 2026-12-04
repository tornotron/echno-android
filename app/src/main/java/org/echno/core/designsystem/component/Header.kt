package org.echno.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.echno.R
import org.echno.core.designsystem.theme.Atkinson
import org.echno.core.designsystem.theme.EchnoTheme

// The top of every screen sits on the page itself, with no band behind it: the echno mark and
// whatever the screen offers on the right (the account), then the page title in serif, a back
// arrow before it on a screen opened from another, and a muted line under it.

/** The echno mark and wordmark on the left, [actions] on the right. Padded below the status bar. */
@Composable
fun BrandBar(modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier = modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandLogo(Modifier.weight(1f))
        actions()
    }
}

/**
 * The "e" mark on a white tile, then the wordmark. The artwork has a white background of its own,
 * so the tile keeps it tidy on the grey ground and lets it show in the dark theme. TalkBack reads
 * it once, as "Echno".
 */
@Composable
fun BrandLogo(modifier: Modifier = Modifier) {
    val name = stringResource(R.string.splash_logo_description)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = name },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = MaterialTheme.shapes.extraSmall,
            color = Color.White,
            border = if (isSystemInDarkTheme()) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Image(painterResource(R.drawable.echno_mark), contentDescription = null, modifier = Modifier.padding(4.dp))
        }
        Text(
            name.lowercase(),
            fontFamily = Atkinson,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            color = EchnoTheme.colors.brand
        )
    }
}

/**
 * The header of a screen: the [BrandBar] with its [actions], then the [title] as the page's heading
 * and the [subtitle] under it. [onBack] puts a back arrow before the title, for a screen opened on
 * top of another. [content] goes below, still part of the header (an identity card, filters).
 */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    Column(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BrandBar(actions = actions)
        Row(verticalAlignment = Alignment.Top) {
            if (onBack != null) {
                // Pulled left so the arrow, not its touch area, lines up with the logo above it.
                BackButton(onBack, Modifier.offset(x = (-12).dp))
            }
            PageTitle(title, subtitle, Modifier.weight(1f).padding(top = if (onBack != null) 4.dp else 0.dp))
        }
        content?.invoke(this)
    }
}

/**
 * The header of a focused page (a form). [compact] is the phone version, the brand bar over a back
 * arrow and the title; otherwise (tablets) a labelled "Cancel"-style pill sits beside the title.
 * [subtitle] goes under the title.
 */
@Composable
fun PageHeader(
    title: String,
    backLabel: String,
    backIcon: Painter,
    onBack: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    if (compact) {
        Column(
            modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrandBar()
            Row(verticalAlignment = Alignment.Top) {
                BackButton(onBack, Modifier.offset(x = (-12).dp), label = backLabel, icon = backIcon)
                PageTitle(title, subtitle, Modifier.weight(1f).padding(top = 4.dp))
            }
        }
    } else {
        Column(
            modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            BrandBar()
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                HeaderPillButton(backLabel, backIcon, onClick = onBack)
                PageTitle(title, subtitle, Modifier.weight(1f))
            }
        }
    }
}

/** A back arrow: an icon to the eye, [label] ("Back") to TalkBack. Mirrored in right-to-left languages. */
@Composable
fun BackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.action_back),
    icon: Painter = painterResource(R.drawable.ic_arrow_back)
) {
    IconButton(onClick = onBack, modifier = modifier.size(48.dp)) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onBackground)
    }
}

/** A labelled pill for an action in a header ("Sign Out", "Cancel"): white, a grey hairline, navy text. */
@Composable
fun HeaderPillButton(text: String, icon: Painter, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors =
        ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.primary
        ),
        contentPadding = PaddingValues(start = 12.dp, end = 16.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun PageTitle(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF5F7FB)
@Composable
private fun ScreenHeaderPreview() {
    EchnoTheme {
        ScreenHeader(title = "Projects", actions = { HeaderPillButton("Sign Out", painterResource(R.drawable.ic_sign_out), onClick = {}) })
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF5F7FB)
@Composable
private fun ScreenHeaderBackPreview() {
    EchnoTheme {
        ScreenHeader(title = "Tower B, Riverside Residences", subtitle = "Residential · Kochi, Kerala", onBack = {})
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF5F7FB)
@Composable
private fun PageHeaderPreview() {
    EchnoTheme {
        PageHeader(
            title = "Create Account",
            backLabel = "Back",
            backIcon = painterResource(R.drawable.ic_arrow_back),
            onBack = {},
            compact = true
        )
    }
}
