package com.photosync.android

import android.app.Application
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.DeviceCredentialStore

/**
 * Application entry point holding shared repositories for PhotoSync Android.
 */
class PhotoSyncApp : Application() {
    val credentialStore: DeviceCredentialStore by lazy {
        DeviceCredentialStore.create(this)
    }

    val pairingRepository: PairingRepository by lazy {
        PairingRepository(credentialStore)
    }
}
