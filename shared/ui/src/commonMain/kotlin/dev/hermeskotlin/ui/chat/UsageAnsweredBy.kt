package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.AnsweringModel
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.activeModelFallback
import dev.hermeskotlin.core.chat.answeringModels
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Which models answered the open chat: the ones the gateway named for each reply watched on this device, and a
 * fallback serving the chat now ([fallbackNow], with its model when the gateway's line named it, else "").
 */
data class UsageAnswering(val models: List<AnsweringModel> = emptyList(), val fallbackNow: String? = null)

internal fun usageAnswering(chat: ChatSession?): UsageAnswering {
    val state = chat?.state?.value ?: return UsageAnswering()
    return UsageAnswering(state.answeringModels(), state.activeModelFallback?.let { it.model.orEmpty() })
}

/** That a fallback answers in place of the chat's own model, whose name stands over this; [model] is empty where the gateway didn't name it. */
@Composable
internal fun FallbackNow(model: String) {
    SheetNote(
        if (model.isEmpty()) stringResource(Res.string.models_usage_fallback_now_unnamed) else stringResource(Res.string.models_usage_fallback_now, model),
        Modifier.padding(top = 6.dp),
        Theme[colors][textColor],
    )
}

/** The usage sheet's "Answered by" rows: each model with how many replies it wrote; nothing when no reply here was watched live. */
@Composable
internal fun UsageAnsweredBy(models: List<AnsweringModel>) {
    if (models.isEmpty()) return
    LunaSheetLabel(stringResource(Res.string.models_usage_answered_by), Modifier.padding(top = 10.dp))
    for (row in models) {
        val replies = pluralStringResource(Res.plurals.models_usage_replies, row.replies, row.replies)
        Beside(
            start = { Text(row.model, style = Theme[typography][code], color = Theme[colors][textColor]) },
            end = {
                Text(
                    if (row.fallback) "${stringResource(Res.string.models_usage_fallback_tag)}, $replies" else replies,
                    style = Theme[typography][bodySmall].tabular(),
                    color = Theme[colors][textTertiary],
                )
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge, vertical = 5.dp).semantics(mergeDescendants = true) {},
        )
    }
}
