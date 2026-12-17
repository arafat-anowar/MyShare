package com.photosync.desktop.ui.components

import java.awt.BasicStroke
import java.awt.Color
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage
import javax.swing.SwingUtilities

/**
 * Manages the Windows system tray icon, menu (`Open`, `Pause sync`, `Exit`), and backup notifications.
 */
class SystemTrayController(
    private val onOpen: () -> Unit,
    private val onTogglePause: () -> Unit,
    private val onExit: () -> Unit,
) : AutoCloseable {

    private var trayIcon: TrayIcon? = null
    private var pauseMenuItem: MenuItem? = null

    fun install(initialPaused: Boolean = false): Boolean {
        if (!SystemTray.isSupported()) return false
        if (trayIcon != null) return true

        val openItem = MenuItem("Open").apply {
            addActionListener { onOpen() }
        }
        val pauseItem = MenuItem(pauseLabel(initialPaused)).apply {
            addActionListener { onTogglePause() }
        }
        val exitItem = MenuItem("Exit").apply {
            addActionListener { onExit() }
        }

        val popup = PopupMenu().apply {
            add(openItem)
            add(pauseItem)
            addSeparator()
            add(exitItem)
        }

        val icon = TrayIcon(createTrayImage(), "PhotoSync", popup).apply {
            isImageAutoSize = true
            addActionListener { onOpen() }
        }

        return runCatching {
            SwingUtilities.invokeLater {
                runCatching {
                    SystemTray.getSystemTray().add(icon)
                    trayIcon = icon
                    pauseMenuItem = pauseItem
                }
            }
            true
        }.getOrDefault(false)
    }

    fun updatePausedState(paused: Boolean) {
        val label = pauseLabel(paused)
        val tooltip = if (paused) "PhotoSync (Sync paused)" else "PhotoSync"
        SwingUtilities.invokeLater {
            pauseMenuItem?.label = label
            trayIcon?.toolTip = tooltip
        }
    }

    fun notifyBackupFinished(fileName: String) {
        showNotification("PhotoSync", "Backed up $fileName", TrayIcon.MessageType.INFO)
    }

    fun notifyBackupFailed(fileName: String, reason: String) {
        showNotification("PhotoSync backup failed", "$fileName: $reason", TrayIcon.MessageType.ERROR)
    }

    private fun showNotification(title: String, message: String, type: TrayIcon.MessageType) {
        val icon = trayIcon ?: return
        SwingUtilities.invokeLater {
            runCatching { icon.displayMessage(title, message, type) }
        }
    }

    override fun close() {
        val icon = trayIcon ?: return
        trayIcon = null
        pauseMenuItem = null
        SwingUtilities.invokeLater {
            runCatching { SystemTray.getSystemTray().remove(icon) }
        }
    }

    companion object {
        fun pauseLabel(paused: Boolean): String = if (paused) "Resume sync" else "Pause sync"

        fun createTrayImage(size: Int = 32): BufferedImage {
            val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            val g = image.createGraphics()
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g.color = Color(0x4D, 0x8D, 0xFF)
                g.fillRoundRect(2, 2, size - 4, size - 4, 8, 8)

                g.color = Color.WHITE
                g.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                g.drawRect(7, 8, size - 14, size - 16)
                g.drawLine(8, size - 10, size / 2 - 2, size / 2 + 1)
                g.drawLine(size / 2 - 2, size / 2 + 1, size / 2 + 2, size / 2 + 4)
                g.drawLine(size / 2 + 2, size / 2 + 4, size - 8, size / 2 - 1)
            } finally {
                g.dispose()
            }
            return image
        }
    }
}
