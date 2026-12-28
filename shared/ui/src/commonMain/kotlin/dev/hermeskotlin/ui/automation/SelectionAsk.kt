package dev.hermeskotlin.ui.automation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.ThemeMode
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.LocalCodeWrap
import dev.hermeskotlin.designsystem.components.LocalGlow
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Languages
import dev.hermeskotlin.designsystem.icons.Lightbulb
import dev.hermeskotlin.designsystem.icons.MessageCircleQuestion
import dev.hermeskotlin.designsystem.icons.PenLine
import dev.hermeskotlin.designsystem.icons.Reply
import dev.hermeskotlin.designsystem.icons.SpellCheck
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.assistant.AssistantBackdrop
import dev.hermeskotlin.ui.assistant.OverAppPanel
import dev.hermeskotlin.ui.assistant.assistantCardFit
import dev.hermeskotlin.ui.assistant.overAppColumn
import dev.hermeskotlin.ui.components.ProvideAppWords
import dev.hermeskotlin.ui.entry3.QuickAction
import dev.hermeskotlin.ui.entry3.QuickActionGrid
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What "Ask Hermes" in another app's text-selection menu does with the selected text (after storm546's
 * hermes-companion-app AskActivity): each but [AskAbout] sends a prompt about it in a new chat at once, the user having
 * picked what to ask; [AskAbout] leaves the text quoted in the composer for a question of their own.
 */
enum class SelectionAction { Explain, Summarise, Translate, Reply, FixGrammar, Rewrite, AskAbout }

/** Whether [this] sends its prompt as soon as it's picked. */
val SelectionAction.sends: Boolean get() = this != SelectionAction.AskAbout

/** Longest selection taken: a whole page selected goes as its first part. */
const val SELECTION_ASK_MAX = 20_000

/**
 * The prompt [action] sends about [selected]: [template] (`%1$s` the selection, `%2$s` [language], the phone's language
 * as it names itself, for Translate). [AskAbout][SelectionAction.AskAbout] quotes the selection for a question below it.
 */
fun selectionPrompt(action: SelectionAction, template: String, selected: String, language: String): String {
    val text = selected.trim().take(SELECTION_ASK_MAX)
    if (action == SelectionAction.AskAbout) return text.lines().joinToString("\n") { "> $it" } + "\n\n"
    // One pass, so a selection that itself holds "%2$s" stays as it was.
    return Regex("%([12])\\\$s").replace(template) { if (it.groupValues[1] == "1") text else language }
}

private fun SelectionAction.label(): StringResource = when (this) {
    SelectionAction.Explain -> Res.string.port2_automation_sel_explain
    SelectionAction.Summarise -> Res.string.port2_automation_sel_summarise
    SelectionAction.Translate -> Res.string.port2_automation_sel_translate
    SelectionAction.Reply -> Res.string.port2_automation_sel_reply
    SelectionAction.FixGrammar -> Res.string.port2_automation_sel_grammar
    SelectionAction.Rewrite -> Res.string.port2_automation_sel_rewrite
    SelectionAction.AskAbout -> Res.string.port2_automation_sel_ask
}

private fun SelectionAction.template(): StringResource? = when (this) {
    SelectionAction.Explain -> Res.string.port2_automation_sel_prompt_explain
    SelectionAction.Summarise -> Res.string.port2_automation_sel_prompt_summarise
    SelectionAction.Translate -> Res.string.port2_automation_sel_prompt_translate
    SelectionAction.Reply -> Res.string.port2_automation_sel_prompt_reply
    SelectionAction.FixGrammar -> Res.string.port2_automation_sel_prompt_grammar
    SelectionAction.Rewrite -> Res.string.port2_automation_sel_prompt_rewrite
    SelectionAction.AskAbout -> null
}

