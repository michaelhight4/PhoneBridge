package dev.phonebridge.desktop.app

import java.nio.file.Path

/**
 * Registers (or removes) a per-user Windows Run entry so PhoneBridge, and therefore the public
 * tunnel, comes back after a reboot without the user opening the app by hand.
 */
object WindowsAutostart {
    const val VALUE_NAME = "PhoneBridge"

    fun apply(enabled: Boolean, executable: Path? = currentExecutable()) {
        if (!CloudflaredTunnel.isWindows()) return
        val exe = executable ?: return
        try {
            if (enabled) {
                val command = "\"${exe.toAbsolutePath()}\" --no-window"
                ProcessBuilder(
                    "reg", "add",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run",
                    "/v", VALUE_NAME,
                    "/t", "REG_SZ",
                    "/d", command,
                    "/f",
                ).start().waitFor()
            } else {
                ProcessBuilder(
                    "reg", "delete",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run",
                    "/v", VALUE_NAME,
                    "/f",
                ).start().waitFor()
            }
        } catch (_: Exception) {
            // Autostart is best-effort; the app still works when launched by hand.
        }
    }

    fun currentExecutable(): Path? {
        val command = ProcessHandle.current().info().command().orElse(null) ?: return null
        val path = Path.of(command)
        val name = path.fileName?.toString().orEmpty().lowercase()
        // `java` / `javaw` means a Gradle run, not the packaged app; skip autostart in that case.
        if (name == "java" || name == "java.exe" || name == "javaw.exe") return null
        return path
    }
}
