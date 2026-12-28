package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.GevHostApi
import dev.hermeskotlin.core.admin.GevHostPressure
import dev.hermeskotlin.core.admin.GevPressure
import dev.hermeskotlin.core.admin.GevSeries
import dev.hermeskotlin.core.admin.SystemStats
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Status and updates › The gateway's computer, read every few seconds while the page is in sight (`/api/system/stats`):
 * processor and memory with a short history line, disk, load, uptime and the Hermes process, plus its memory and disk
 * pressure (`/api/status`). [first] is what the page read of it already, shown until the first live reading. Pause stops
 * reading. Nothing is read with the page away; nothing shown where the route 404s.
 */
@Composable
internal fun GevLiveHostStats(gateway: GatewayUrl, profile: String?, first: SystemStats? = null) {
    val api = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<GevHostApi>() }.getOrNull() } ?: return
    var live by remember(gateway) { mutableStateOf(true) }
    var stats by remember(gateway) { mutableStateOf<SystemStats?>(null) }
    var cpu by remember(gateway) { mutableStateOf(GevSeries()) }
    var memory by remember(gateway) { mutableStateOf(GevSeries()) }
    var pressure by remember(gateway) { mutableStateOf(GevHostPressure()) }
    var missing by remember(gateway) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(gateway, profile, live) {
        if (!live) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var tick = 0
            while (true) {
                when (val read = api.systemStats(gateway)) {
                    is ApiResult.Success -> {
                        stats = read.value
                        cpu = cpu.plus(read.value.cpuPercent)
                        memory = memory.plus(read.value.memory?.percent)
                    }
                    // An older Hermes without the route: the section stays away.
                    is ApiResult.Failed -> if (read.status == 404 && stats == null) {
                        missing = true
                        return@repeatOnLifecycle
                    }
                    else -> Unit
                }
                // Pressure moves slowly: every tenth reading.
                if (tick % 10 == 0) (api.status(gateway, profile) as? ApiResult.Success)?.let { pressure = GevHostPressure.reconcile(pressure, it.value) }
                tick++
                delay(GEV_HOST_STATS_MS)
            }
        }
    }
    if (missing) return
    val now = stats ?: first ?: return
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LunaGroupLabel(stringResource(Res.string.gwa3_host_title))
            val what = listOfNotNull(
                listOfNotNull(now.system, now.release).joinToString(" ").takeIf { it.isNotBlank() },
                now.arch,
                now.cpuCount?.let { pluralStringResource(Res.plurals.moon_admin_cores, it, it) },
            )
            if (what.isNotEmpty()) AdminHint(what.joinToString(", "))
        }
        Column(Modifier.padding(horizontal = LunaHermesTextInset), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            now.cpuPercent?.let { GevTrace(stringResource(Res.string.gev_host_cpu), "${it.toInt()}%", cpu) }
            now.memory?.let {
                GevTrace(stringResource(Res.string.gev_host_memory), stringResource(Res.string.moon_admin_of, bytesText(it.used), bytesText(it.total)), memory, strained = pressure.memory.short)
            }
            now.disk?.let {
                AdminMeter(
                    stringResource(Res.string.gev_host_disk), stringResource(Res.string.moon_admin_of, bytesText(it.used), bytesText(it.total)), it.share,
                    strained = pressure.disk.short || (it.share ?: 0f) > NEARLY_FULL,
                )
            }
            if (now.loadAvg.isNotEmpty()) AdminMeter(stringResource(Res.string.moon_admin_load), now.loadAvg.joinToString("  ") { oneDecimal(it) }, share = null)
            now.uptimeSeconds?.let {
                AdminMeter(
                    stringResource(Res.string.gev_host_uptime),
                    stringResource(Res.string.gev_host_uptime_value, (it / 86_400).toInt(), (it / 3_600 % 24).toInt(), (it / 60 % 60).toInt()), share = null,
                )
            }
            now.process?.let { process ->
                AdminMeter(
                    stringResource(Res.string.gev_host_process),
                    listOfNotNull(
                        process.pid?.let { "PID $it" },
                        process.rss?.let { bytesText(it) },
                        process.threads?.let { stringResource(Res.string.gev_host_threads, it) },
                    ).joinToString(", ").ifBlank { "?" },
                    share = null,
                )
            }
            if (pressure.suspectedOom) AdminOutcome(stringResource(Res.string.gev_pressure_oom), running = false, failed = true)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(if (live) Res.string.gev_host_live else Res.string.gev_host_paused),
                    style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.weight(1f),
                )
                Button(
                    stringResource(if (live) Res.string.gev_host_pause else Res.string.gev_host_resume),
                    onClick = { live = !live }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = if (live) Glyphs.Pause else Glyphs.Play,
                )
            }
        }
    }
}

/** Hermes itself says there is little left. */
private val GevPressure.short: Boolean get() = this == GevPressure.Critical || this == GevPressure.Elevated

/** A figure with its last readings drawn as a line under it. */
@Composable
private fun GevTrace(name: String, figure: String, series: GevSeries, strained: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AdminMeter(name, figure, share = null, strained = strained)
        GevSparkline(series, Theme[colors][if (strained) eclipse else accent], Modifier.fillMaxWidth().height(28.dp))
    }
}

/** The readings of [series] as one thin line, 0 to 100, the last one at the end. */
@Composable
internal fun GevSparkline(series: GevSeries, tint: Color, modifier: Modifier = Modifier) {
    val values = series.values
    val baseline = Theme[colors][stroke]
    Canvas(modifier.clearAndSetSemantics {}) {
        drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1f)
        if (values.size < 2) return@Canvas
        val step = size.width / (series.capacity - 1).coerceAtLeast(1)
        val start = size.width - step * (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = start + step * i
            val y = size.height - (v.coerceIn(0.0, 100.0) / 100.0).toFloat() * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, tint, style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private const val GEV_HOST_STATS_MS = 3_000L