private fun SelectionAction.icon(): ImageVector = when (this) {
    SelectionAction.Explain -> Glyphs.Lightbulb
    SelectionAction.Summarise -> Glyphs.FileText
    SelectionAction.Translate -> Glyphs.Languages
    SelectionAction.Reply -> Glyphs.Reply
    SelectionAction.FixGrammar -> Glyphs.SpellCheck
    SelectionAction.Rewrite -> Glyphs.PenLine
    SelectionAction.AskAbout -> Glyphs.MessageCircleQuestion
}

/**
 * The picker over the app the text was selected in: the selection, and what to ask about it. [onPick] gets the prompt
 * and whether it sends at once; tapping above the panel closes it.
 */
@Composable
fun SelectionAskSheet(selected: String, language: String, onPick: (prompt: String, send: Boolean) -> Unit, onDismiss: () -> Unit) {
    AutomationThemed { SelectionAskCard(selected, language, onPick, onDismiss) }
}

/**
 * [SelectionAskSheet] inside a theme already given (snapshots give theirs). It comes up on the assistant's horizon: the
 * question in the serif over the first lines of the selection, what Hermes can do with it at once, and the lit key for a
 * question of one's own, which stays in place while the rest scrolls in a short window.
 */
@Composable
internal fun SelectionAskCard(selected: String, language: String, onPick: (prompt: String, send: Boolean) -> Unit, onDismiss: () -> Unit) {
    // The words for each action, read now: a tap's handler can't read resources.
    val labels = SelectionAction.entries.associateWith { stringResource(it.label()) }
    val templates = SelectionAction.entries.associateWith { action -> action.template()?.let { stringResource(it) }.orEmpty() }
    fun pick(action: SelectionAction) = onPick(selectionPrompt(action, templates.getValue(action), selected, language), action.sends)

    // Half the assistant's veil: what was selected can still be read behind it.
    AssistantBackdrop(onClose = onDismiss, dim = 0.5f) {
        OverAppPanel { window ->
            Column(Modifier.overAppColumn(assistantCardFit(window).maxHeight)) {
                val scroll = rememberScrollState()
                Column(Modifier.weight(1f, fill = false).fadeWhereMore(scroll).verticalScroll(scroll)) {
                    SheetHeader(stringResource(Res.string.moon_assist_selection_title), selected.trim())
                    QuickActionGrid(SelectionAction.entries.filter { it.sends }.map { action -> QuickAction(action.icon(), labels.getValue(action)) { pick(action) } })
                }
                Button(
                    labels.getValue(SelectionAction.AskAbout),
                    onClick = { pick(SelectionAction.AskAbout) },
                    modifier = Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 12.dp, bottom = 16.dp),
                    size = ButtonSize.Large,
                    leadingIcon = SelectionAction.AskAbout.icon(),
                )
            }
        }
    }
}

/**
 * Luna's theme for a window of its own over another app (the selection picker, the ask bar's host): the app's
 * light or dark look, accent and text size, whatever the app behind looks like. Nothing until the settings are read.
 */
@Composable
internal fun AutomationThemed(content: @Composable () -> Unit) {
    val settings = org.koin.compose.koinInject<SettingsStore>().settings.collectAsState().value ?: return
    AutomationThemed(settings, content)
}

/** [AutomationThemed] with [settings] given, for previews and snapshots. */
@Composable
internal fun AutomationThemed(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val scheme = if (!dark) dev.hermeskotlin.ui.lunaLightScheme(settings) else dev.hermeskotlin.ui.darkStyleScheme(settings)
    val density = LocalDensity.current
    val palette = dev.hermeskotlin.ui.rememberAppAccent(settings.accent)
    hermesTheme(palette)(scheme) {
        CompositionLocalProvider(
            LocalAccentPalette provides palette,
            LocalAppSettings provides settings,
            LocalCodeWrap provides settings.wrapCode,
            LocalGlow provides settings.glow,
            LocalDensity provides Density(density.density, density.fontScale * settings.textSize.scale),
        ) {
            ProvideAppWords { content() }
        }
    }
}
