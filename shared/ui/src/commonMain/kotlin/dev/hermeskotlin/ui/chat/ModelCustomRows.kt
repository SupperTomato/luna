package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.lazy.LazyListScope
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.models_usage_custom_note
import dev.hermeskotlin.ui.resources.models_usage_custom_type
import dev.hermeskotlin.ui.resources.models_usage_custom_use
import org.jetbrains.compose.resources.stringResource

/**
 * The model picker's rows for a model id its catalog doesn't list: "Use <id>" for the [candidate] typed into the
 * search, which is kept as a custom model once used, or, while the picker has no search box ([canType]), a row that
 * opens one for typing an id.
 */
internal fun LazyListScope.modelCustomRows(
    candidate: ModelOption?,
    canType: Boolean,
    providerNames: Map<String, String>,
    onType: () -> Unit,
    onUse: (ModelOption) -> Unit,
) {
    when {
        candidate != null -> item(key = "custom-model") {
            ModelListAction(
                stringResource(Res.string.models_usage_custom_use, candidate.id),
                onClick = { onUse(candidate) },
                note = stringResource(Res.string.models_usage_custom_note, providerNames[candidate.provider] ?: candidate.provider),
            )
        }
        canType -> item(key = "custom-model-type") { ModelListAction(stringResource(Res.string.models_usage_custom_type), onClick = onType) }
    }
}
