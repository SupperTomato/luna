package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.magpie.ChatsCostSource
import dev.hermeskotlin.core.magpie.ChatsMatch
import dev.hermeskotlin.ui.chat.LunaBigNumber
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The chat's usage sheet's "Through Magpie" part: what the open chat cost through Magpie (billed by Magpie, or an
 * estimate when no Magpie request carries it), its requests and failures, its tokens, and the models that actually
 * answered. It stands on the sheet itself, its words in line with the sheet's others, and reads the Magpie page plugin's
 * entry for the chat ([match]).
 */
@Composable
internal fun MagpieChatsUsageSection(match: ChatsMatch, modifier: Modifier = Modifier) {
    val chat = match.chat
    val failed = chat.errors ?: 0
    MagpieCard(
        modifier.padding(horizontal = LunaSheetRowEdge),
        title = stringResource(Res.string.magpie_chats_sheet_title),
        trailing = {
            MagpiePill(
                stringResource(
                    when (chat.kind) {
                        ChatsCostSource.Magpie -> Res.string.magpie_chats_sheet_billed
                        ChatsCostSource.Hermes -> Res.string.magpie_chats_sheet_estimated
                        ChatsCostSource.Price -> Res.string.magpie_chats_sheet_priced
                        ChatsCostSource.None -> Res.string.magpie_chats_sheet_unpriced
                    },
                ),
            )
        },
    ) {
        val amount = chat.cost?.let { chatsAmount(it, chat.estimate) } ?: stringResource(Res.string.magpie_chats_sheet_unpriced)
        val source = stringResource(chatsCostSourceText(chat.kind))
        // The sheet's one large number is what Hermes counted for the chat; this one stands a step under it.
        LunaBigNumber(amount, source, spoken = stringResource(Res.string.magpie_chats_sheet_cost_spoken, amount) + ", " + source, small = true)
        MagpieQuiet(
            listOfNotNull(
                pluralStringResource(
                    if (chat.matched) Res.plurals.magpie_chats_n_requests else Res.plurals.magpie_chats_n_calls,
                    chatsQuantity(chat.requests),
                    magpieCount(chat.requests),
                ),
                if (failed > 0) stringResource(Res.string.magpie_chats_stat_failed, magpieCount(failed)) else null,
                if (chat.matched) null else stringResource(Res.string.moon_magpiea_chats_counted),
            ).joinToString(", "),
        )
        if (!match.exact) MagpieQuiet(stringResource(Res.string.magpie_chats_sheet_continues))
        if (chat.tokens.total > 0) ChatsTokensLine(chat.tokens)
        if (chat.models.any { it.name.isNotBlank() }) {
            MagpieLabel(
                stringResource(if (chat.matched) Res.string.magpie_chats_detail_models else Res.string.magpie_chats_sheet_model_hermes),
                Modifier.padding(top = 4.dp).semantics { heading() },
                maxLines = 2,
            )
            ChatsAnswered(chat)
        }
    }
}
