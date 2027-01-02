package org.echno.core.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import org.echno.R
import timber.log.Timber

/** Opens a link in whatever app handles it, usually the browser, and says so when there is none. */
@Composable
fun rememberLinkOpener(): (String) -> Unit {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    return remember(context, uriHandler) {
        { url ->
            try {
                uriHandler.openUri(url)
            } catch (e: IllegalArgumentException) {
                // The exception quotes the link, and an attachment's is signed, so neither is logged.
                Timber.w("No app to open a link")
                context.showNoAppMessage()
            }
        }
    }
}

/** A toast, because the tap leads out of the app: there is no state of the screen's own to show it in. */
internal fun Context.showNoAppMessage() {
    Toast.makeText(this, R.string.error_no_app_to_open, Toast.LENGTH_LONG).show()
}
