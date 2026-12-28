package dev.hermeskotlin.ui.bots

import androidx.compose.runtime.Composable
import dev.hermeskotlin.ui.admin.LunaHermesDivider
import dev.hermeskotlin.ui.voice.BotPhoneVoicePicker
import dev.hermeskotlin.ui.voice.GatewayVoicePicker

/**
 * The voices of a bot's page, so each bot sounds different: the voice Hermes speaks its replies in, picked from the
 * provider's list with a sample ("Hi, I'm [label]") and saved into the bot's own config at once; and, on a phone, the phone
 * voice that reads its replies when the phone reads them. Rows for a pane of theirs.
 */
@Composable
internal fun VoiceOutput3BotVoiceRows(profile: String, label: String) {
    val hairline: @Composable () -> Unit = { LunaHermesDivider() }
    GatewayVoicePicker(profile = profile, botName = label, divider = hairline)
    BotPhoneVoicePicker(profile = profile, divider = hairline)
}
