package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.voice.ChineseScript
import dev.hermeskotlin.core.voice.chineseScriptOf
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Languages
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the test converts: Traditional and Simplified mixed, as a recognizer can write them. */
internal const val DICT3_SCRIPT_SAMPLE = "我們今天說話，这个软件听写"

/**
 * Settings › Voice › Chinese script: As recognized, Simplified or Traditional, as a menu. Under a picked script a sample,
 * and the key that converts it the way dictation's words will be (or says that this device can't).
 */
@Composable
internal fun Dictation3ScriptRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val labels = ChineseScript.entries.associateWith { stringResource(dictation3ScriptLabel(it)) }
    val script = settings.dictation3.chineseScript
    DeviceChoice(
        title = stringResource(Res.string.dict3_zh_title),
        detail = stringResource(Res.string.moon_device_zh_short),
        options = ChineseScript.entries,
        picked = script,
        name = { labels.getValue(it) },
        icon = Glyphs.Languages,
        full = stringResource(Res.string.dict3_zh_detail),
    ) { choice -> onUpdate { it.copy(dictation3 = it.dictation3.copy(chineseScript = choice)) } }
    if (script == ChineseScript.AsSpoken) return
    var converted by remember(script) { mutableStateOf<String?>(null) }
    val now = converted
    DeviceState(
        when (now) {
            null -> Status.Neutral
            DICT3_SCRIPT_SAMPLE -> Status.Warning
            else -> Status.Ok
        },
        when (now) {
            null -> DICT3_SCRIPT_SAMPLE
            DICT3_SCRIPT_SAMPLE -> stringResource(Res.string.dict3_zh_unavailable)
            else -> stringResource(Res.string.moon_device_zh_tried, DICT3_SCRIPT_SAMPLE, now)
        },
    ) {
        DeviceLineKey(stringResource(Res.string.dict3_zh_try), onClick = { converted = chineseScriptOf(DICT3_SCRIPT_SAMPLE, script) })
    }
}

internal fun dictation3ScriptLabel(script: ChineseScript): StringResource = when (script) {
    ChineseScript.AsSpoken -> Res.string.dict3_zh_as_spoken
    ChineseScript.Simplified -> Res.string.dict3_zh_simplified
    ChineseScript.Traditional -> Res.string.dict3_zh_traditional
}
