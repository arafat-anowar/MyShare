package com.photosync.android.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Granular media library access level across Android OS versions.
 */
enum class MediaAccessLevel {
    Full,
    PartialSelected,
    Denied,
}

/**
 * Resolves required runtime permissions and evaluates current media access level.
 */
object MediaPermissions {
    private const val ANDROID_17_API_LEVEL = 37

    fun requiredPermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> = buildList {
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.READ_MEDIA_VIDEO)
            if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            }
            add(Manifest.permission.ACCESS_MEDIA_LOCATION)
            add(Manifest.permission.POST_NOTIFICATIONS)
            if (sdkInt >= ANDROID_17_API_LEVEL) {
                add(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
            if (sdkInt >= Build.VERSION_CODES.Q) {
                add(Manifest.permission.ACCESS_MEDIA_LOCATION)
            }
        }
    }

    fun evaluateAccessLevel(
        sdkInt: Int = Build.VERSION.SDK_INT,
        isGranted: (String) -> Boolean,
    ): MediaAccessLevel = when {
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
            val hasFull = isGranted(Manifest.permission.READ_MEDIA_IMAGES) ||
                isGranted(Manifest.permission.READ_MEDIA_VIDEO)
            when {
                hasFull -> MediaAccessLevel.Full
                isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ->
                    MediaAccessLevel.PartialSelected
                else -> MediaAccessLevel.Denied
            }
        }
        sdkInt >= Build.VERSION_CODES.TIRAMISU -> {
            val hasFull = isGranted(Manifest.permission.READ_MEDIA_IMAGES) ||
                isGranted(Manifest.permission.READ_MEDIA_VIDEO)
            if (hasFull) MediaAccessLevel.Full else MediaAccessLevel.Denied
        }
        else -> {
            if (isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                MediaAccessLevel.Full
            } else {
                MediaAccessLevel.Denied
            }
        }
    }

    fun currentAccessLevel(context: Context): MediaAccessLevel =
        evaluateAccessLevel { permission ->
            ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED
        }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
