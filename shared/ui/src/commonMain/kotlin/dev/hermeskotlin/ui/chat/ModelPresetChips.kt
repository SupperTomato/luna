package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.ModelPreset
import dev.hermeskotlin.core.models.ReasoningEffort
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.models.displayProviderName
import dev.hermeskotlin.core.models.presetOf
import dev.hermeskotlin.core.models.withPreset
import dev.hermeskotlin.core.models.withoutPreset
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.chat_model_fast
import dev.hermeskotlin.ui.resources.moon_sheets_preset_fast
import dev.hermeskotlin.ui.resources.moon_sheets_presets
import dev.hermeskotlin.ui.resources.port_preset_remove
import dev.hermeskotlin.ui.resources.port_preset_save
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

/** The model setups one keeps: those [saved], the chat's [own], which can be saved too, and what becomes of one that is tapped. */
internal class ModelPresets(
    val saved: List<ModelPreset>,
    /** Null while the chat's model isn't one the gateway lists. */
    val own: ModelPreset?,
    val onApply: (ModelPreset) -> Unit,
    val onRemove: (ModelPreset) -> Unit,
    val onSave: (ModelPreset) -> Unit,
)

/**
 * The presets for a model sheet. Applying one switches the model, then (once the chat runs it) sets the thinking level and
 * fast mode it holds, so this stays in the sheet itself, not in a row of its list that can scroll away meanwhile.
 */
@Composable
internal fun rememberModelPresets(
    state: ChatState,
    picker: ModelPickerState,
    selection: ModelSelection,
    onSelectModel: (ModelOption) -> Unit,
    onSelectEffort: (ReasoningEffort) -> Unit,
    onFast: (Boolean) -> Unit,
    onSettings: ((AppSettings) -> AppSettings) -> Unit,
): ModelPresets {
    val option = selection.option
    val effort = state.effort(option)
    val fast = state.fastShown(option)
    // The preset being applied: its level and speed wait for the switch to its model, which they'd be lost in.
    var applying by remember { mutableStateOf<Pair<ModelOption, ModelPreset>?>(null) }
    LaunchedEffect(selection, applying) {
        val (model, preset) = applying ?: return@LaunchedEffect
        if (!selection.isCurrent(model)) return@LaunchedEffect
        presetFollowUps(preset, model, effort, fast).let { (newEffort, newFast) ->
            newEffort?.let(onSelectEffort)
            newFast?.let(onFast)
        }
        applying = null
    }
    return ModelPresets(
        saved = LocalAppSettings.current.modelPresets,
        own = remember(option, effort, fast) { presetOf(option, effort, fast) },
        onApply = { preset ->
            val model = picker.catalog?.find(preset.provider, preset.model)
                ?: ModelOption(preset.model, preset.provider, reasoning = preset.effort != null, fast = preset.fast != null)
            applying = model to preset
            if (!selection.isCurrent(model)) onSelectModel(model)
        },
        onRemove = { preset -> onSettings { it.copy(modelPresets = it.modelPresets.withoutPreset(preset)) } },
        onSave = { preset -> onSettings { it.copy(modelPresets = it.modelPresets.withPreset(preset)) } },
    )
}

/**
 * The saved setups as a named part of the list: the model, how it runs under that, and the moon full for the one the chat
 * runs. A tap sets the chat up that way, a long press removes the preset. Nothing while none is saved.
 */
@Composable
internal fun ModelPresetRows(presets: ModelPresets) {
    if (presets.saved.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val remove = stringResource(Res.string.port_preset_remove)
    Column {
        LunaSheetLabel(stringResource(Res.string.moon_sheets_presets))
        Column(Modifier.padding(horizontal = LunaSheetCardEdge)) {
            for (preset in presets.saved) key(preset.key) {
                PickLine(
                    selected = preset.key == presets.own?.key,
                    onClick = { presets.onApply(preset) },
                    onHold = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        presets.onRemove(preset)
                    },
                    holdLabel = remove,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(displayModelName(preset.model), style = lunaRowWords, color = Theme[colors][textColor])
                        Text(presetRuns(preset), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                    }
                }
            }
        }
        ModelPresetSave(presets)
    }
}

/** Keeps the chat's own setup as a preset; nothing where it is one already. */
@Composable
internal fun ModelPresetSave(presets: ModelPresets) {
    val own = presets.own ?: return
    if (presets.saved.any { it.key == own.key }) return
    ModelListAction(stringResource(Res.string.port_preset_save), onClick = { presets.onSave(own) })
}

/** How [preset]'s model runs with it, or who has the model where the preset holds neither a level nor fast mode. */
@Composable
private fun presetRuns(preset: ModelPreset): String {
    val level = ReasoningEffort.fromWire(preset.effort)?.let { effortLabel(it) }
    return when {
        preset.fast != true -> level ?: displayProviderName(preset.provider)
        level != null -> stringResource(Res.string.moon_sheets_preset_fast, level)
        else -> stringResource(Res.string.chat_model_fast)
    }
}

/**
 * What applying [preset] still has to set once the chat runs [model]: the thinking level and fast mode it holds, each
 * only when the model takes it and the chat isn't already there; null for nothing to change.
 */
internal fun presetFollowUps(
    preset: ModelPreset,
    model: ModelOption,
    effort: ReasoningEffort?,
    fast: Boolean,
): Pair<ReasoningEffort?, Boolean?> {
    val wantedEffort = ReasoningEffort.fromWire(preset.effort)?.takeIf { it in ReasoningEffort.choicesFor(model) && it != effort }
    val wantedFast = preset.fast?.takeIf { model.fast && it != fast }
    return wantedEffort to wantedFast
}
