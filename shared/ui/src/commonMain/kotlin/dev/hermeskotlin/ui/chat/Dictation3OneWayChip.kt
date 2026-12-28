package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.hermeskotlin.designsystem.icons.ArrowUpRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.stringResource

/**
 * Over a spoken draft (as dictation left it, or with a voice memo) with Settings › Voice › One-way voice notes on: the
 * line that says it goes one-way, and turns that off (or on again) for this message.
 */
@Composable
internal fun Dictation3OneWayChip(actions: ChatActions) {
    val d3 = actions.dictation3 ?: return
    val oneWay = d3.oneWay ?: return
    if (!LocalAppSettings.current.dictation3.oneWay) return
    val choice by oneWay.choice.collectAsState()
    // Read so a memo added or taken out, or the text edited, redraws it.
    val staged by (d3.memoTray?.staged ?: MutableStateFlow(emptyList())).collectAsState()
    val typed = actions.composer.text.toString()
    if (staged.isEmpty() && !d3.spokenDraft(typed)) return
    val on = choice ?: true
    ComposerLine(
        stringResource(if (on) Res.string.moon_composer_oneway_on else Res.string.dict3_oneway_off),
        icon = Glyphs.ArrowUpRight,
        action = stringResource(if (on) Res.string.sessions_turn_off else Res.string.dict3_oneway_chip),
        onAction = oneWay::toggle,
    )
}
