package org.echno.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.echno.R
import org.echno.core.network.AppError

/**
 * The sentence shown for each kind of failure, so every screen words errors the same way.
 * Server-provided detail is not shown: it's written for developers and isn't translated.
 */
@StringRes
fun AppError.messageRes(): Int = when (this) {
    AppError.Network -> R.string.error_network
    AppError.Timeout -> R.string.error_timeout
    AppError.Unauthorized -> R.string.error_unauthorized
    is AppError.Forbidden -> R.string.error_forbidden
    is AppError.NotFound -> R.string.error_not_found
    is AppError.Validation -> R.string.error_validation
    is AppError.Conflict -> R.string.error_conflict
    is AppError.RateLimited -> R.string.error_rate_limited
    is AppError.Server -> R.string.error_server
    is AppError.Unknown -> R.string.error_unknown
}

/**
 * The backend's own words for a refusal when it gave them ("A photo is required…", "Your roles may not
 * assign…"), else the app's. For screens where what is refused depends on how the organization is set up,
 * which only the backend's words explain.
 */
@Composable
fun AppError.explained(): String {
    val detail =
        when (this) {
            is AppError.Validation -> detail
            is AppError.Conflict -> detail
            is AppError.Forbidden -> detail
            is AppError.NotFound -> detail
            else -> null
        }
    return detail?.trim()?.takeIf { it.isNotEmpty() } ?: stringResource(messageRes())
}
