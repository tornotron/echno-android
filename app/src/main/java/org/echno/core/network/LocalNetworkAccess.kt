package org.echno.core.network

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import java.net.URI
import org.echno.BuildConfig

/**
 * Asks for access to the local network when this build's backend or Keycloak is there: the `dev` build,
 * unless `local.properties` points it elsewhere. From Android 17, requests to such an address (the
 * emulator's 10.0.2.2 included) time out until the user allows it. Other builds never ask, and don't
 * declare the permission.
 */
fun Activity.requestLocalNetworkAccess() {
    if (BuildConfig.FLAVOR != "dev" || Build.VERSION.SDK_INT < ANDROID_17) return
    if (!isOnLocalNetwork(BuildConfig.API_BASE_URL) && !isOnLocalNetwork(BuildConfig.AUTH_ISSUER)) return
    if (checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED) return
    requestPermissions(arrayOf(Manifest.permission.ACCESS_LOCAL_NETWORK), 0)
}

/** Plain HTTP is only ever used for a server nearby; `localhost` is the device itself (`adb reverse`), which needs no permission. */
internal fun isOnLocalNetwork(url: String): Boolean {
    val uri = URI(url)
    return uri.scheme == "http" && uri.host !in setOf("localhost", "127.0.0.1")
}

private const val ANDROID_17 = 37
