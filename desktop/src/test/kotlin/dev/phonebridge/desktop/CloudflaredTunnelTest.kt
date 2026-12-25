package dev.phonebridge.desktop

import dev.phonebridge.desktop.app.CloudflaredTunnel
import dev.phonebridge.desktop.app.CloudflaredUrlParser
import dev.phonebridge.desktop.app.RemoteAccessKind
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CloudflaredTunnelTest {
    @Test
    fun parsesAQuickTunnelUrlFromCloudflaredLogs() {
        val log = """
            2026-12-25T00:00:00Z INF |  Your quick Tunnel has been created! Visit it at:
            2026-12-25T00:00:00Z INF |  https://random-words-here.trycloudflare.com
        """.trimIndent()
        assertEquals("https://random-words-here.trycloudflare.com", CloudflaredUrlParser.parseHttpsUrl(log))
        assertEquals(
            "wss://random-words-here.trycloudflare.com",
            CloudflaredUrlParser.toWss("https://random-words-here.trycloudflare.com"),
        )
    }

    @Test
    fun ignoresLoopbackHttpsUrls() {
        assertNull(CloudflaredUrlParser.parseHttpsUrl("proxying https://127.0.0.1:8443"))
    }

    @Test
    fun missingCloudflaredFallsBackToLanOnly() {
        val tunnel = CloudflaredTunnel(finder = { null }, launcher = { error("should not launch") })
        tunnel.start("https://127.0.0.1:8443")
        val status = tunnel.status()
        assertEquals(RemoteAccessKind.LAN_ONLY, status.kind)
        assertTrue(status.detail.contains("cloudflared"))
        tunnel.stop()
    }

    @Test
    fun detectsThePublicUrlFromProcessOutput() {
        val output = "INF |  https://demo-tunnel.trycloudflare.com\n"
        val tunnel = CloudflaredTunnel(
            finder = { Path.of("cloudflared") },
            launcher = { FakeProcess(output) },
        )
        tunnel.start("https://127.0.0.1:8443")
        val url = tunnel.awaitPublicUrl(2_000)
        assertEquals("wss://demo-tunnel.trycloudflare.com", url)
        assertEquals(RemoteAccessKind.PUBLIC, tunnel.status().kind)
        tunnel.stop()
    }

    private val startupBanner = listOf(
        "2026-12-25T05:02:14Z INF Thank you for trying Cloudflare Tunnel. Doing so, without a Cloudflare account, is a quick way to experiment and try it out.",
        "2026-12-25T05:02:14Z INF Requesting new quick Tunnel on trycloudflare.com...",
        "2026-12-25T05:02:14Z INF +--------------------------------------------------------------+",
        "2026-12-25T05:02:14Z INF |                        Your quick Tunnel has been created! Visit it at (it may take some time to be reachable):  |",
        "2026-12-25T05:02:14Z INF |  https://random-words-here.trycloudflare.com                 |",
        "2026-12-25T05:02:14Z INF +--------------------------------------------------------------+",
    )
    private val termsLine = "2026-12-25T05:02:14Z INF Cannot determine default configuration path. No file [config.yml config.yaml] in [~/.cloudflared ~/.cloudflare-warp ~/cloudflare-warp]. See https://www.cloudflare.com/website-terms/"

    @Test
    fun ignoresTheCloudflareTermsBannerBeforeTheQuickTunnelUrl() {
        // The terms link alone is not a tunnel URL.
        assertNull(CloudflaredUrlParser.parseHttpsUrl(termsLine))
        assertNull(CloudflaredUrlParser.parseHttpsUrl("https://www.cloudflare.com/website-terms/"))
        assertNull(CloudflaredUrlParser.parseHttpsUrl("https://developers.cloudflare.com/cloudflare-one/"))

        // Line by line, as readOutput reads cloudflared.
        val perLine = (listOf(termsLine) + startupBanner).mapNotNull { CloudflaredUrlParser.parseHttpsUrl(it) }
        assertEquals(listOf("https://random-words-here.trycloudflare.com"), perLine)

        // Whole banner as one block of text.
        val fullText = (listOf(termsLine) + startupBanner).joinToString("\n")
        assertEquals("https://random-words-here.trycloudflare.com", CloudflaredUrlParser.parseHttpsUrl(fullText))
    }

    @Test
    fun processOutputWithTermsBannerYieldsTheQuickTunnelUrl() {
        val output = (listOf(termsLine) + startupBanner).joinToString("\n") + "\n"
        val tunnel = CloudflaredTunnel(
            finder = { Path.of("cloudflared") },
            launcher = { FakeProcess(output) },
        )
        tunnel.start("https://127.0.0.1:8443")
        assertEquals("wss://random-words-here.trycloudflare.com", tunnel.awaitPublicUrl(2_000))
        assertEquals("wss://random-words-here.trycloudflare.com", tunnel.status().publicWssUrl)
        tunnel.stop()
    }


    private class FakeProcess(text: String) : Process() {
        private val input = ByteArrayInputStream(text.toByteArray())
        private var alive = true
        override fun getOutputStream(): OutputStream = OutputStream.nullOutputStream()
        override fun getInputStream(): InputStream = input
        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))
        override fun waitFor(): Int {
            alive = false
            return 0
        }
        override fun waitFor(timeout: Long, unit: TimeUnit): Boolean {
            alive = false
            return true
        }
        override fun exitValue(): Int = if (alive) throw IllegalThreadStateException() else 0
        override fun destroy() {
            alive = false
        }
        override fun isAlive(): Boolean = alive
    }
}
