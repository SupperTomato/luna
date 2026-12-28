package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.media.AudioWave
import dev.hermeskotlin.core.media.AudioWaveCache
import dev.hermeskotlin.core.media.AudioWaveDecoder
import dev.hermeskotlin.core.media.PlaySource
import dev.hermeskotlin.core.media.poolPeaks
import dev.hermeskotlin.core.media.waveBarCount
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.ui.LocalAppSettings

/** The chat's waveforms, by clip key, so scrolling back doesn't decode a clip twice. */
private val waves = AudioWaveCache()

/** The platform's decoder for waveforms; null where there's none (the desktop). */
internal expect fun platformAudioWaveDecoder(): AudioWaveDecoder?

/**
 * [media]'s waveform and measured length (Settings › Voice › Waveforms on audio clips): at once for a clip already in
 * memory, else once it has been played ([started]), so opening a chat never downloads its clips. Null until then.
 */
@Composable
internal fun rememberAudioWave(media: PlayableMedia, resolve: (suspend () -> PlaySource)?, started: Boolean): AudioWave? {
    if (!LocalAppSettings.current.voiceOutput3.waveforms) return null
    val decoder = remember { platformAudioWaveDecoder() } ?: return null
    var wave by remember(media.key) { mutableStateOf(waves.get(media.key)) }
    val ready = media.bytes != null || started
    LaunchedEffect(media.key, ready) {
        if (wave != null || !ready) return@LaunchedEffect
        val source = media.bytes?.let { PlaySource.Bytes(it) } ?: runCatching { resolve?.invoke() }.getOrNull() ?: return@LaunchedEffect
        val decoded = decoder.decode(source)
        waves.put(media.key, decoded)
        wave = decoded
    }
    return wave
}

/** The status line with the clip's measured length added while it isn't playing ("Audio, 0:42"). */
internal fun statusWithLength(line: String, state: PlaybackState, wave: AudioWave?): String {
    val length = wave?.durationMs?.takeIf { it > 0 } ?: return line
    return if (state.key == null) "$line, ${formatPlayTime(length)}" else line
}

/**
 * The clip as one thin line that rises with its loudness, the way the Moon's edge shows its mountains: lit as far as it has
 * played, with a small moon where the sound is. Tapped or dragged it moves there (a slider to a screen reader), from the
 * start edge in right-to-left layouts too. [onSeek] null: drawn only (not loaded yet).
 */
@Composable
internal fun AudioWaveBar(peaks: FloatArray, state: PlaybackState, durationMs: Long, onSeek: ((Long) -> Unit)?) {
    val duration = state.durationMs?.takeIf { it > 0 } ?: durationMs.takeIf { it > 0 }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: duration?.let { (state.positionMs.toFloat() / it).coerceIn(0f, 1f) } ?: 0f
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val played = Theme[colors][accentText]
    val rest = Theme[colors][textMuted]
    val line = remember { Path() }
    fun at(x: Float, width: Int): Float = (x / width).coerceIn(0f, 1f).let { if (rtl) 1f - it else it }
    val seek = onSeek?.takeIf { duration != null }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(MinTouchTarget)
            .semantics {
                stateDescription = playTimeLabel(state.positionMs, duration)
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                if (seek != null) {
                    setProgress { target ->
                        seekPosition(target, duration)?.let(seek)
                        true
                    }
                }
            }
            .then(
                if (seek == null) Modifier else Modifier
                    .pointerInput(duration, rtl) { detectTapGestures { o -> seekPosition(at(o.x, size.width), duration)?.let(seek) } }
                    .pointerInput(duration, rtl) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragging = at(it.x, size.width) },
                            onDragEnd = {
                                dragging?.let { f -> seekPosition(f, duration)?.let(seek) }
                                dragging = null
                            },
                            onDragCancel = { dragging = null },
                            onHorizontalDrag = { change, _ -> dragging = at(change.position.x, size.width) },
                        )
                    },
            ),
    ) {
        val count = waveBarCount(size.width, WAVE_STEP.toPx(), 0f)
        if (count < 2) return@Canvas
        val heights = poolPeaks(peaks, count)
        val stroke = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round)
        val rise = WAVE_RISE.toPx()
        val foot = (size.height + rise) / 2
        line.rewind()
        line.ridge(count, size.width, foot, rise, rtl) { heights[it] }
        val reached = size.width * fraction
        val here = if (rtl) size.width - reached else reached
        clipRect(left = if (rtl) 0f else here, right = if (rtl) here else size.width) { drawPath(line, rest, style = stroke) }
        if (reached > 0f) clipRect(left = if (rtl) here else 0f, right = if (rtl) size.width else here) { drawPath(line, played, style = stroke) }
        // It swells under the finger, which covers it.
        if (state.key != null) drawCircle(played, (if (dragging == null) 5.dp else 7.dp).toPx(), Offset(here, foot - rise * ridgeAt(heights, fraction)))
    }
}

/**
 * Adds one line through [count] points, two or more, spread from the start edge over [width]: each stands as far over
 * [foot] as its [value] (0 to 1) of [rise], and the line is smooth between them.
 */
internal fun Path.ridge(count: Int, width: Float, foot: Float, rise: Float, rtl: Boolean = false, value: (Int) -> Float) {
    val step = width / (count - 1)
    fun x(i: Int) = if (rtl) width - i * step else i * step
    fun y(i: Int) = foot - rise * value(i).coerceIn(0f, 1f)
    moveTo(x(0), y(0))
    for (i in 1 until count) {
        val middle = (x(i - 1) + x(i)) / 2
        cubicTo(middle, y(i - 1), middle, y(i), x(i), y(i))
    }
}

/** How high a [ridge] of [heights] stands [fraction] of the way along it, near enough to set something on the line. */
internal fun ridgeAt(heights: FloatArray, fraction: Float): Float {
    if (heights.isEmpty()) return 0f
    val along = fraction.coerceIn(0f, 1f) * (heights.size - 1)
    val before = along.toInt()
    val after = minOf(before + 1, heights.lastIndex)
    val past = along - before
    return heights[before] + (heights[after] - heights[before]) * past * past * (3f - 2f * past)
}

/** How far apart the points of a clip's line are, and how far the loudest rises. */
private val WAVE_STEP = 5.dp
private val WAVE_RISE = 24.dp
