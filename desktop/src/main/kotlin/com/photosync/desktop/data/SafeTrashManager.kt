package com.photosync.desktop.data

import com.photosync.desktop.storage.BackupPathOrganizer
import com.photosync.desktop.storage.ThumbnailGenerator
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import kotlin.math.ceil

/**
 * Coordinates safe PC-only soft delete into a 30-day Trash staging area.
 * Moving to or permanently deleting from PC Trash never deletes files on any phone.
 */
class SafeTrashManager(
    private val mediaRepository: MediaRepository,
    private val backupRootProvider: () -> Path,
    private val thumbnailGenerator: ThumbnailGenerator? = null,
) {
    suspend fun moveToTrash(
        mediaIds: Collection<String>,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        if (mediaIds.isEmpty()) return 0
        val entities = mediaRepository.findTrashedOrActiveByIds(mediaIds.toList())
            .filter { it.trashedAtMillis == null }
        if (entities.isEmpty()) return 0

        val trashDir = backupRootProvider().resolve(TRASH_FOLDER_NAME)
        var moved = 0
        for (entity in entities) {
            val originalPath = Paths.get(entity.storedFilePath)
            val safeName = BackupPathOrganizer.sanitizeFileName("${entity.id}_${entity.fileName}")
            val stagedPath = trashDir.resolve(safeName)
            if (Files.isRegularFile(originalPath)) {
                Files.createDirectories(stagedPath.parent)
                Files.move(originalPath, stagedPath, StandardCopyOption.REPLACE_EXISTING)
            }
            mediaRepository.markTrashed(
                id = entity.id,
                trashedAtMillis = nowMillis,
                originalPath = entity.storedFilePath,
                stagedPath = if (Files.exists(stagedPath)) stagedPath.toString() else entity.storedFilePath,
            )
            moved++
        }
        return moved
    }

    suspend fun restoreFromTrash(mediaIds: Collection<String>): Int {
        if (mediaIds.isEmpty()) return 0
        val entities = mediaRepository.findTrashedOrActiveByIds(mediaIds.toList())
            .filter { it.trashedAtMillis != null }
        if (entities.isEmpty()) return 0

        var restored = 0
        for (entity in entities) {
            val currentPath = Paths.get(entity.storedFilePath)
            val desiredOriginal = Paths.get(entity.trashOriginalPath ?: entity.storedFilePath)
            val restoredPath = if (Files.isRegularFile(currentPath)) {
                moveConflictFree(currentPath, desiredOriginal)
            } else {
                desiredOriginal
            }
            mediaRepository.restoreFromTrash(entity.id, restoredPath.toString())
            restored++
        }
        return restored
    }

    suspend fun permanentlyDelete(mediaIds: Collection<String>): Int {
        if (mediaIds.isEmpty()) return 0
        val entities = mediaRepository.findTrashedOrActiveByIds(mediaIds.toList())
        if (entities.isEmpty()) return 0

        val deletedIds = mutableListOf<String>()
        for (entity in entities) {
            runCatching { Files.deleteIfExists(Paths.get(entity.storedFilePath)) }
            thumbnailGenerator?.let { generator ->
                runCatching { Files.deleteIfExists(generator.thumbnailPathFor(entity.id)) }
            }
            deletedIds.add(entity.id)
        }
        mediaRepository.deleteByIds(deletedIds)
        return deletedIds.size
    }

    suspend fun purgeExpired(nowMillis: Long = System.currentTimeMillis()): Int {
        val cutoffMillis = nowMillis - RETENTION_MILLIS
        val expired = mediaRepository.listExpiredTrash(cutoffMillis)
        if (expired.isEmpty()) return 0
        return permanentlyDelete(expired.map { it.item.record.id })
    }

    suspend fun emptyTrash(): Int {
        val allTrashed = mediaRepository.listTrashedMedia()
        if (allTrashed.isEmpty()) return 0
        return permanentlyDelete(allTrashed.map { it.item.record.id })
    }

    private fun moveConflictFree(source: Path, desiredTarget: Path): Path {
        val parent = desiredTarget.parent ?: backupRootProvider()
        Files.createDirectories(parent)
        val fileName = desiredTarget.fileName.toString()
        val (baseName, extension) = BackupPathOrganizer.splitNameAndExtension(fileName)
        var attempt = 0
        while (true) {
            val candidateName = if (attempt == 0) fileName else "$baseName ($attempt)$extension"
            val candidate = parent.resolve(candidateName)
            if (!Files.exists(candidate)) {
                try {
                    return Files.move(source, candidate)
                } catch (_: FileAlreadyExistsException) {
                    // Retry with next numeric suffix
                }
            }
            attempt++
        }
    }

    companion object {
        const val TRASH_FOLDER_NAME = ".photosync-trash"
        const val RETENTION_DAYS = 30L
        const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        const val RETENTION_MILLIS = RETENTION_DAYS * MILLIS_PER_DAY

        fun daysRemaining(trashedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
            val expiresAt = trashedAtMillis + RETENTION_MILLIS
            val remaining = (expiresAt - nowMillis).coerceAtLeast(0L)
            return ceil(remaining.toDouble() / MILLIS_PER_DAY.toDouble()).toInt().coerceIn(0, RETENTION_DAYS.toInt())
        }
    }
}
