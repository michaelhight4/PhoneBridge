package dev.phonebridge.desktop.ui

import dev.phonebridge.core.model.PermissionLevel

object PermissionCopy {
    fun label(level: PermissionLevel): String = when (level) {
        PermissionLevel.VIEW -> "Look only"
        PermissionLevel.CONTROL -> "Look and control"
        PermissionLevel.FULL -> "Full control"
    }

    fun detail(level: PermissionLevel): String = when (level) {
        PermissionLevel.VIEW -> "See the screen and read notifications"
        PermissionLevel.CONTROL -> "Also tap, type and open apps"
        PermissionLevel.FULL -> "Also install apps, change settings, run commands and manage files"
    }
}
