package dev.hermeskotlin.ui.bots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.models.HiddenTurnRunner
import dev.hermeskotlin.core.models.MODEL_CHECK_PROMPT
import dev.hermeskotlin.core.models.classifyModelCheck
import dev.hermeskotlin.core.models.modelCheckKey
import dev.hermeskotlin.core.settings.ModelCheckResult
import dev.hermeskotlin.core.settings.ModelCheckStatus
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesDivider
import dev.hermeskotlin.ui.admin.LunaHermesFittedRow
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform
import kotlin.time.Clock

/**
 * The bot page's model test: one short hidden turn on the bot's profile with its saved model ("Reply with exactly: OK"),
 * after a yes, since it costs a turn. Under its name stands what the last one said, kept per gateway, provider and model.
 * Hidden without the app's objects (previews, tests).
 */
@Composable
internal fun BotModelCheckRow(profile: String, model: String?, provider: String?) {
    val koin = remember { KoinPlatform.getKoinOrNull() } ?: return
    val connection = remember { koin.getOrNull<GatewayConnection>() } ?: return
    val settings = remember { koin.getOrNull<SettingsStore>() } ?: return
    val scope = rememberCoroutineScope()
    val state by connection.state.collectAsState()
    val gateway = (state as? ConnectionState.Connected)?.gateway?.value
    val stored by (settings.settings).collectAsState()
    val modelName = model?.takeIf { it.isNotBlank() }
    val key = if (gateway != null && modelName != null) modelCheckKey(gateway, provider, modelName) else null
    val last = key?.let { stored?.modelsUsage?.modelChecks?.get(it) }
    var asking by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    LunaHermesDivider()
    LunaHermesFittedRow(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = LunaRowInset, vertical = 11.dp),
        controls = {
            Button(
                stringResource(Res.string.models_usage_check_run),
                onClick = { asking = true },
                enabled = !running && gateway != null,
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Small,
            )
        },
    ) {
        Text(stringResource(Res.string.models_usage_check_title), style = lunaRowWords, color = Theme[colors][text])
        ModelCheckLine(last, running)
    }
    Dialog(
        visible = asking,
        onDismissRequest = { asking = false },
        title = stringResource(Res.string.models_usage_check_title),
        message = stringResource(Res.string.models_usage_check_cost, modelName ?: stringResource(Res.string.bots_model_default)),
        actions = {
            Button(stringResource(Res.string.models_usage_cancel), onClick = { asking = false }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.models_usage_run), onClick = {
                asking = false
                running = true
                scope.launch {
                    try {
                        // No model or provider is sent: the bot's profile runs as configured, a named custom provider included.
                        val result = HiddenTurnRunner(connection).run(profile, null, null, MODEL_CHECK_PROMPT)
                        val check = classifyModelCheck(result, Clock.System.now().toEpochMilliseconds())
                        val at = gateway ?: return@launch
                        val checkKey = modelCheckKey(at, provider, result.model ?: modelName ?: "default")
                        settings.update { s -> s.copy(modelsUsage = s.modelsUsage.copy(modelChecks = s.modelsUsage.modelChecks + (checkKey to check))) }
                    } finally {
                        running = false
                    }
                }
            })
        },
    )
}

/** What the last test said, after a small moon: full once the model has answered, half lit while it is asked, dark until then. */
@Composable
internal fun ModelCheckLine(check: ModelCheckResult?, running: Boolean = false) {
    val status = check?.status.takeUnless { running }
    val words = when {
        running -> stringResource(Res.string.models_usage_check_running)
        check == null -> stringResource(Res.string.models_usage_check_never)
        check.status == ModelCheckStatus.Working -> stringResource(Res.string.moon_people_check_answered, ((check.latencyMs ?: 0) / 100 / 10.0).toString())
        check.status == ModelCheckStatus.Failed -> stringResource(Res.string.moon_people_check_failed, checkReason(check.reason))
        else -> stringResource(Res.string.models_usage_check_untested)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PhaseMark(
            lit = when {
                running -> 0.5f
                status == ModelCheckStatus.Working -> 1f
                else -> 0f
            },
            size = 10.dp,
            tone = when {
                running -> PhaseTone.Working
                status == ModelCheckStatus.Working -> PhaseTone.Lit
                else -> PhaseTone.Quiet
            },
        )
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][if (status == ModelCheckStatus.Failed) danger else textTertiary])
    }
}

@Composable
private fun checkReason(reason: String?): String = when (reason) {
    "auth", "auth_failed", "unauthorized" -> stringResource(Res.string.models_usage_reason_auth)
    "billing", "insufficient_credits", "payment_required" -> stringResource(Res.string.models_usage_reason_billing)
    "model_not_found", "model_resolution_failed" -> stringResource(Res.string.models_usage_reason_model)
    "rate_limit", "rate_limited" -> stringResource(Res.string.models_usage_reason_rate)
    "timeout" -> stringResource(Res.string.models_usage_reason_timeout)
    null -> "?"
    else -> reason
}
