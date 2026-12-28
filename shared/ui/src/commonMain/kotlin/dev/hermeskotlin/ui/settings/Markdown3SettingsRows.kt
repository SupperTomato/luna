package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Markdown3LinkRule
import dev.hermeskotlin.core.settings.Markdown3RevealSpeed
import dev.hermeskotlin.core.settings.Markdown3Settings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource

/**
 * How the text of a chat is drawn: how a reply flows in, what becomes of its footnotes, what Luna says about it, and
 * Markdown in the user's own messages. Each row starts with its divider.
 */
@Composable
internal fun Markdown3SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val m = settings.markdown3
    fun set(change: (Markdown3Settings) -> Markdown3Settings) = onUpdate { it.copy(markdown3 = change(it.markdown3)) }
    Divider()
    Field(stringResource(Res.string.markdown3_settings_reveal), stringResource(Res.string.markdown3_settings_reveal_detail)) {
        LunaChoices(Markdown3RevealSpeed.entries, m.revealSpeed, onSelect = { speed -> set { it.copy(revealSpeed = speed) } }) { speed ->
            stringResource(
                when (speed) {
                    Markdown3RevealSpeed.Off -> Res.string.markdown3_settings_reveal_off
                    Markdown3RevealSpeed.Slow -> Res.string.markdown3_settings_reveal_slow
                    Markdown3RevealSpeed.Standard -> Res.string.markdown3_settings_reveal_standard
                    Markdown3RevealSpeed.Fast -> Res.string.markdown3_settings_reveal_fast
                },
            )
        }
    }
    Divider()
    SwitchRow(
        title = stringResource(Res.string.markdown3_settings_footnotes),
        detail = stringResource(Res.string.markdown3_settings_footnotes_detail),
        checked = m.footnoteChips,
        onCheckedChange = { on -> set { it.copy(footnoteChips = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.markdown3_settings_reply_chips),
        detail = stringResource(Res.string.markdown3_settings_reply_chips_detail),
        checked = m.replyChips,
        onCheckedChange = { on -> set { it.copy(replyChips = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.markdown3_settings_prompts),
        detail = stringResource(Res.string.markdown3_settings_prompts_detail),
        checked = m.markdownInPrompts,
        onCheckedChange = { on -> set { it.copy(markdownInPrompts = on) } },
    )
}

/** What in a reply leads somewhere: notes in Obsidian with the vault they open in, and the user's own rules. Each row starts with its divider. */
@Composable
internal fun Markdown3LinkRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val m = settings.markdown3
    fun set(change: (Markdown3Settings) -> Markdown3Settings) = onUpdate { it.copy(markdown3 = change(it.markdown3)) }
    Divider()
    SwitchRow(
        title = stringResource(Res.string.markdown3_settings_obsidian),
        detail = stringResource(Res.string.markdown3_settings_obsidian_detail),
        checked = m.obsidianLinks,
        onCheckedChange = { on -> set { it.copy(obsidianLinks = on) } },
    )
    if (m.obsidianLinks) {
        Divider()
        Field(stringResource(Res.string.markdown3_settings_vault), stringResource(Res.string.markdown3_settings_vault_detail)) {
            val typed = remember { TextFieldState(m.obsidianVault) }
            LaunchedEffect(typed) {
                @OptIn(kotlinx.coroutines.FlowPreview::class)
                snapshotFlow { typed.text.toString() }.drop(1).debounce(600).collect { vault -> set { it.copy(obsidianVault = vault.trim()) } }
            }
            TextField(state = typed, placeholder = stringResource(Res.string.markdown3_settings_vault_placeholder))
        }
    }
    Divider()
    Field(stringResource(Res.string.markdown3_settings_rules), stringResource(Res.string.markdown3_settings_rules_detail)) {
        LinkRules(m.autoLinkRules) { rules -> set { it.copy(autoLinkRules = rules) } }
    }
}

/** The rules there are, each with its key to remove it, and a key for one more, whose fields stay away until it is pressed. */
@Composable
private fun LinkRules(rules: List<Markdown3LinkRule>, onChange: (List<Markdown3LinkRule>) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rules.forEachIndexed { index, rule ->
            LinkRuleRow(rule, onRemove = { onChange(rules.filterIndexed { i, _ -> i != index }) })
        }
        if (adding) {
            LinkRuleForm(
                onAdd = { rule ->
                    adding = false
                    onChange(rules + rule)
                },
                onCancel = { adding = false },
            )
        } else {
            Button(
                stringResource(Res.string.markdown3_settings_rule_add),
                onClick = { adding = true },
                variant = ButtonVariant.Secondary,
                leadingIcon = Glyphs.Plus,
            )
        }
    }
}

/** What a rule looks for and, under it, where it leads. Both whole, as a pattern cut short can't be told from another. */
@Composable
private fun LinkRuleRow(rule: Markdown3LinkRule, onRemove: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(rule.pattern, style = Theme[typography][code], color = Theme[colors][text])
            Text(rule.url, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        IconButton(
            Glyphs.X,
            contentDescription = stringResource(Res.string.markdown3_settings_rule_remove),
            onClick = onRemove,
            // The cross ends where the switches do; the room for a finger round it reaches past them.
            modifier = Modifier.offset(x = LunaRowInset),
        )
    }
}

/** A new rule: its pattern and the address, each saying what is wrong with it once both are there. */
@Composable
private fun LinkRuleForm(onAdd: (Markdown3LinkRule) -> Unit, onCancel: () -> Unit) {
    val pattern = rememberTextFieldState()
    val address = rememberTextFieldState()
    val patternText = pattern.text.toString()
    val addressText = address.text.toString()
    val problem = markdown3RuleProblem(patternText, addressText)
    TextField(
        state = pattern,
        label = stringResource(Res.string.moon_settings_rule_pattern),
        placeholder = RULE_PATTERN,
        error = if (problem == Markdown3RuleProblem.Pattern) stringResource(Res.string.markdown3_settings_rule_bad_pattern) else null,
        autofocus = true,
    )
    TextField(
        state = address,
        label = stringResource(Res.string.moon_settings_rule_address),
        placeholder = RULE_ADDRESS,
        error = if (problem == Markdown3RuleProblem.Address) stringResource(Res.string.markdown3_settings_rule_bad_url) else null,
    )
    LunaHermesActions {
        Button(
            stringResource(Res.string.markdown3_settings_rule_add),
            onClick = { onAdd(Markdown3LinkRule(patternText, addressText.trim())) },
            enabled = problem == null,
            variant = ButtonVariant.Secondary,
        )
        Button(stringResource(Res.string.common_cancel), onClick = onCancel, variant = ButtonVariant.Ghost)
    }
}

/** What the two empty fields show: a rule that makes a tracker's ticket numbers into links. */
private const val RULE_PATTERN = "ENG-[0-9]+"
private const val RULE_ADDRESS = "https://tracker.example/\$0"

internal enum class Markdown3RuleProblem { Empty, Pattern, Address }

/** What's wrong with a rule about to be added, or null when it can be: a pattern that compiles, an `https://` address. */
internal fun markdown3RuleProblem(pattern: String, url: String): Markdown3RuleProblem? = when {
    pattern.isEmpty() || url.isBlank() -> Markdown3RuleProblem.Empty
    runCatching { Regex(pattern) }.isFailure || Regex(pattern).matches("") -> Markdown3RuleProblem.Pattern
    !url.trim().startsWith("https://") || url.trim().length <= "https://".length -> Markdown3RuleProblem.Address
    else -> null
}
