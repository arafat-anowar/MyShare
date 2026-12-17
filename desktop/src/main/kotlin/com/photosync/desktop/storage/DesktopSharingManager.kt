package com.photosync.desktop.storage

import com.photosync.desktop.data.LibraryMediaItem
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.FileTime
import javax.imageio.ImageIO

data class SharingOutcome(
    val copiedCount: Int,
    val skippedCount: Int,
    val message: String,
)

data class ExportOutcome(
    val exportedFiles: List<Path>,
    val skippedCount: Int,
    val message: String,
)

/**
 * Clipboard Transferable exposing a list of files for Explorer/chat drop targets and,
 * when [singleImage] is provided, an inline bitmap for image-paste targets.
 */
class MediaClipboardTransferable(
    private val files: List<File>,
    private val singleImage: Image? = null,
) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> =
        if (singleImage != null) {
            arrayOf(DataFlavor.javaFileListFlavor, DataFlavor.imageFlavor)
        } else {
            arrayOf(DataFlavor.javaFileListFlavor)
        }

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = when (flavor) {
        DataFlavor.javaFileListFlavor -> true
        DataFlavor.imageFlavor -> singleImage != null
        else -> false
    }

    override fun getTransferData(flavor: DataFlavor): Any = when (flavor) {
        DataFlavor.javaFileListFlavor -> files
        DataFlavor.imageFlavor -> singleImage ?: throw UnsupportedFlavorException(flavor)
        else -> throw UnsupportedFlavorException(flavor)
    }
}

/**
 * Desktop sharing helper providing multi-file clipboard copy and conflict-free folder export.
 */
object DesktopSharingManager {

    fun buildTransferable(items: List<LibraryMediaItem>): Pair<MediaClipboardTransferable?, Int> {
        val existingFiles = mutableListOf<File>()
        var skipped = 0
        for (item in items) {
            val path = Paths.get(item.record.storedFilePath)
            if (Files.isRegularFile(path)) {
                existingFiles.add(path.toFile())
            } else {
                skipped++
            }
        }
        if (existingFiles.isEmpty()) return null to skipped

        val singleImage = if (existingFiles.size == 1 && !items.first().isVideo) {
            runCatching { ImageIO.read(existingFiles.first()) }.getOrNull()
        } else {
            null
        }
        return MediaClipboardTransferable(existingFiles, singleImage) to skipped
    }

    fun copyToClipboard(items: List<LibraryMediaItem>): SharingOutcome {
        val (transferable, skipped) = buildTransferable(items)
        if (transferable == null) {
            return SharingOutcome(
                copiedCount = 0,
                skippedCount = skipped,
                message = "No available files found on disk to copy.",
            )
        }
        return runCatching {
            val clipboard = Toolkit.getDefaultToolkit().systemClipboard
            clipboard.setContents(transferable, null)
            val copiedCount = (transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).size
            val suffix = if (skipped > 0) " ($skipped unavailable skipped)" else ""
            SharingOutcome(
                copiedCount = copiedCount,
                skippedCount = skipped,
                message = if (copiedCount == 1) {
                    "Copied 1 item to clipboard$suffix."
                } else {
                    "Copied $copiedCount items to clipboard$suffix."
                },
            )
        }.getOrElse { err ->
            SharingOutcome(
                copiedCount = 0,
                skippedCount = items.size,
                message = "Clipboard unavailable: ${err.message ?: "error"}",
            )
        }
    }

    fun exportToFolder(
        items: List<LibraryMediaItem>,
        destinationDir: Path,
    ): ExportOutcome {
        if (items.isEmpty()) {
            return ExportOutcome(emptyList(), 0, "No items selected to export.")
        }
        Files.createDirectories(destinationDir)
        val exported = mutableListOf<Path>()
        var skipped = 0
        for (item in items) {
            val source = Paths.get(item.record.storedFilePath)
            if (!Files.isRegularFile(source)) {
                skipped++
                continue
            }
            val safeName = BackupPathOrganizer.sanitizeFileName(item.record.fileName)
            val target = copyUniqueDestination(source, destinationDir, safeName)
            runCatching {
                Files.setLastModifiedTime(target, FileTime.fromMillis(item.effectiveTimestampMillis))
            }
            exported.add(target)
        }
        val msg = when {
            exported.isEmpty() -> "No available files found on disk to export."
            exported.size == 1 -> "Exported 1 file to ${destinationDir.fileName ?: destinationDir}."
            else -> "Exported ${exported.size} files to ${destinationDir.fileName ?: destinationDir}."
        }
        return ExportOutcome(exportedFiles = exported, skippedCount = skipped, message = msg)
    }

    private fun copyUniqueDestination(source: Path, dir: Path, sanitizedFileName: String): Path {
        val (baseName, extension) = BackupPathOrganizer.splitNameAndExtension(sanitizedFileName)
        var attempt = 0
        while (true) {
            val candidateName = if (attempt == 0) sanitizedFileName else "$baseName ($attempt)$extension"
            val candidate = dir.resolve(candidateName).normalize()
            if (!Files.exists(candidate)) {
                try {
                    return Files.copy(source, candidate, StandardCopyOption.COPY_ATTRIBUTES)
                } catch (_: FileAlreadyExistsException) {
                    // Try next numeric suffix
                }
            }
            attempt++
        }
    }
}
