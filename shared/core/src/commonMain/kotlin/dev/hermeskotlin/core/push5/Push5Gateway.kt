package dev.hermeskotlin.core.push5

import dev.hermeskotlin.core.network.HermesJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What herald-push answers to `/herald-push replies {"device_id":…,"on":…}` (server-patches/port5-push5). */
@Serializable
data class Push5RepliesStatus(
    val ok: Boolean = false,
    val error: String? = null,
    /** This phone is signed up for replies off its reply topic. */
    val on: Boolean = false,
    /** The gateway's operator turned the reader on (`HERALD_PUSH_OFFLINE_REPLIES=1`). */
    val reading: Boolean = false,
    /** The profiles whose config lets herald-push queue messages in their chats (`allow_gateway_injection`). */
    val injection: List<String> = emptyList(),
    @SerialName("max_chars") val maxChars: Int = Push5Reply.MAX_CHARS,
)

/** What the gateway still lacks for replies from notifications, as Settings says it. */
enum class Push5GatewayGap {
    /** Not asked yet, or the gateway can't be reached now. */
    Unknown,

    /** herald-push isn't there, or is a version without off-network replies. */
    Plugin,

    /** The plugin has it, but its operator hasn't turned the reader on. */
    Reader,

    /** No profile lets herald-push queue messages in its chats. */
    Injection,

    /** Ready: this phone is signed up and the gateway reads its replies. */
    None,
}

object Push5Gateway {
    private val lenient = Json(HermesJson) {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** [output] of the `replies` command, or null when it isn't the patched plugin's answer. */
    fun parse(output: String?): Push5RepliesStatus? =
        output?.let { runCatching { lenient.decodeFromString(Push5RepliesStatus.serializer(), it) }.getOrNull() }

    /**
     * What is missing, from the command's [output]: null output means the plugin isn't loaded; a refusal (an older
     * plugin's usage line) means it doesn't know replies.
     */
    fun gap(asked: Boolean, output: String?): Push5GatewayGap {
        if (!asked) return Push5GatewayGap.Unknown
        val status = parse(output) ?: return Push5GatewayGap.Plugin
        return when {
            !status.ok -> Push5GatewayGap.Plugin
            !status.reading -> Push5GatewayGap.Reader
            status.injection.isEmpty() -> Push5GatewayGap.Injection
            else -> Push5GatewayGap.None
        }
    }
}
