package dev.hermeskotlin.core.push5

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.push.PushCrypto
import dev.hermeskotlin.core.push.PushDirection
import dev.hermeskotlin.core.push.PushMessage
import java.security.PrivateKey
import java.security.PublicKey
import java.util.UUID

/**
 * A chat reply from a notification, sealed for herald-push's reply topic ([Push5Reply]): a `reply` message
 * (`bot`, `session`, `text`) sealed `p2g` to the gateway's pinned `enc` key, bound to this phone's [replyTopic] and
 * signed with this phone's key, as push4's off-network approval answers are. Only that gateway can open it, and only
 * this phone could have sent it; the gateway takes each id once and only while it is fresh.
 */
object Push5ReplySeal {
    /** ntfy keeps a message body up to this size; a bigger one would become an attachment. */
    const val MAX_ENVELOPE = 4096

    /** The envelope to post to [replyTopic], as text. Throws [IllegalArgumentException] for text over the caps. */
    fun seal(
        bot: String,
        session: String,
        text: String,
        replyTopic: String,
        gatewayEnc: PublicKey,
        phoneSig: PrivateKey,
        now: Long = System.currentTimeMillis() / 1000,
        id: String = UUID.randomUUID().toString(),
    ): String {
        val words = Push5Reply.clean(text)
        require(words != null) { "a reply from a notification is 1 to ${Push5Reply.MAX_CHARS} characters" }
        require(BOT.matches(bot) && SESSION.matches(session)) { "not a bot chat" }
        val message = PushMessage(id = id, ts = now, type = Push5Reply.TYPE, bot = bot, session = session, text = words)
        val plain = HermesJson.encodeToString(PushMessage.serializer(), message).encodeToByteArray()
        val body = PushCrypto.encodeEnvelope(PushCrypto.seal(plain, replyTopic, PushDirection.PhoneToGateway, gatewayEnc, phoneSig))
        // JSON escaping can grow the words (quotes, control characters): never post what ntfy would turn into a file.
        require(body.encodeToByteArray().size <= MAX_ENVELOPE) { "too long to send through push" }
        return body
    }

    private val BOT = Regex("^[A-Za-z0-9_.-]{1,64}$")
    private val SESSION = Regex("^[A-Za-z0-9_.:-]{1,128}$")
}
