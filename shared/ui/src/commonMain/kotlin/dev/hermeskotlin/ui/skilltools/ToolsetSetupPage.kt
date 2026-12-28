package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.capabilities.Toolset
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.skilltools.ToolsetEnvVar
import dev.hermeskotlin.core.skilltools.ToolsetProvider
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmSheet
import dev.hermeskotlin.ui.admin.AdminField
import dev.hermeskotlin.ui.admin.AdminForm
import dev.hermeskotlin.ui.admin.AdminFormDialog
import dev.hermeskotlin.ui.admin.AdminLoadError
import dev.hermeskotlin.ui.admin.AdminLoading
import dev.hermeskotlin.ui.admin.AdminNews
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminPage
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminSessionExpiry
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminSheetKey
import dev.hermeskotlin.ui.admin.AdminWell
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.admin.rememberAdminForm
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.workspace.DangerWords
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The words of the page's questions, read once in composition for its click handlers. */
private class SetupWords(
    val use: String, val useAsk: St3Words, val clear: String, val clearAsk: St3Words, val post: String, val postConfirm: String,
    val postAsk: St3Words, val model: String, val modelAsk: St3Words, val keysTitle: St3Words, val keysDetail: String, val save: String,
)

@Composable
private fun rememberSetupWords() = SetupWords(
    use = stringResource(Res.string.st3_setup_use),
    useAsk = st3Words(Res.string.st3_setup_use_ask, 2),
    clear = stringResource(Res.string.st3_setup_clear),
    clearAsk = st3Words(Res.string.st3_setup_clear_ask, 1),
    post = stringResource(Res.string.st3_setup_post),
    postConfirm = stringResource(Res.string.st3_setup_post_confirm),
    postAsk = st3Words(Res.string.st3_setup_post_ask, 2),
    model = stringResource(Res.string.st3_setup_model),
    modelAsk = st3Words(Res.string.st3_setup_model_ask, 2),
    keysTitle = st3Words(Res.string.st3_setup_keys_title, 1),
    keysDetail = stringResource(Res.string.st3_setup_keys_detail),
    save = stringResource(Res.string.st3_setup_keys_save),
)

/**
 * One toolset: what it is for, its switch ([onEnabled]) and the tools it brings, then what does its work: the providers
 * to choose from and the model. A provider's sheet holds the keys it needs, which are typed once, sent to the gateway's
 * own key store and never shown again, and its install step.
 */
