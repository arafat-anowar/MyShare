package com.photosync.android.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Checks whether the app has permission to communicate over the local network.
 * Enforced at runtime starting on Android 17 (API 37).
 */
object LocalNetworkPermission {
    private const val ANDROID_17_API_LEVEL = 37

    fun requiredRuntimePermission(): String? =
        if (Build.VERSION.SDK_INT >= ANDROID_17_API_LEVEL) {
            Manifest.permission.ACCESS_LOCAL_NETWORK
        } else {
            null
        }

    fun isGranted(context: Context): Boolean {
        val permission = requiredRuntimePermission() ?: return true
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }
}
