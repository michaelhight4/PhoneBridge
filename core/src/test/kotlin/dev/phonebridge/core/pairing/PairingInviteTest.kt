package dev.phonebridge.core.pairing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PairingInviteTest {
    private val link = "phonebridge://pair?d=abcDEF123_-"

    @Test
    fun theInviteContainsTheLinkAndAsksTheBotToWait() {
        val invite = PairingInvite.message(link)
        assertTrue(invite.contains(link))
        assertTrue(invite.contains("approve", ignoreCase = true))
        assertEquals(link, PairingInvite.extractLink(invite))
    }

    @Test
    fun extractLinkFindsALinkInsideSurroundingText() {
        val pasted = "Hey bot, please use this:\n$link\nthanks"
        assertEquals(link, PairingInvite.extractLink(pasted))
        assertTrue(PairingInvite.looksLikeInvite(pasted))
    }

    @Test
    fun extractLinkIgnoresTextWithoutAPairingLink() {
        assertNull(PairingInvite.extractLink("7K4-Q9B"))
        assertNull(PairingInvite.extractLink("please pair"))
    }
}
