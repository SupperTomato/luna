package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Spoken4PrefixRule
import dev.hermeskotlin.core.settings.Spoken4Settings
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Quote
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat, what one says in it (spoken4): the rules one's opening words set off, then the question
 * before a spoken request that does something, and the time to speak after stopping what is read. None of it is on until
 * asked for.
 */
@Composable
internal fun Spoken4ChatSettings(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val prefs = settings.spoken4
    fun set(change: (Spoken4Settings) -> Spoken4Settings) = onUpdate { it.copy(spoken4 = change(it.spoken4)) }
    Divider()
    PrefixRules(prefs.prefixRules) { at, rule ->
        set { now ->
            val rules = now.prefixRules.toMutableList()
            when {
                at in rules.indices -> if (rule == null) rules.removeAt(at) else rules[at] = rule
                rule != null && rules.size < RULES_MOST -> rules.add(rule)
            }
            now.copy(prefixRules = rules)
        }
    }
    Divider()
    DevicePart(stringResource(Res.string.moon_device_chat_say))
    DeviceSwitch(
        title = stringResource(Res.string.spoken4_ahead_title),
        short = stringResource(Res.string.moon_device_confirm_short),
        full = stringResource(Res.string.spoken4_ahead_detail),
        checked = prefs.goAhead,
        onCheckedChange = { on -> set { it.copy(goAhead = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.spoken4_stop_title),
        short = stringResource(Res.string.moon_device_stop_short),
        full = stringResource(Res.string.spoken4_stop_detail),
        checked = prefs.stopHold,
        onCheckedChange = { on -> set { it.copy(stopHold = on) } },
    )
}

/** A rule open in its sheet: its place in the list, past its end for one being added. */
private class OpenRule(val at: Int, val rule: Spoken4PrefixRule?)

/**
 * The rules, in the order they are tried: the opening words, and what they add or whom they ask. A tap opens one, the key
 * under them a new one. [onSave] gets its place and the rule, or null to take it out.
 */
@Composable
private fun PrefixRules(rules: List<Spoken4PrefixRule>, onSave: (Int, Spoken4PrefixRule?) -> Unit) {
    var open by remember { mutableStateOf<OpenRule?>(null) }
    // Kept while the sheet goes down, so it doesn't empty first.
    var shown by remember { mutableStateOf<OpenRule?>(null) }
    open?.let { shown = it }
    DevicePart(
        stringResource(Res.string.spoken4_prefix_title),
        stringResource(Res.string.moon_device_prefix_short),
        stringResource(Res.string.spoken4_prefix_detail),
    )
    rules.forEachIndexed { at, rule ->
        LunaLinkRow(
            title = rule.trigger,
            subtitle = listOf(rule.text, rule.bot, rule.model).filter { it.isNotBlank() }.joinToString(", ").ifEmpty { null },
            icon = Glyphs.Quote,
            onClick = { open = OpenRule(at, rule) },
        )
    }
    if (rules.size < RULES_MOST) {
        DeviceKeys {
            Button(
                stringResource(Res.string.spoken4_prefix_add),
                onClick = { open = OpenRule(rules.size, null) },
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Small,
            )
        }
    }
    BottomSheet(visible = open != null, onDismiss = { open = null }) {
        shown?.let { editing ->
            // Each opening starts with the rule as it is saved.
            key(editing) {
                Spoken4RuleEditor(editing.rule) { rule ->
                    onSave(editing.at, rule)
                    open = null
                }
            }
        }
    }
}

/**
 * One rule in its sheet: the words that set it off, the text it puts before the request, and the bot or model it goes to.
 * [save] gets the rule, or null when it is taken out.
 */
@Composable
internal fun ColumnScope.Spoken4RuleEditor(rule: Spoken4PrefixRule?, save: (Spoken4PrefixRule?) -> Unit) {
    val trigger = rememberTextFieldState(rule?.trigger.orEmpty())
    val words = rememberTextFieldState(rule?.text.orEmpty())
    val bot = rememberTextFieldState(rule?.bot.orEmpty())
    val model = rememberTextFieldState(rule?.model.orEmpty())
    val provider = rememberTextFieldState(rule?.provider.orEmpty())
    SheetHeader(rule?.trigger ?: stringResource(Res.string.spoken4_prefix_add))
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TextField(trigger, Modifier.fillMaxWidth(), label = stringResource(Res.string.spoken4_prefix_trigger))
            TextField(words, Modifier.fillMaxWidth(), label = stringResource(Res.string.spoken4_prefix_text))
            TextField(bot, Modifier.fillMaxWidth(), label = stringResource(Res.string.spoken4_prefix_bot))
            TextField(model, Modifier.fillMaxWidth(), label = stringResource(Res.string.spoken4_prefix_model))
            TextField(provider, Modifier.fillMaxWidth(), label = stringResource(Res.string.spoken4_prefix_provider))
        }
        if (rule != null) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                SheetAction(stringResource(Res.string.spoken4_queue_remove), Glyphs.Trash2, onClick = { save(null) }, destructive = true)
            }
        }
    }
    Box(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 18.dp)) {
        Button(
            stringResource(Res.string.spoken4_prefix_save),
            onClick = {
                save(
                    Spoken4PrefixRule(
                        trigger = trigger.text.toString().trim().take(80),
                        text = words.text.toString().trim().take(500),
                        model = model.text.toString().trim().take(150),
                        provider = provider.text.toString().trim().take(80),
                        bot = bot.text.toString().trim().take(100),
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = trigger.text.any { it.isLetterOrDigit() },
        )
    }
}

/** The most rules one can keep. */
private const val RULES_MOST = 20
