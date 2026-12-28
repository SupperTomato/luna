package dev.hermeskotlin.core.models

import dev.hermeskotlin.core.auth.sha256
import dev.hermeskotlin.core.chat.AutoEffort5
import dev.hermeskotlin.core.chat.AutoEffort5Level
import dev.hermeskotlin.core.chat.SessionUsage
import kotlinx.serialization.Serializable

/** Ordered as in the composer settings. An unassigned category keeps the chat model, never a lower match. */
@Serializable
enum class RouteKind86 { Attachment, LongContext, Code, Complex, Simple }

@Serializable
data class RouteTarget86(val provider: String, val model: String)

@Serializable
data class RouteRules86(val enabled: Boolean = false, val targets: Map<RouteKind86, RouteTarget86> = emptyMap())

private val code86 = Regex(
    """```|Traceback \(|\b(code|coding|program|programming|script|implement|debug\w*|refactor\w*|stack ?trace|compiler|function|sql|python|kotlin|""" +
        """javascript|typescript|rust|programmier\w*|código|programa[çc]\w*|débog\w*|programmation|programoz\w*|hibakeres\w*)\b|代码|编程|调试""",
    RegexOption.IGNORE_CASE,
)
private val complex86 = Regex(
    """\b(analysier\w*|vergleich\w*|analiza\w*|compara\w*|analyse\w*|démontre\w*|elemez\w*|hasonlíts\w*|analise\w*)\b|分析|比较|推导|证明""",
    RegexOption.IGNORE_CASE,
)

/** Bounded, local inspection only. Context is the live window, not the sum of a chat's input tokens. */
fun routeKind86(text: String, attachments: Boolean = false, usage: SessionUsage? = null): RouteKind86 = when {
    attachments -> RouteKind86.Attachment
    text.length >= 4_000 || (usage?.contextUsed ?: 0) >= 32_000 || (usage?.contextPercent ?: 0) >= 75 -> RouteKind86.LongContext
    code86.containsMatchIn(text) -> RouteKind86.Code
    complex86.containsMatchIn(text) || AutoEffort5.pick(text, spoken = false).level == AutoEffort5Level.Deep -> RouteKind86.Complex
    else -> RouteKind86.Simple
}

// A legacy config.set pick is parsed as a command. Never let catalog data supply a switch, URL or reset.
private val token86 = Regex("[a-zA-Z0-9_][a-zA-Z0-9_.:+/-]{0,255}")
private fun String.pickable86() = matches(token86) && "://" !in this && !equals("reset", ignoreCase = true)

fun ModelCatalog.routeOptions86(): List<ModelOption> = usable().providers.flatMap { provider ->
    provider.models.filter { it.provider == provider.slug && it.provider.pickable86() && it.id.pickable86() }
}

private fun digest86(vararg fields: String?): String {
    val input = fields.joinToString("") { field -> if (field == null) "-:" else "${field.length}:$field" }
    return sha256(input.encodeToByteArray()).toHexString()
}

/** A prefix tells us which saved chats need account verification. No addresses or user IDs in settings. */
fun routePrefix86(gateway: String, profile: String?, session: String): String = digest86(gateway, profile, session)

fun routeKey86(gateway: String, profile: String?, session: String, owner: String): String =
    routePrefix86(gateway, profile, session) + digest86(gateway, profile, session, owner)
