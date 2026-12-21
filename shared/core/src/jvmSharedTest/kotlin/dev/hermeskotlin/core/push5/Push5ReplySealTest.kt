package dev.hermeskotlin.core.push5

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.push.PushCrypto
import dev.hermeskotlin.core.push.PushDirection
import dev.hermeskotlin.core.push.PushMessage
import dev.hermeskotlin.core.push.PushRejected
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class Push5ReplySealTest {
    private val gatewayEnc = PushCrypto.generateKeyPair()
    private val phoneSig = PushCrypto.generateKeyPair()
    private val topic = "hp-0123456789abcdef0123456789abcdef"

    private fun open(body: String, onTopic: String = topic): PushMessage {
        val plain = PushCrypto.open(PushCrypto.decodeEnvelope(body), onTopic, PushDirection.PhoneToGateway, gatewayEnc.private, phoneSig.public)
        return HermesJson.decodeFromString(PushMessage.serializer(), plain.decodeToString())
    }

    @Test
    fun onlyTheGatewayOpensItAndItSaysWhoAndWhere() {
        val body = Push5ReplySeal.seal("work", "ses_20261220_abc", "  Ship it  ", topic, gatewayEnc.public, phoneSig.private, now = 1_800_000_000, id = "id-1")
        val message = open(body)
        assertEquals(Push5Reply.TYPE, message.type)
        assertEquals("work", message.bot)
        assertEquals("ses_20261220_abc", message.session)
        assertEquals("Ship it", message.text)
        assertEquals("id-1", message.id)
        assertEquals(1_800_000_000, message.ts)
        // Nothing readable travels: the words aren't in the envelope.
        assertTrue("Ship it" !in body)
    }

    @Test
    fun itIsBoundToThisPhonesReplyTopicAndSigner() {
        val body = Push5ReplySeal.seal("work", "ses_1", "hello", topic, gatewayEnc.public, phoneSig.private)
        assertFailsWith<PushRejected> { open(body, onTopic = "hp-ffffffffffffffffffffffffffffffff") }
        val other = PushCrypto.generateKeyPair()
        assertFailsWith<PushRejected> {
            PushCrypto.open(PushCrypto.decodeEnvelope(body), topic, PushDirection.PhoneToGateway, gatewayEnc.private, other.public)
        }
        // Not a gateway → phone envelope either: the direction is part of the key and the signature.
        assertFailsWith<PushRejected> {
            PushCrypto.open(PushCrypto.decodeEnvelope(body), topic, PushDirection.GatewayToPhone, gatewayEnc.private, phoneSig.public)
        }
    }

    @Test
    fun theLongestReplyStillFitsOneNtfyMessage() {
        for (text in listOf("a".repeat(Push5Reply.MAX_CHARS), "界".repeat(666), "\"".repeat(Push5Reply.MAX_CHARS), "é".repeat(Push5Reply.MAX_CHARS))) {
            val body = Push5ReplySeal.seal("work", "ses_1", text, topic, gatewayEnc.public, phoneSig.private)
            assertTrue(body.encodeToByteArray().size <= Push5ReplySeal.MAX_ENVELOPE, "${body.length} bytes")
            assertEquals(text, open(body).text)
        }
    }

    @Test
    fun overTheCapsOrNotABotChatIsRefused() {
        assertFailsWith<IllegalArgumentException> { Push5ReplySeal.seal("work", "ses_1", "a".repeat(1001), topic, gatewayEnc.public, phoneSig.private) }
        assertFailsWith<IllegalArgumentException> { Push5ReplySeal.seal("work", "ses_1", "  ", topic, gatewayEnc.public, phoneSig.private) }
        assertFailsWith<IllegalArgumentException> { Push5ReplySeal.seal("../etc", "ses_1", "hi", topic, gatewayEnc.public, phoneSig.private) }
        assertFailsWith<IllegalArgumentException> { Push5ReplySeal.seal("work", "ses 1", "hi", topic, gatewayEnc.public, phoneSig.private) }
        // Control characters escape to six bytes each in JSON: such a text would overflow ntfy, so it isn't posted.
        assertFailsWith<IllegalArgumentException> { Push5ReplySeal.seal("work", "ses_1", "\u0001".repeat(1000), topic, gatewayEnc.public, phoneSig.private) }
    }

    @Test
    fun eachReplyHasItsOwnId() {
        val a = open(Push5ReplySeal.seal("work", "ses_1", "same", topic, gatewayEnc.public, phoneSig.private))
        val b = open(Push5ReplySeal.seal("work", "ses_1", "same", topic, gatewayEnc.public, phoneSig.private))
        assertTrue(a.id != b.id)
    }
}
