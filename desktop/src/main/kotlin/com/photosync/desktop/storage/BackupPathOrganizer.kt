package com.photosync.desktop.storage

import com.photosync.shared.protocol.UploadInitRequest
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * Sanitizes uploaded file names and organizes files into `YYYY/MM/` folders under the backup root.
 */
object BackupPathOrganizer {

    private val MOVE_LOCK = Any()

    private val WINDOWS_RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )

    private val INVALID_WINDOWS_CHARS = Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]")

    fun sanitizeFileName(rawName: String): String {
        val leaf = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
        val replaced = INVALID_WINDOWS_CHARS.replace(leaf, "_")
            .trim()
            .trimEnd('.', ' ')
        if (replaced.isEmpty() || replaced == "." || replaced == "..") {
            return "photo_${System.currentTimeMillis()}"
        }
        val base = replaced.substringBeforeLast('.')
        return if (base.uppercase(Locale.US) in WINDOWS_RESERVED_NAMES) {
            "_$replaced"
        } else {
            replaced
        }
    }

    fun yearMonthSegments(
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Pair<String, String> {
        val safeTimestamp = if (timestampMillis > 0L) timestampMillis else System.currentTimeMillis()
        val date = Instant.ofEpochMilli(safeTimestamp).atZone(zoneId)
        val year = String.format(Locale.US, "%04d", date.year)
        val month = String.format(Locale.US, "%02d", date.monthValue)
        return year to month
    }

    fun resolveSafeTarget(
        backupRoot: Path,
        year: String,
        month: String,
        sanitizedFileName: String,
    ): Path {
        require(year.length == 4 && year.all { it.isDigit() }) { "Invalid year segment: $year" }
        require(month.length == 2 && month.all { it.isDigit() }) { "Invalid month segment: $month" }
        val normalizedRoot = backupRoot.toAbsolutePath().normalize()
        val targetDir = normalizedRoot.resolve(year).resolve(month).normalize()
        require(targetDir != normalizedRoot && targetDir.startsWith(normalizedRoot)) {
            "Path traversal rejected for directory: $targetDir"
        }
        val targetFile = targetDir.resolve(sanitizedFileName).normalize()
        require(targetFile.parent == targetDir && targetFile.startsWith(targetDir)) {
            "Path traversal rejected for file: $targetFile"
        }
        return targetFile
    }

    fun splitNameAndExtension(fileName: String): Pair<String, String> {
        val dotIndex = fileName.lastIndexOf('.')
        return if (dotIndex > 0 && dotIndex < fileName.length - 1) {
            fileName.substring(0, dotIndex) to fileName.substring(dotIndex)
        } else {
            fileName to ""
        }
    }

    /**
     * Moves [tempFile] into [targetDir] without ever overwriting an existing file.
     * Conflicts are renamed as `name (1).ext`, `name (2).ext`, and so on.
     */
    fun moveWithoutOverwrite(
        tempFile: Path,
        backupRoot: Path,
        year: String,
        month: String,
        sanitizedFileName: String,
    ): Path {
        val (baseName, extension) = splitNameAndExtension(sanitizedFileName)
        synchronized(MOVE_LOCK) {
            var attempt = 0
            while (true) {
                val candidateName = if (attempt == 0) {
                    sanitizedFileName
                } else {
                    "$baseName ($attempt)$extension"
                }
                val candidate = resolveSafeTarget(backupRoot, year, month, candidateName)
                Files.createDirectories(candidate.parent)
                if (!Files.exists(candidate)) {
                    try {
                        Files.move(tempFile, candidate)
                        return candidate
                    } catch (_: FileAlreadyExistsException) {
                        // Retry with next numeric suffix
                    }
                }
                attempt++
            }
        }
    }
}

class YearMonthDestinationMover(
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : UploadDestinationMover {

    override fun finalizeToLibrary(
        tempFile: Path,
        backupRoot: Path,
        init: UploadInitRequest,
    ): Triple<Path, String, Long?> {
        val exifTakenAt = if (init.takenAtMillis == null && init.mimeType.startsWith("image/", ignoreCase = true)) {
            MediaMetadataPreserver.extractExifTakenAtMillis(tempFile, zoneId)
        } else {
            null
        }
        val effectiveTakenAt = init.takenAtMillis ?: exifTakenAt
        val effectiveTimestamp = effectiveTakenAt ?: init.modifiedAtMillis
        val (year, month) = BackupPathOrganizer.yearMonthSegments(effectiveTimestamp, zoneId)
        val safeName = BackupPathOrganizer.sanitizeFileName(init.fileName)
        val target = BackupPathOrganizer.moveWithoutOverwrite(
            tempFile = tempFile,
            backupRoot = backupRoot,
            year = year,
            month = month,
            sanitizedFileName = safeName,
        )
        MediaMetadataPreserver.applyFileTimestamps(target, effectiveTimestamp)
        val relative = "$year/$month/${target.fileName}"
        return Triple(target, relative, effectiveTakenAt)
    }
}
