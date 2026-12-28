package dev.hermeskotlin.core.rpc

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.settings.MAX_SPEND_MICROS
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.spendKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

/** Only the authenticated session authority has a closed prompt contract. Never try an extra key on legacy. */
fun JsonObject.spendAccount(): String? {
    val authority = get("session_authority") as? JsonPrimitive
    if (authority == null || authority.isString || authority.booleanOrNull != true) return null
    return text("spend_account_v1")?.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
}

/** A compatible socket without a named launch uses default. Don't guess on an unidentified host. */
internal fun JsonObject.spendLaunchProfile(): String? =
    if ("skin_profile" !in this && spendAccount() != null) ProfilesApi.DEFAULT
    else text("skin_profile")?.takeIf { it.isNotBlank() }

internal fun effectiveSpendProfile(profile: String?, launch: String?): String? = profile?.ifEmpty { null } ?: launch

/** An omitted profile and the launch name address the same budget. Offline, keep all possible aliases. */
internal fun effectiveSpendKeys(
    gateway: GatewayUrl, profile: String?, launch: String?, configured: Set<String>,
): Set<String> {
    val root = spendKey(gateway, null)
    val name = effectiveSpendProfile(profile, launch)
        ?: return configured.filterTo(mutableSetOf(root)) { it.startsWith("$root#") }
    val named = spendKey(gateway, name)
    return if (launch == null || name == launch) setOf(root, named) else setOf(named)
}

/** Localized by the chat banner; background callers also get an actionable, private-data-free message. */
enum class SpendBlock(val message: String) {
    Limit("Not enough monthly budget for the maximum charge. Check Insights → Budgets or wait for the next UTC month."),
    Pricing("The gateway needs verified prices. Refresh them on the gateway and retry. See Insights → Budgets."),
    Usage("The gateway cannot verify spending. Check usage and outstanding requests before retrying. See Insights → Budgets."),
    Update("Spending protection needs a compatible gateway. Update and reconnect. See Insights → Budgets."),
    Unsupported("Spending protection only allows bounded text replies. Check the model and mode in Insights → Budgets."),
    Changed("Spending settings or chat changed. Check Insights → Budgets and try again."),
}

internal fun spendRefusal(reason: String): RpcException {
    val block = when (reason) {
        "SPEND_LIMIT" -> SpendBlock.Limit
        "SPEND_USAGE" -> SpendBlock.Usage
        "SPEND_PRICING" -> SpendBlock.Pricing
        "SPEND_UPDATE" -> SpendBlock.Update
        "SPEND_UNSUPPORTED" -> SpendBlock.Unsupported
        else -> SpendBlock.Changed
    }
    return RpcException(4001, block.message, reason)
}

/** One socket; a reconnect cannot inherit another account's capability or session bindings. */
class SpendAdmission(private val gateway: GatewayUrl, private val settings: SettingsStore) {
    private val root = spendKey(gateway, null)
    private val routes = MutableStateFlow<Map<String, String>>(emptyMap())
    private var account: String? = null
    private var launchProfile: String? = null

    internal fun connected(payload: JsonObject) {
        account = payload.spendAccount()
        launchProfile = payload.spendLaunchProfile()
    }

    internal fun answered(method: String, params: JsonObject, result: JsonElement) {
        if (method != "session.create" && method != "session.resume" && method != "session.activate") return
        val session = (result as? JsonObject)?.text("session_id") ?: return
        val requested = effectiveSpendProfile(params.text("profile"), launchProfile)
        val reported = (result["info"] as? JsonObject)?.get("profile_name")
        // Older replies can omit the name, but a conflicting answer can't establish a safe route.
        val profile = if (requested == null || (reported != null && reported != JsonPrimitive(requested))) AMBIGUOUS else requested
        routes.update { current ->
            val previous = current[session]
            // Ambiguous live ID on one socket: refuse protected sends, don't guess which session won.
            val route = if (previous != null && previous != profile) AMBIGUOUS else profile
            val kept = if (current.size >= 2048) current - current.keys.first() else current
            kept + (session to route)
        }
    }

    private suspend fun loaded() {
        if (settings.settings.value == null && withTimeoutOrNull(5_000) { settings.settings.filterNotNull().first() } == null) {
            throw spendRefusal("SPEND_USAGE")
        }
    }

    private fun limit(profile: String?, unbound: Boolean = false): Long? {
        val all = settings.settings.value?.ops4Device?.spendLimits ?: throw spendRefusal("SPEND_USAGE")
        if (all.isEmpty()) return null
        if (unbound || profile == AMBIGUOUS || effectiveSpendProfile(profile, launchProfile) == null) {
            val tag = account
            if (all.any { (key, caps) -> (key == root || key.startsWith("$root#")) && (tag == null || tag in caps) }) {
                throw spendRefusal(if (tag == null) "SPEND_UPDATE" else "SPEND_CHANGED")
            }
            return null
        }
        val keys = effectiveSpendKeys(gateway, profile, launchProfile, all.keys)
        return keys.mapNotNull { key ->
            val caps = all[key] ?: return@mapNotNull null
            val tag = account ?: throw spendRefusal("SPEND_UPDATE")
            caps[tag]?.also { if (it !in 1..MAX_SPEND_MICROS) throw spendRefusal("SPEND_CHANGED") }
        }.minOrNull()
    }

    /** Before creating a session or uploading files. The wire gate below still checks each actual attempt. */
    internal suspend fun preflight(profile: String?, hasFiles: Boolean) {
        loaded()
        if (limit(profile) != null && hasFiles) throw spendRefusal("SPEND_UNSUPPORTED")
    }

    internal class Decision(val params: JsonObject, val protected: Boolean, val recheck: () -> Unit)

    internal suspend fun prepare(method: String, params: JsonObject): Decision? {
        if (!canSpend(method, params)) return null
        loaded()
        fun current(): Long? {
            val id = params.text("session_id")
            val profile = params.text("profile")
            val bound = routes.value[id]
            val conflict = profile != null && bound != null && effectiveSpendProfile(profile, launchProfile) != bound
            val unbound = conflict || (bound == null && (id != null || method == "prompt.submit")) || method.startsWith("groups.")
            return limit(profile ?: bound, unbound)
        }
        val cap = current()
        val sent = if (cap == null) params else {
            if (method != "prompt.submit" || params.keys.any { it !in TEXT_FIELDS } ||
                params.text("submission_id").isNullOrBlank()) throw spendRefusal("SPEND_UNSUPPORTED")
            JsonObject(params + ("spend_v1" to JsonPrimitive(cap)))
        }
        return Decision(sent, cap != null) {
            // A large upload may have owned the writer while the user enabled protection.
            if (cap != current()) throw spendRefusal("SPEND_CHANGED")
        }
    }

    private fun canSpend(method: String, params: JsonObject): Boolean = when (method) {
        "prompt.submit", "prompt.btw", "prompt.background", "prompt.replace_queued", "prompt.steer_queued",
        "prompt.resume_queue", "session.steer", "session.redirect", "session.compress", "llm.oneshot",
        "slash.exec", "command.dispatch", "groups.send", "groups.continue", "groups.retry", "bot_relay.deliver" -> true
        "groups.approve" -> params.text("choice") != "deny"
        "session.mutate" -> params.text("operation") in setOf("rewind", "compress")
        "session.control" -> params.text("action") in setOf("goal.resume", "goal.unwait", "loop.resume", "heartbeat.resume")
        else -> false
    }

    private companion object {
        const val AMBIGUOUS = "\u0000"
        val TEXT_FIELDS = setOf("profile", "session_id", "submission_id", "text", "api_text", "queued")
    }
}
