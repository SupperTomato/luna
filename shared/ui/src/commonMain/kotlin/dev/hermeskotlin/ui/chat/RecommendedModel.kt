package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.models.ModelCatalog
import dev.hermeskotlin.core.models.PickerModel
import dev.hermeskotlin.core.models.RecommendedModels
import dev.hermeskotlin.core.models.displayModelName
import kotlinx.coroutines.CancellationException
import org.koin.mp.KoinPlatform

/*
 * The gateway's recommended model as one Recommended row in the quick picker (round 5, B1-12; behaviour seen in
 * kiro-app's quick picker, reimplemented: that source has no licence). It is the model the gateway recommends on the
 * provider the chat already uses (`GET /api/model/recommended-default`), so it never moves a chat to another provider,
 * and only a tap on it changes the model. Shown for an empty chat, when the gateway answers and the model isn't the
 * one in use.
 */

/** Asks the gateway for its recommended model id on a provider; null where the quick picker shows no such row. */
internal val LocalRecommendedModel = staticCompositionLocalOf<(suspend (provider: String) -> String?)?> { null }

/** Gives the model picker inside [content] the gateway's recommendation for the chat at [gateway] while [emptyChat]. */
@Composable
internal fun ProvideRecommendedModel(gateway: GatewayUrl, profile: String?, emptyChat: Boolean, content: @Composable () -> Unit) {
    val models = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<RecommendedModels>() }.getOrNull() }
    val loader: (suspend (String) -> String?)? = remember(models, gateway, profile, emptyChat) {
        if (models == null || !emptyChat) null else { provider -> models.recommended(gateway, provider, profile) }
    }
    CompositionLocalProvider(LocalRecommendedModel provides loader, content = content)
}

/** The Recommended row for [selection]'s provider in [catalog], once the gateway has answered. */
@Composable
internal fun rememberRecommendedRow(catalog: ModelCatalog, selection: ModelSelection): PickerModel? {
    val loader = LocalRecommendedModel.current
    val provider = selection.provider
    val id by produceState<String?>(null, loader, provider) {
        value = if (loader == null || provider == null) null else try {
            loader(provider)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    return remember(catalog, provider, id, selection.model) { recommendedRow(catalog, provider, id, selection.model) }
}

/**
 * The row for model [id] on [provider] in [catalog]: only that provider's own copy, so a tap keeps the chat on it;
 * null when the catalog doesn't offer it there or it is already the [current] model.
 */
internal fun recommendedRow(catalog: ModelCatalog, provider: String?, id: String?, current: String?): PickerModel? {
    if (provider == null || id == null || id == current) return null
    val option = catalog.providers.firstOrNull { it.slug == provider }?.models?.firstOrNull { it.id == id } ?: return null
    return PickerModel(displayModelName(option.id), listOf(option))
}
