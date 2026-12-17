package com.photosync.android

import android.app.Application
import com.photosync.android.data.CustomAlbumRepository
import com.photosync.android.data.PhotoSyncDatabase
import com.photosync.android.data.SyncRepository
import com.photosync.android.media.GpsCoordinateExtractor
import com.photosync.android.media.MediaRestoreManager
import com.photosync.android.media.MediaStoreScanner
import com.photosync.android.network.MdnsDiscoveryManager
import com.photosync.android.network.UploadClient
import com.photosync.android.pairing.ConnectionMonitor
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.DeviceCredentialStore
import com.photosync.android.sync.BackupEngine
import com.photosync.android.sync.ResumableUploader
import com.photosync.android.sync.SyncController
import com.photosync.android.sync.SyncPreferencesStore

/**
 * Application entry point holding shared repositories for PhotoSync Android.
 */
class PhotoSyncApp : Application() {
    val credentialStore: DeviceCredentialStore by lazy {
        DeviceCredentialStore.create(this)
    }

    val mdnsDiscoveryManager: MdnsDiscoveryManager by lazy {
        MdnsDiscoveryManager(this)
    }

    val pairingRepository: PairingRepository by lazy {
        PairingRepository(
            credentialStore = credentialStore,
            mdnsDiscovery = mdnsDiscoveryManager,
        )
    }

    val connectionMonitor: ConnectionMonitor by lazy {
        ConnectionMonitor(pairingRepository = pairingRepository)
    }

    val database: PhotoSyncDatabase by lazy {
        PhotoSyncDatabase.getInstance(this)
    }

    val mediaStoreScanner: MediaStoreScanner by lazy {
        MediaStoreScanner(this)
    }

    val syncRepository: SyncRepository by lazy {
        SyncRepository(
            syncMediaDao = database.syncMediaDao(),
            albumSelectionDao = database.albumSelectionDao(),
        )
    }

    val customAlbumRepository: CustomAlbumRepository by lazy {
        CustomAlbumRepository(
            customAlbumDao = database.customAlbumDao(),
        )
    }

    val preferencesStore: SyncPreferencesStore by lazy {
        SyncPreferencesStore.create(this)
    }

    val uploadClient: UploadClient by lazy {
        UploadClient()
    }

    val mediaRestoreManager: MediaRestoreManager by lazy {
        MediaRestoreManager(
            context = this,
            uploadClient = uploadClient,
        )
    }

    val resumableUploader: ResumableUploader by lazy {
        ResumableUploader(
            syncRepository = syncRepository,
            uploadClient = uploadClient,
            streamOpener = mediaStoreScanner::openOriginalInputStream,
        )
    }

    val backupEngine: BackupEngine by lazy {
        BackupEngine(
            mediaScanner = { includeVideos, sinceSeconds ->
                mediaStoreScanner.scanMedia(
                    includeVideos = includeVideos,
                    sinceModifiedSeconds = sinceSeconds,
                )
            },
            syncRepository = syncRepository,
            pairingRepository = pairingRepository,
            preferencesStore = preferencesStore,
            uploadClient = uploadClient,
            resumableUploader = resumableUploader,
            locationExtractor = { entity ->
                GpsCoordinateExtractor.extractFromMedia(this, mediaStoreScanner, entity)
            },
        )
    }

    val syncController: SyncController by lazy {
        SyncController(
            context = this,
            preferencesStore = preferencesStore,
            syncRepository = syncRepository,
        )
    }
}
