package com.photosync.desktop

import com.photosync.shared.protocol.ProtocolConstants

/**
 * Core desktop application metadata and window constraints from design-pc.md.
 */
object DesktopAppConfig {
    const val APP_NAME = "PhotoSync"
    const val APP_VERSION = "5.1"
    const val MIN_WINDOW_WIDTH = 800
    const val MIN_WINDOW_HEIGHT = 600
    const val DEFAULT_WINDOW_WIDTH = 1120
    const val DEFAULT_WINDOW_HEIGHT = 720
    val protocolVersion: Int = ProtocolConstants.PROTOCOL_VERSION
}
