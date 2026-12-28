package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.GpuCard
import dev.hermeskotlin.core.admin.GpuTelemetry
import dev.hermeskotlin.core.admin.HostAwake
import dev.hermeskotlin.core.admin.HostExtrasApi
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class HostExtrasUiState(
    /** Null until read, or when the host plugin isn't there. */
    val awake: HostAwake? = null,
    val gpu: GpuTelemetry? = null,
)

/** The `kyllene-host` plugin's extras: keeping the host awake, and its GPUs' temperatures. Nothing shows without it. */
class HostExtrasViewModel(private val api: HostExtrasApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(HostExtrasUiState())
    val state: StateFlow<HostExtrasUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = HostExtrasUiState()
    }

    override fun refresh() {
        val url = gateway ?: return
        viewModelScope.launch {
            // Quietly nothing when the plugin isn't installed: a 404 is no row at all.
            (api.awake(url) as? ApiResult.Success)?.value?.let { awake -> if (gateway == url) _state.update { it.copy(awake = awake) } }
        }
    }

    /** One GPU read; called on a timer only while the page is on screen. */
    suspend fun readGpu(): Int {
        val url = gateway ?: return DEFAULT_GPU_S
        val read = api.gpu(url)
        if (gateway != url) return DEFAULT_GPU_S
        val telemetry = (read as? ApiResult.Success)?.value
        _state.update { it.copy(gpu = telemetry) }
        return (telemetry?.refreshSeconds ?: DEFAULT_GPU_S).coerceIn(5, 300)
    }

    fun setAwake(on: Boolean) = act("awake", { url, _ -> api.setAwake(url, on) }) { awake ->
        _state.update { it.copy(awake = awake) }
        awake.error?.let { notify(AdminNotice(raw = it, error = true)) }
    }

    companion object {
        private const val DEFAULT_GPU_S = 15
    }
}

/** What the host plugin adds under the gateway's computer: whether it may sleep, and how warm its graphics cards are. */
@Composable
internal fun HostExtrasSection(gateway: GatewayUrl, model: HostExtrasViewModel = koinViewModel()) {
    LaunchedEffect(gateway) { model.bind(gateway, null) }
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Temperatures are read only while this page is on screen and the app in front.
    LaunchedEffect(gateway, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) delay(model.readGpu() * 1_000L)
        }
    }
    val confirm = rememberAdminConfirm()
    val awake = state.awake
    val gpu = state.gpu
    if ((awake == null || !awake.supported) && (gpu == null || (gpu.cards.isEmpty() && gpu.errors.isEmpty()))) return
    if (awake != null && awake.supported) {
        val onAsk = AdminAsk(stringResource(Res.string.gwa3_awake_on), stringResource(Res.string.gwa3_awake_on_detail), stringResource(Res.string.gwa3_awake_on)) { model.setAwake(true) }
        val offAsk = AdminAsk(stringResource(Res.string.gwa3_awake_off), stringResource(Res.string.gwa3_awake_off_detail), stringResource(Res.string.gwa3_awake_off)) { model.setAwake(false) }
        LunaGroup(title = null) {
            SwitchRow(
                stringResource(Res.string.gwa3_awake),
                if (awake.awake) stringResource(Res.string.gwa3_awake_held, awake.mechanism ?: "?") else stringResource(Res.string.gwa3_awake_free),
                checked = awake.awake,
                onCheckedChange = { on -> confirm.ask(if (on) onAsk else offAsk) },
                enabled = busy == null,
            )
            notice?.let { AdminSaid(it, start = LunaHermesInset) }
        }
    }
    if (gpu != null) {
        gpu.cards.forEach { GpuTemperatures(it) }
        gpu.errors.forEach { AdminHint(it) }
        if (gpu.cards.isNotEmpty()) AdminHint(stringResource(Res.string.moon_admin_gpu_scale))
    }
    AdminConfirmSheet(confirm)
}

/** One graphics card: its name, and each of its sensors on the fixed scale the card reports. */
@Composable
private fun GpuTemperatures(card: GpuCard) {
    Column(Modifier.padding(horizontal = LunaHermesTextInset), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            listOfNotNull(card.name.ifBlank { card.vendor }, if (card.stale) stringResource(Res.string.gwa3_gpu_stale) else null).joinToString(", "),
            style = lunaRowWords, color = Theme[colors][text],
        )
        for (sensor in card.sensors) {
            AdminMeter(
                gpuSensorLabel(sensor.name),
                sensor.celsius?.let { "${it.toInt()} °C" + (sensor.slowdownCelsius?.let { s -> " / ${s.toInt()}" } ?: "") } ?: "?",
                sensor.fraction,
                strained = sensor.nearSlowdown,
            )
        }
    }
}

@Composable
private fun gpuSensorLabel(name: String): String = when (name) {
    "edge" -> stringResource(Res.string.gwa3_gpu_edge)
    "hotspot" -> stringResource(Res.string.gwa3_gpu_hotspot)
    "memory" -> stringResource(Res.string.gwa3_gpu_memory)
    else -> stringResource(Res.string.gwa3_gpu_core)
}
