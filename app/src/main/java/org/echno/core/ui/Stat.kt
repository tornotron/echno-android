package org.echno.core.ui

import org.echno.core.network.ApiResult
import org.echno.core.network.AppError

/**
 * A figure on a dashboard that loads on its own, so one that fails leaves the others standing. Home and
 * People draw each of their figures from one of these.
 */
sealed interface Stat<out T> {
    data object Loading : Stat<Nothing>

    data class Ready<out T>(val value: T) : Stat<T>

    /** 403: the user's role doesn't cover it, or the module is switched off for the organization. */
    data object NoAccess : Stat<Nothing>

    data class Failed(val error: AppError) : Stat<Nothing>
}

/**
 * The figure after a load: the new value; 403 as [Stat.NoAccess]; any other failure as [Stat.Failed],
 * unless [keep] (a refresh) and a value is already shown, which then stays.
 */
fun <T> Stat<T>.after(result: ApiResult<T>, keep: Boolean): Stat<T> = when (result) {
    is ApiResult.Success -> Stat.Ready(result.data)
    is ApiResult.Failure ->
        when {
            result.error is AppError.Forbidden -> Stat.NoAccess
            keep && this is Stat.Ready -> this
            else -> Stat.Failed(result.error)
        }
}
