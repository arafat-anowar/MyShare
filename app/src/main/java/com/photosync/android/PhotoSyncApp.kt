package com.photosync.android

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import com.photosync.android.ai.AiJobManager
import com.photosync.android.ai.AiStudioClient
import com.photosync.android.data.CustomAlbumRepository
import com.photosync.android.data.FaceClusterRepository
import com.photosync.android.data.PhotoSyncDatabase
import com.photosync.android.data.SyncRepository
import com.photosync.android.editor.EditorImageExporter
import com.photosync.android.media.GpsCoordinateExtractor
import com.photosync.android.media.MediaRestoreManager
import com.photosync.android.media.MediaStoreScanner
import com.photosync.android.network.MdnsDiscoveryManager
import com.photosync.android.network.UploadClient
import com.photosync.android.pairing.ConnectionMonitor
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.DeviceCredentialStore
import com.photosync.android.smart.SmartMediaAnalyzer
import com.photosync.android.sync.BackupEngine
import com.photosync.android.sync.ResumableUploader
import com.photosync.android.sync.SyncController
import com.photosync.android.sync.SyncPreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Application entry point holding shared repositories and a tuned Coil 3 [ImageLoader].
 */
class PhotoSyncApp : Application(), SingletonImageLoader.Factory {

    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .coroutineContext(Dispatchers.IO.limitedParallelism(4))
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("photosync_image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .crossfade(false)
            .build()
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

    val editorImageExporter: EditorImageExporter by lazy {
        EditorImageExporter(
            context = this,
            mediaStoreScanner = mediaStoreScanner,
        )
    }

    val appScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    val aiStudioClient: AiStudioClient by lazy {
        AiStudioClient()
    }

    val aiJobManager: AiJobManager by lazy {
        AiJobManager(
            context = this,
            aiJobDao = database.aiJobDao(),
            aiStudioClient = aiStudioClient,
            editorImageExporter = editorImageExporter,
            coroutineScope = appScope,
        )
    }

    val resumableUploader: ResumableUploader by lazy {
        ResumableUploader(
            syncRepository = syncRepository,
            uploadClient = uploadClient,
            streamOpener = mediaStoreScanner::openOriginalInputStream,
        )
    }

    val faceClusterRepository: FaceClusterRepository by lazy {
        FaceClusterRepository(database.faceClusterDao())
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
            smartAnalyzer = { entity ->
                SmartMediaAnalyzer.analyze(this, mediaStoreScanner, entity)
            },
            faceClusterRepository = faceClusterRepository,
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
