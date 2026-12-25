package dev.phonebridge.desktop.app

/** How bots can reach this PC from outside the home network. */
enum class RemoteAccessKind {
    /** A public tunnel URL is live and will be put in pairing offers. */
    PUBLIC,

    /** Tunnel is starting; offers still use the LAN address until it is ready. */
    STARTING,

    /** No tunnel: pairing offers use the home LAN address. */
    LAN_ONLY,

    /** The user turned remote access off. */
    DISABLED,

    /** This PC is not hosting the heart, so there is nothing to tunnel. */
    NOT_APPLICABLE,
}

data class RemoteAccessStatus(
    val kind: RemoteAccessKind,
    val publicWssUrl: String? = null,
    val detail: String,
) {
    val indicator: String
        get() = when (kind) {
            RemoteAccessKind.PUBLIC -> "Remote access: on (bots can connect from anywhere)"
            RemoteAccessKind.STARTING -> "Remote access: starting…"
            RemoteAccessKind.LAN_ONLY -> "Remote access: home network only"
            RemoteAccessKind.DISABLED -> "Remote access: off"
            RemoteAccessKind.NOT_APPLICABLE -> "Remote access: using another connection"
        }
}

/**
 * Optional public address in front of the local relay. Tests inject a fake; the desktop app uses
 * [CloudflaredTunnel].
 */
interface RemoteAccess {
    fun status(): RemoteAccessStatus

    /** Public `wss://` URL to advertise, or null to fall back to the LAN address. */
    fun publicWssUrl(): String? = status().publicWssUrl

    /**
     * Public tunnels terminate TLS with a real certificate, so pairing offers must not carry the
     * local self-signed pin. LAN offers still pin.
     */
    fun offerUsesPublicCertificate(): Boolean = publicWssUrl() != null

    companion object {
        val NONE: RemoteAccess = object : RemoteAccess {
            override fun status(): RemoteAccessStatus = RemoteAccessStatus(
                kind = RemoteAccessKind.LAN_ONLY,
                detail = "No public tunnel is configured.",
            )
        }
    }
}
