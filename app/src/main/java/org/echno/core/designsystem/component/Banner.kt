package org.echno.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.echno.core.designsystem.theme.EchnoTheme

/** A sentence on a pale tint: green for good news, amber for a warning, red for a problem. TalkBack announces it. */
@Composable
fun Banner(text: String, kind: BannerKind, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null) {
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

enum class BannerKind { Good, Warning, Problem }
