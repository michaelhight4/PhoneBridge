package dev.phonebridge.core.pairing

/**
 * The ready-to-paste message a person copies for their bot, plus helpers that pull the pairing
 * link back out of that message (or any surrounding chat text).
 */
object PairingInvite {
    private val LINK = Regex("""phonebridge://pair\?d=[A-Za-z0-9_\-]+""", RegexOption.IGNORE_CASE)

    fun message(link: String): String =
        "Please connect to my PhoneBridge. Use the PhoneBridge connector to pair with this invite:\n" +
            "$link\n" +
            "Then wait for me to approve you."

    /** The first `phonebridge://pair?d=` link in [text], or null when none is present. */
    fun extractLink(text: String): String? = LINK.find(text)?.value

    /** True when [text] is a pasted invite rather than a bare code, link or file path. */
    fun looksLikeInvite(text: String): Boolean = extractLink(text) != null
}
