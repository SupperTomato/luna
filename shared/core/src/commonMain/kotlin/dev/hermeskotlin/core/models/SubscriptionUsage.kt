package dev.hermeskotlin.core.models

import dev.hermeskotlin.core.chat.asObjectList
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.time.Instant

internal fun parseSubscriptions(result: JsonObject?): List<SubscriptionUsage> {
    val providers = result?.get("providers") as? JsonArray
        ?: throw RpcException(0, "The gateway returned an invalid model catalog.")
    return providers.asObjectList().groupBy { it.text("slug") }.mapNotNull { (slug, matching) ->
        if (slug.isNullOrBlank()) return@mapNotNull null
        // Stock model.options attaches usage to the signed-in row, not a custom catalog alias.
        // Two quota payloads for the same slug still have no reliable provider identity.
        val quotas = matching.filter { it["usage"] is JsonObject }
        val row = (if (quotas.isEmpty()) matching.singleOrNull { it["limit"] is JsonObject } else quotas.singleOrNull())
            ?: return@mapNotNull null
        val name = row.text("name")?.trim()?.takeIf { it.isNotEmpty() } ?: slug
        val limits = (row["limit"] as? JsonObject)?.rateLimits().orEmpty()
        SubscriptionUsage.parse(slug, row["usage"] as? JsonObject).copy(name = name, limits = limits).takeIf {
            limits.isNotEmpty() || it.hasWindows || it.accounts.orEmpty().any { account -> account.limited || account.unavailable }
        }
    }
}

/** Null model means an account-wide limit; its reset may be unknown. */
data class ProviderRateLimit(val model: String?, val resetsAtMillis: Long?)

private fun JsonObject.rateLimits(): List<ProviderRateLimit> = when (text("scope")) {
    "account" -> listOf(ProviderRateLimit(null, timestamp("resets_at")))
    "models" -> (this["models"] as? JsonObject)?.let { models ->
        models.keys.take(64).mapNotNull { id ->
            if (id.isBlank() || id.length > 256) null else models.timestamp(id)?.let { ProviderRateLimit(id, it) }
        }
    }.orEmpty()
    else -> emptyList()
}

private fun JsonObject.timestamp(key: String): Long? = text(key)?.let {
    runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull()
}

/** Cached `model.options` allowances. No snapshot timestamp is reported on this wire. */
data class SubscriptionUsage(
    val provider: String,
    val windows: List<SubscriptionWindow> = emptyList(),
    val accounts: List<SubscriptionAccount>? = null,
    val name: String = provider,
    val limits: List<ProviderRateLimit> = emptyList(),
) {
    val hasWindows: Boolean get() = windows.isNotEmpty() || accounts.orEmpty().any { it.windows.isNotEmpty() }
    companion object {
        internal fun parse(provider: String, usage: JsonObject?): SubscriptionUsage {
            fun windows(row: JsonObject?): List<SubscriptionWindow> =
                (row?.get("windows") as? JsonArray).orEmpty().take(16).mapNotNull { item ->
                    val window = item as? JsonObject ?: return@mapNotNull null
                    val label = window.text("label")?.trim()?.takeIf { it.isNotEmpty() && it.length <= 80 }
                        ?: return@mapNotNull null
                    val used = (window["used_percent"] as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull
                        ?.takeIf { it.isFinite() } ?: return@mapNotNull null
                    SubscriptionWindow(label, used.coerceIn(0.0, 100.0), window.timestamp("resets_at"))
                }
            val accounts = usage?.get("accounts")
            if (accounts != null && accounts !is JsonNull) {
                return SubscriptionUsage(provider, accounts = (accounts as? JsonArray).orEmpty().take(64).mapNotNull { item ->
                    val row = item as? JsonObject ?: return@mapNotNull null
                    val state = row.text("state")
                    SubscriptionAccount(row.text("label").orEmpty().take(80),
                        if (state == "ready" || state == "limited") windows(row) else emptyList(),
                        limited = state == "limited", resetsAtMillis = row.timestamp("resets_at"), unavailable = state == "unavailable")
                })
            }
            return SubscriptionUsage(provider, windows(usage))
        }
    }
}

data class SubscriptionAccount(
    val label: String,
    val windows: List<SubscriptionWindow>,
    val limited: Boolean = false,
    val resetsAtMillis: Long? = null,
    /** A dead sign-in, distinct from unavailable usage (state unknown). */
    val unavailable: Boolean = false,
)
data class SubscriptionWindow(val label: String, val usedPercent: Double, val resetsAtMillis: Long? = null) {
    val remainingPercent: Double get() = 100.0 - usedPercent
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
