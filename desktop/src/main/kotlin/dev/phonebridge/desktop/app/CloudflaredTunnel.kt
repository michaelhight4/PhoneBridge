package dev.phonebridge.desktop.app

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Pulls a public HTTPS origin out of cloudflared's log lines. */
object CloudflaredUrlParser {
    private val TRY_CLOUDFLARE = Regex("""https://[a-z0-9-]+\.trycloudflare\.com""", RegexOption.IGNORE_CASE)
    private val ANY_HTTPS = Regex("""https://[a-zA-Z0-9._:-]+""")

    fun parseHttpsUrl(text: String): String? {
        TRY_CLOUDFLARE.find(text)?.value?.let { return it.trimEnd('/') }
        val generic = ANY_HTTPS.find(text)?.value?.trimEnd('/') ?: return null
        val host = generic.removePrefix("https://").substringBefore('/').substringBefore(':').lowercase()
        if (host == "127.0.0.1" || host == "localhost" || host.startsWith("127.")) return null
        return generic
    }

    fun toWss(httpsUrl: String): String {
        val trimmed = httpsUrl.trim().trimEnd('/')
        return when {
            trimmed.startsWith("wss://") -> trimmed
            trimmed.startsWith("https://") -> "wss://" + trimmed.removePrefix("https://")
            else -> trimmed
        }
    }
}

/**
 * Starts and supervises a `cloudflared` quick tunnel in front of the local relay.
 *
 * Quick-tunnel hostnames change every time the process starts, which is why the desktop app has to
 * own the process: after a reboot it starts cloudflared again and puts the new public URL into the
 * next pairing invite. The relay still only sees encrypted envelopes.
 */
class CloudflaredTunnel(
    private val log: (String) -> Unit = {},
    private val finder: () -> Path? = { findBinary() },
    private val launcher: (List<String>) -> Process = { command ->
        ProcessBuilder(command).redirectErrorStream(true).start()
    },
) : RemoteAccess, AutoCloseable {
    private val lock = Any()
    private val running = AtomicBoolean(false)
    private val publicHttps = AtomicReference<String?>(null)
    private val lastError = AtomicReference("Remote access has not started yet.")
    private var process: Process? = null
    private var reader: Thread? = null
    private var watchdog: Thread? = null
    private var targetHttps: String? = null
    private var enabled = true

    override fun status(): RemoteAccessStatus {
        if (!enabled) {
            return RemoteAccessStatus(RemoteAccessKind.DISABLED, detail = "Remote access is turned off.")
        }
        val url = publicHttps.get()
        if (url != null) {
            return RemoteAccessStatus(
                kind = RemoteAccessKind.PUBLIC,
                publicWssUrl = CloudflaredUrlParser.toWss(url),
                detail = "Bots can reach this PC at ${CloudflaredUrlParser.toWss(url)}",
            )
        }
        if (running.get()) {
            return RemoteAccessStatus(RemoteAccessKind.STARTING, detail = lastError.get())
        }
        return RemoteAccessStatus(RemoteAccessKind.LAN_ONLY, detail = lastError.get())
    }

    fun start(localHttpsUrl: String) {
        synchronized(lock) {
            enabled = true
            targetHttps = localHttpsUrl
            running.set(true)
            spawnLocked()
            if (watchdog == null) {
                watchdog = Thread({ watchLoop() }, "pb-cloudflared-watch").apply {
                    isDaemon = true
                    start()
                }
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            running.set(false)
            publicHttps.set(null)
            destroyProcessLocked()
        }
    }

    fun disable() {
        synchronized(lock) {
            enabled = false
            running.set(false)
            publicHttps.set(null)
            lastError.set("Remote access is turned off.")
            destroyProcessLocked()
        }
    }

    /** Waits up to [timeoutMs] for a public URL. Returns null when the tunnel is not available. */
    fun awaitPublicUrl(timeoutMs: Long): String? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            publicWssUrl()?.let { return it }
            if (!running.get() && publicHttps.get() == null) return null
            Thread.sleep(100)
        }
        return publicWssUrl()
    }

    override fun close() = stop()

    private fun spawnLocked() {
        destroyProcessLocked()
        publicHttps.set(null)
        val binary = finder()
        if (binary == null) {
            lastError.set("cloudflared is not installed. Bots on this home network can still connect.")
            log(lastError.get())
            running.set(false)
            return
        }
        val target = targetHttps ?: return
        lastError.set("Starting a public connection…")
        val command = listOf(
            binary.toString(),
            "tunnel",
            "--url",
            target,
            "--no-tls-verify",
            "--no-autoupdate",
        )
        try {
            val started = launcher(command)
            process = started
            reader = Thread({ readOutput(started) }, "pb-cloudflared-log").apply {
                isDaemon = true
                start()
            }
            log("cloudflared started for $target")
        } catch (e: Exception) {
            lastError.set("Could not start cloudflared: ${e.message}")
            log(lastError.get())
        }
    }

    private fun readOutput(started: Process) {
        try {
            BufferedReader(InputStreamReader(started.inputStream, StandardCharsets.UTF_8)).use { input ->
                while (true) {
                    val line = input.readLine() ?: break
                    CloudflaredUrlParser.parseHttpsUrl(line)?.let { url ->
                        publicHttps.set(url)
                        lastError.set("Public connection ready")
                        log("public tunnel: ${CloudflaredUrlParser.toWss(url)}")
                    }
                }
            }
        } catch (_: Exception) {
            // The process ended or the stream closed.
        } finally {
            if (process === started && running.get() && !started.isAlive) {
                publicHttps.set(null)
                lastError.set("The public connection stopped. Trying again…")
            }
        }
    }

    private fun watchLoop() {
        while (running.get()) {
            try {
                Thread.sleep(WATCH_MS)
            } catch (_: InterruptedException) {
                return
            }
            synchronized(lock) {
                if (!running.get()) return
                val current = process
                if (current == null || !current.isAlive) {
                    lastError.set("Restarting the public connection…")
                    spawnLocked()
                }
            }
        }
    }

    private fun destroyProcessLocked() {
        val current = process
        process = null
        if (current != null) {
            current.destroy()
            if (!current.waitFor(2, TimeUnit.SECONDS)) current.destroyForcibly()
        }
    }

    companion object {
        const val WATCH_MS = 3_000L

        fun findBinary(): Path? {
            val names = if (isWindows()) listOf("cloudflared.exe", "cloudflared") else listOf("cloudflared")
            val pathDirs = (System.getenv("PATH") ?: "").split(File.pathSeparator)
            for (dir in pathDirs) {
                if (dir.isBlank()) continue
                for (name in names) {
                    val candidate = Path.of(dir, name)
                    if (Files.isRegularFile(candidate)) return candidate
                }
            }
            val extras = mutableListOf<Path>()
            System.getenv("LOCALAPPDATA")?.let { extras.add(Path.of(it, "cloudflared", "cloudflared.exe")) }
            extras.add(Path.of("C:\\Program Files\\cloudflared\\cloudflared.exe"))
            extras.add(Path.of("C:\\Program Files (x86)\\cloudflared\\cloudflared.exe"))
            extras.add(Path.of(System.getProperty("user.home", "."), "cloudflared"))
            extras.add(Path.of("/usr/local/bin/cloudflared"))
            extras.add(Path.of("/usr/bin/cloudflared"))
            return extras.firstOrNull { Files.isRegularFile(it) }
        }

        fun isWindows(): Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)
    }
}