@Composable
internal fun ToolsetSetupPage(gateway: SavedGateway, profile: String?, toolset: Toolset, onBack: () -> Unit, onChanged: () -> Unit, onEnabled: (Boolean) -> Unit) {
    val model: ToolsetSetupViewModel = koinViewModel(key = "st3-toolset-${profile ?: "default"}")
    LaunchedEffect(gateway, profile, toolset.name) {
        model.onChanged = onChanged
        model.bind(gateway.gatewayUrl, profile)
        model.open(toolset)
    }
    DisposableEffect(model) { onDispose { model.unbind() } }
    AdminSessionExpiry(model, onBack)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val forms = rememberAdminForm()
    val words = rememberSetupWords()
    // The provider whose sheet is open, by its name.
    var opened by remember(toolset.name) { mutableStateOf<String?>(null) }
    val config = state.config
    AdminPage(toolset.label, onBack, subtitle = toolsetLine(toolset), loading = config == null && state.loadError == null, onRefresh = model::refresh) {
        AdminNews(notice)
        if (toolset.description.isNotBlank()) PageSentence(toolset.description.trim())
        LunaGroup(title = null) { SwitchRow(stringResource(Res.string.moon_skills_use), null, toolset.enabled, onEnabled) }
        if (toolset.tools.isNotEmpty()) {
            PagePart(stringResource(Res.string.moon_skills_server_brings)) {
                Box(Modifier.padding(horizontal = LunaRowInset)) {
                    CopyableOnDesktop { Text(toolset.tools.joinToString(", "), style = Theme[typography][code], color = Theme[colors][textSecondary]) }
                }
            }
        }
        val error = state.loadError
        when {
            config == null -> if (error != null) AdminLoadError(error, model::refresh) else AdminLoading()
            !config.hasCategory || config.providers.isEmpty() -> PageParagraph(stringResource(Res.string.st3_setup_nothing))
            else -> {
                PagePart(stringResource(Res.string.st3_setup_providers)) {
                    PageParagraph(stringResource(Res.string.st3_setup_intro))
                    Column {
                        for (provider in config.providers) {
                            val active = provider.name == config.activeProvider
                            AdminRow(
                                provider.name, providerLine(provider, active),
                                lineInk = if (active && !provider.ready && provider.status.isNotEmpty()) PhaseTone.NeedsYou.color() else Theme[colors][textTertiary],
                                end = if (active) { { PhaseMark(1f) } } else null,
                                onClick = { opened = provider.name },
                            )
                        }
                    }
                }
            }
        }
        state.postSetup?.let { run ->
            PagePart(words.post) {
                val stands = when {
                    run.running -> Res.string.st3_setup_post_running
                    run.failed -> Res.string.st3_setup_post_failed
                    else -> Res.string.st3_setup_post_done
                }
                AdminOutcome(stringResource(stands), running = run.running, failed = run.failed, modifier = Modifier.padding(horizontal = LunaRowInset))
                if (run.lines.isNotEmpty()) AdminWell(run.lines)
            }
        }
        state.models?.let { models ->
            LunaGroup(words.model, flat = true) {
                for (choice in models.models) {
                    val name = choice.display.ifBlank { choice.id }
                    val current = choice.id == models.current
                    AdminRow(
                        name, listOf(choice.speed, choice.strengths, choice.price).filter { it.isNotBlank() }.joinToString(", "),
                        modifier = Modifier.semantics { selected = current }, enabled = busy == null || current,
                        end = if (current) { { PhaseMark(1f) } } else null,
                        onClick = { if (!current) confirm.ask(AdminAsk(words.model, words.modelAsk.of(toolset.label, name), words.use) { model.selectModel(choice.id) }) },
                    )
                }
            }
        }
    }
    AdminSheet(
        of = config?.providers?.firstOrNull { it.name == opened }, onDismiss = { opened = null },
        keys = { provider ->
            val active = provider.name == config?.activeProvider
            // What it asks next has a sheet of its own, so this one goes first.
            if (!active) {
                AdminSheetKey(
                    words.use, enabled = busy == null, loading = busy == "provider",
                    onClick = { opened = null; confirm.ask(AdminAsk(words.use, words.useAsk.of(toolset.label, provider.name), words.use) { model.selectProvider(provider.name) }) },
                )
            }
            if (provider.envVars.isNotEmpty()) {
                AdminSheetKey(
                    stringResource(Res.string.moon_skills_keys_enter), enabled = busy == null, loading = busy == "keys", variant = if (active) ButtonVariant.Primary else ButtonVariant.Secondary,
                    onClick = {
                        opened = null
                        forms.open(
                            AdminForm(
                                title = words.keysTitle.of(provider.name),
                                message = words.keysDetail,
                                fields = provider.envVars.map { k -> AdminField(k.key, k.prompt.ifBlank { k.key }, password = true, required = false, supporting = k.url) },
                                confirm = words.save,
                            ) { values -> model.saveKeys(values) },
                        )
                    },
                )
            }
            provider.postSetup?.takeIf { it.isNotBlank() }?.let { step ->
                val installing = state.postSetup?.running == true
                AdminSheetKey(
                    words.post, enabled = busy == null && !installing, loading = installing, variant = ButtonVariant.Secondary,
                    onClick = { opened = null; confirm.ask(AdminAsk(words.post, words.postAsk.of(provider.name, step), words.postConfirm) { model.runPostSetup(step) }) },
                )
            }
        },
    ) { provider ->
        LunaSheetTitle(provider.name, providerLine(provider, active = provider.name == config?.activeProvider).ifEmpty { null })
        if (provider.envVars.isNotEmpty()) {
            LunaSheetLabel(stringResource(Res.string.st3_setup_keys))
            for (key in provider.envVars) {
                KeyLine(key, enabled = busy == null) {
                    opened = null
                    confirm.ask(AdminAsk(words.clear, words.clearAsk.of(key.key), words.clear, destructive = true) { model.clearKey(key.key) })
                }
            }
        }
    }
    AdminConfirmSheet(confirm)
    AdminFormDialog(forms.form, forms::dismiss)
}

/** On or off, and how many tools it brings, or that it waits for its setup. */
@Composable
internal fun toolsetLine(toolset: Toolset): String = listOfNotNull(
    stringResource(if (toolset.enabled) Res.string.gwa3_on else Res.string.gwa3_off),
    when {
        !toolset.configured -> stringResource(Res.string.moon_skills_toolset_waits)
        toolset.tools.isNotEmpty() -> pluralStringResource(Res.plurals.sessions_tools_count, toolset.tools.size, toolset.tools.size)
        else -> null
    },
).joinToString(", ")

/** That it does the work, what the gateway says of it, and whether it can. */
@Composable
private fun providerLine(provider: ToolsetProvider, active: Boolean): String = listOfNotNull(
    stringResource(Res.string.st3_setup_in_use).takeIf { active },
    provider.badge.ifBlank { null },
    provider.tag.ifBlank { null },
    when {
        provider.ready -> stringResource(Res.string.st3_setup_ready)
        provider.status.isEmpty() -> null
        else -> stringResource(Res.string.st3_setup_not_ready, provider.status.replace('_', ' '))
    },
).joinToString(", ").replaceFirstChar { it.uppercase() }

/** A key a provider needs: what it is, what it is called, whether the gateway has it and where one gets it. One that's there can be taken away. */
@Composable
private fun KeyLine(key: ToolsetEnvVar, enabled: Boolean, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (key.prompt.isNotBlank() && key.prompt != key.key) Text(key.prompt, style = lunaRowWords, color = Theme[colors][text])
        Text(key.key, style = Theme[typography][code], color = Theme[colors][textSecondary])
        val stands = stringResource(if (key.isSet) Res.string.st3_setup_key_set else Res.string.st3_setup_key_unset)
        CopyableOnDesktop {
            Text(listOfNotNull(stands, key.url?.takeIf { it.isNotBlank() }).joinToString(", ").replaceFirstChar { it.uppercase() }, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        if (key.isSet) DangerWords(stringResource(Res.string.st3_setup_clear_named, key.key), onClear, enabled = enabled)
    }
}
