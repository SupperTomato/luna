package dev.hermeskotlin.core.models

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.apiCall
import dev.hermeskotlin.core.network.map
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * The model the gateway recommends on a provider (`GET /api/model/recommended-default?provider=…`, the pick
 * `hermes model` and onboarding land on), for one Recommended row in the quick picker. Asked only for the provider
 * the chat already uses, so the row can never move a chat to another provider; a tap on it is still the user's pick.
 * A gateway without the route, or one that recommends nothing, gives null and the row stays away.
 */
class RecommendedModels(private val client: HttpClient) {

    /** Answers kept per gateway, profile and provider for this run: the pick changes rarely. */
    private val known = mutableMapOf<Triple<String, String?, String>, String?>()
    private val lock = Mutex()

    suspend fun recommended(url: GatewayUrl, provider: String, profile: String? = null): String? {
        val slug = provider.trim().lowercase().takeIf { it.isNotEmpty() } ?: return null
        val key = Triple(url.value, profile, slug)
        lock.withLock { if (key in known) return known[key] }
        val result = apiCall {
            client.get(url.resolve("api/model/recommended-default")) {
                parameter("provider", slug)
                profile?.let { parameter("profile", it) }
            }
        }.map { it.body<RecommendedDefault>() }
        // Only a real answer is kept: a failure (offline, an older gateway) is asked again next time.
        val model = (result as? ApiResult.Success)?.value
            ?.takeIf { it.provider.equals(slug, ignoreCase = true) }
            ?.model?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_ID }
        if (result is ApiResult.Success) lock.withLock { known[key] = model }
        return model
    }

    @Serializable
    private data class RecommendedDefault(val provider: String = "", val model: String = "")

    private companion object {
        const val MAX_ID = 256
    }
}
