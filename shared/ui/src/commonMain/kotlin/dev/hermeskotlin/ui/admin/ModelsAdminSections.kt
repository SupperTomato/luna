package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.admin.ModelCapability
import dev.hermeskotlin.core.admin.ModelCapabilityOverride
import dev.hermeskotlin.core.admin.ModelsAdminApi
import dev.hermeskotlin.core.admin.MoaConfig
import dev.hermeskotlin.core.admin.MoaPreset
import dev.hermeskotlin.core.admin.MoaSlot
import dev.hermeskotlin.core.admin.modelOverrides
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.ActionRow
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** One of the models a preset asks, by its place in it. */
private class AskedModel(val preset: MoaPreset, val index: Int, val slot: MoaSlot)

/**
 * The Providers page's model sections: the mixture-of-agents presets (`/api/model/moa`), each on a pane of its own, and
 * what each model is declared to handle (`model_overrides`: pictures, tools, reasoning), a row a model with its switches
 * in a sheet. Hidden where the app's objects aren't there.
 */
@Composable
internal fun ModelsAdminSections(gateway: GatewayUrl, profile: String?, defaultProvider: String, defaultModel: String) {
    val api = remember { KoinPlatform.getKoinOrNull()?.getOrNull<ModelsAdminApi>() } ?: return
    val scope = rememberCoroutineScope()
    val forms = rememberAdminForm()
    var moa by remember(gateway, profile) { mutableStateOf<MoaConfig?>(null) }
    var overrides by remember(gateway, profile) { mutableStateOf<List<ModelCapabilityOverride>>(emptyList()) }
    var problem by remember(gateway, profile) { mutableStateOf<String?>(null) }
    var revision by remember { mutableStateOf(0) }
    LaunchedEffect(gateway, profile, revision) {
        (api.moa(gateway, profile) as? ApiResult.Success)?.value?.let { moa = it }
        (api.savedConfig(gateway, profile) as? ApiResult.Success)?.value?.let { overrides = modelOverrides(it) }
    }
    fun saveMoa(next: MoaConfig) = scope.launch {
        val result = api.saveMoa(gateway, profile, next)
        problem = if (result is ApiResult.Success) null else result.errorMessage.orEmpty()
        revision++
    }
    val providerLabel = stringResource(Res.string.models_usage_field_provider)
    val modelLabel = stringResource(Res.string.models_usage_field_model)
    val saveLabel = stringResource(Res.string.models_usage_save)
    fun slotForm(title: String, slot: MoaSlot?, onSave: (MoaSlot) -> Unit) = AdminForm(
        title, null,
        listOf(AdminField("provider", providerLabel, initial = slot?.provider.orEmpty()), AdminField("model", modelLabel, initial = slot?.model.orEmpty())),
        saveLabel,
    ) { onSave(MoaSlot(it["provider"].orEmpty().trim(), it["model"].orEmpty().trim(), slot?.enabled ?: true)) }
    var asked by remember(gateway, profile) { mutableStateOf<AskedModel?>(null) }
    var declared by remember(gateway, profile) { mutableStateOf<Pair<String, String>?>(null) }
    val referenceTitle = stringResource(Res.string.models_usage_moa_reference)

    moa?.takeIf { it.presets.isNotEmpty() }?.let { config ->
        val aggregatorTitle = stringResource(Res.string.models_usage_moa_aggregator)
        val addTitle = stringResource(Res.string.models_usage_moa_add)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LunaGroupLabel(stringResource(Res.string.models_usage_moa))
            AdminHint(stringResource(Res.string.models_usage_moa_intro))
            for (preset in config.presets) {
                LunaGroup(title = null) {
                    SwitchRow(
                        title = preset.name,
                        detail = listOfNotNull(
                            pluralStringResource(Res.plurals.moon_admin_moa_asks, preset.references.size, preset.references.size),
                            stringResource(Res.string.models_usage_moa_default).takeIf { preset.name == config.defaultPreset },
                        ).joinToString(", "),
                        checked = preset.enabled,
                        onCheckedChange = { on -> saveMoa(config.with(preset.copy(enabled = on))) },
                    )
                    preset.references.forEachIndexed { i, slot ->
                        Divider()
                        LunaValueRow(slot.model.ifBlank { "?" }, referenceTitle, slot.provider, onClick = { asked = AskedModel(preset, i, slot) })
                    }
                    Divider()
                    LunaValueRow(preset.aggregator.model.ifBlank { "?" }, aggregatorTitle, preset.aggregator.provider, onClick = {
                        forms.open(slotForm(aggregatorTitle, preset.aggregator) { s -> saveMoa(config.with(preset.copy(aggregator = s))) })
                    })
                    Divider()
                    ActionRow(addTitle, Glyphs.Plus) {
                        forms.open(slotForm(addTitle, null) { s -> saveMoa(config.with(preset.copy(references = preset.references + s))) })
                    }
                }
            }
            problem?.let { AdminSaid(AdminNotice(raw = it, error = true), start = LunaHermesInset) }
        }
        AdminSheet(asked, onDismiss = { asked = null }) { one ->
            SheetHeader(one.slot.model.ifBlank { "?" }, one.slot.provider)
            SheetAction(stringResource(Res.string.common_change), Glyphs.Pencil, onClick = {
                asked = null
                forms.open(slotForm(referenceTitle, one.slot) { s -> saveMoa(config.with(one.preset.withReference(one.index, s))) })
            })
            SheetAction(stringResource(Res.string.common_remove), Glyphs.Trash2, destructive = true, onClick = {
                asked = null
                saveMoa(config.with(one.preset.copy(references = one.preset.references.filterIndexed { j, _ -> j != one.index })))
            })
        }
    }

    val shown = overrides + listOfNotNull(
        ModelCapabilityOverride(defaultProvider, defaultModel).takeIf { defaultModel.isNotBlank() && overrides.none { o -> o.provider == defaultProvider && o.model == defaultModel } },
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LunaGroupLabel(stringResource(Res.string.models_usage_caps_section))
        AdminHint(stringResource(Res.string.models_usage_caps_intro))
        for (entry in shown) {
            val can = ModelCapability.entries.filter { entry[it] == true }
            AdminRow(
                entry.model,
                if (can.isEmpty()) stringResource(Res.string.models_usage_caps_catalog) else can.map { capabilityName(it) }.joinToString(", "),
                seed = entry.provider, more = entry.provider,
                onClick = { declared = entry.provider to entry.model },
            )
        }
        AdminRow(stringResource(Res.string.models_usage_caps_add), icon = Glyphs.Plus, wide = true, onClick = {
            forms.open(
                AdminForm(
                    providerLabel, null,
                    listOf(AdminField("provider", providerLabel, initial = defaultProvider), AdminField("model", modelLabel)),
                    saveLabel,
                ) { fields ->
                    val provider = fields["provider"].orEmpty().trim()
                    val model = fields["model"].orEmpty().trim()
                    if (provider.isNotEmpty() && model.isNotEmpty()) scope.launch {
                        // Declared by its first switch: pictures, the one Hermes otherwise routes around a custom model.
                        api.setCapability(gateway, profile, provider, model, ModelCapability.Vision, true)
                        revision++
                    }
                },
            )
        })
    }
    // Read from the list each time, so a switch shows what the gateway has kept.
    AdminSheet(declared?.let { (provider, model) -> shown.firstOrNull { it.provider == provider && it.model == model } }, onDismiss = { declared = null }) { entry ->
        LunaSheetTitle(entry.model, entry.provider)
        LunaSheetCard {
            for (capability in ModelCapability.entries) {
                val value = entry[capability]
                SwitchRow(
                    title = capabilityName(capability),
                    detail = if (value == null) stringResource(Res.string.models_usage_caps_catalog) else null,
                    checked = value == true,
                    onCheckedChange = { on ->
                        scope.launch {
                            val result = api.setCapability(gateway, profile, entry.provider, entry.model, capability, on)
                            problem = if (result is ApiResult.Success) null else result.errorMessage.orEmpty()
                            revision++
                        }
                    },
                )
            }
            problem?.let { AdminSaid(AdminNotice(raw = it, error = true), start = LunaHermesInset) }
        }
    }
    AdminFormDialog(forms.form, onDismiss = forms::dismiss)
}

private fun MoaPreset.withReference(index: Int, slot: MoaSlot) = copy(references = references.mapIndexed { i, s -> if (i == index) slot else s })

/** What the user declared for [capability]; null where Hermes's catalog decides. */
private operator fun ModelCapabilityOverride.get(capability: ModelCapability): Boolean? = when (capability) {
    ModelCapability.Vision -> vision
    ModelCapability.Tools -> tools
    ModelCapability.Reasoning -> reasoning
}

@Composable
private fun capabilityName(capability: ModelCapability): String = stringResource(
    when (capability) {
        ModelCapability.Vision -> Res.string.models_usage_cap_vision
        ModelCapability.Tools -> Res.string.models_usage_cap_tools
        ModelCapability.Reasoning -> Res.string.models_usage_cap_reasoning
    },
)
