package dev.hermeskotlin.wear

import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Text
import dev.hermeskotlin.wearlink.CallPicture
import dev.hermeskotlin.wearlink.WatchAccent
import kotlinx.coroutines.delay

/**
 * A live call: the words said last in the serif in the middle of the page, and the light on the Moon's edge answering to
 * whoever speaks. Your own words stand in quotes. Three keys stand on the disc: End in the middle, and at its sides the
 * microphone and the volume; they keep their places whatever the words need, so Hang up never leaves the dial.
 */
@Composable
internal fun CallScreen(call: WatchCallState, mood: WatchMood, moving: Boolean, title: String, onMute: () -> Unit, onEnd: () -> Unit) {
    val context = LocalContext.current
    val state = callState(call).text()
    val said = call.caption?.takeIf { it.isNotBlank() && call.stage == CallStage.Live }?.let { lastWords(it, CALL_WORDS) }
    val speaker = stringResource(if (call.captionIsVoice) R.string.wear_history_assistant else R.string.wear_history_you)
    WatchPage {
        MoonRim(mood, level = call.level, moving = moving, near = CALL_NEAR)
        Column(
            Modifier.fillMaxWidth().height(maxHeight * rimTop(CALL_NEAR)).padding(top = pageTop(), bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CallHead(call, title)
            Box(Modifier.weight(1f).fillMaxWidth(0.74f), contentAlignment = Alignment.Center) {
                // From the end: the newest words and the state stay in view, what was said before them is a scroll away.
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        if (said == null) state else if (call.captionIsVoice) said else stringResource(R.string.wear_said, said),
                        if (said == null) Modifier else Modifier.semantics { contentDescription = "$speaker: $said" },
                        style = serif(18, line = 22), textAlign = TextAlign.Center,
                    )
                    if (said != null) Text(state, style = sans(12, FontWeight.Medium, moodInk(mood)), textAlign = TextAlign.Center)
                }
            }
        }
        val foot = footMargin()
        // Beside the middle one and a little higher, as the disc falls away to both sides.
        val side = 55.dp.onDial
        val sideFoot = foot + 11.dp.onDial
        MoonKey(
            if (call.muted) R.drawable.ic_mic_off else R.drawable.ic_mic,
            stringResource(if (call.muted) R.string.wear_unmute else R.string.wear_mute),
            onMute,
            Modifier.align(Alignment.BottomCenter).padding(bottom = sideFoot).offset(x = -side),
            // Off, the microphone is what one most likely comes back to: the one lit thing left on the page.
            look = if (call.muted) KeyLook.Lit else KeyLook.Bare,
            enabled = call.stage == CallStage.Live,
        )
        MoonKey(R.drawable.ic_close, stringResource(R.string.wear_end_call), onEnd, Modifier.align(Alignment.BottomCenter).padding(bottom = foot))
        MoonKey(
            R.drawable.ic_volume, stringResource(R.string.wear_volume), { showCallVolume(context) },
            Modifier.align(Alignment.BottomCenter).padding(bottom = sideFoot).offset(x = side),
            look = KeyLook.Bare,
        )
    }
}

/** Who the call is with, with their picture where the phone sent one, and how long it has gone on: one quiet line under the clock. */
@Composable
private fun CallHead(call: WatchCallState, title: String) {
    val picture = remember(call.id, call.scope, call.picture) { callPicture(call) }
    val since = call.liveSince?.takeIf { call.stage == CallStage.Live }
    Row(
        Modifier.widthIn(max = 124.dp.onDial),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (picture != null) {
            Image(picture, contentDescription = null, modifier = Modifier.size(16.dp.onDial).clip(CircleShape), contentScale = ContentScale.Crop)
        }
        Text(
            title, Modifier.weight(1f, fill = false).semantics { heading() },
            style = sans(12, FontWeight.Medium, InkQuiet), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (since != null) CallTimer(since)
    }
}

/** The picture of the call's target, once it is confirmed to be this call's and small enough to draw. */
private fun callPicture(call: WatchCallState): ImageBitmap? {
    val bytes = call.scope?.let { call.picture?.bytesFor(call.id, it) } ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth !in 1..CallPicture.MAX_EDGE || bounds.outHeight !in 1..CallPicture.MAX_EDGE) return null
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}

/** The time on the call, counting: only this redraws each second, and only while it shows. */
@Composable
private fun CallTimer(since: Long) {
    val now by produceState(SystemClock.elapsedRealtime(), since) {
        while (true) {
            value = SystemClock.elapsedRealtime()
            delay(1000 - (value - since) % 1000)
        }
    }
    Text(callTimer(now - since), style = sans(12, FontWeight.Medium, InkQuiet).copy(fontFeatureSettings = "tnum"), maxLines = 1)
}

/** The system's own call volume, shown for the call's stream. */
private fun showCallVolume(context: Context) {
    context.getSystemService(AudioManager::class.java)
        ?.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
}

/** How long a call has been on, as a call screen shows it: 04:07, or 1:02:03 past an hour. */
internal fun callTimer(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    fun two(n: Long) = n.toString().padStart(2, '0')
    val clock = two(s % 3600 / 60) + ":" + two(s % 60)
    return if (s >= 3600) "${s / 3600}:$clock" else clock
}

/** The light in a call: half lit while it connects or Hermes is on a request, the voice's, yours, or out while you're muted. */
internal fun callMood(call: WatchCallState): WatchMood = when (call.stage) {
    CallStage.Starting, CallStage.Connecting -> WatchMood.Working
    CallStage.Live -> when {
        call.muted -> WatchMood.Muted
        call.thinking -> WatchMood.Working
        call.speaking -> WatchMood.Speaking
        else -> WatchMood.Listening
    }
    CallStage.Ended -> if (call.error != null) WatchMood.Failed else WatchMood.Idle
}

/** What a call is doing, where only its stage and Hermes's work matter (the chats, the watch face). */
internal fun callCaption(call: WatchCallState): WatchLine = when (call.stage) {
    CallStage.Starting -> WatchLine.Res(R.string.wear_call_starting)
    CallStage.Connecting -> WatchLine.Res(R.string.wear_call_connecting)
    CallStage.Live -> when {
        call.muted -> WatchLine.Res(R.string.wear_call_muted)
        call.thinking -> call.working?.let { WatchLine.Res(R.string.wear_call_working, listOf(it)) } ?: WatchLine.Res(R.string.wear_call_thinking)
        else -> WatchLine.Res(R.string.wear_call_live)
    }
    CallStage.Ended -> call.error?.let(WatchLine::Raw) ?: WatchLine.Res(R.string.wear_call_ended)
}

/** The same on the call's own page, which also says who is heard. */
internal fun callState(call: WatchCallState): WatchLine = when {
    call.stage != CallStage.Live || call.muted || call.thinking -> callCaption(call)
    call.speaking -> WatchLine.Res(R.string.wear_now_speaking)
    else -> WatchLine.Res(R.string.wear_now_listening)
}

/**
 * Hermes needs you: the eclipse over the page, who calls in the serif, why, and the two answers side by side. It shows
 * only the caller and the reason, never the question or approval payload. Answering is asked aloud, in a call; declining
 * leaves the question waiting on the phone, so neither key is a danger.
 */
@Composable
fun RingScreen(title: String, approval: Boolean, onDecline: () -> Unit, onAnswer: () -> Unit, agent: Boolean = false, accent: WatchAccent? = null) {
    LunaWatchTheme(accent) {
        WatchPage {
            val moon = 76.dp.onDial
            val key = WatchTarget.onDial
            val foot = maxOf(footMargin(), 20.dp.onDial)
            // Its lower half, over the page's upper edge.
            EclipsedMoon(Modifier.align(Alignment.TopCenter).offset(y = moon * -0.54f).size(moon))
            Box(
                Modifier.fillMaxSize().padding(top = moon * 0.46f + 4.dp, bottom = foot + key + 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.fillMaxWidth(0.76f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(title, Modifier.semantics { heading() }, style = serif(19, line = 22), textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(ringReason(approval, agent)), style = sans(13, FontWeight.Medium, Eclipse, line = 17), textAlign = TextAlign.Center)
                }
            }
            RingKeys(onDecline, onAnswer, Modifier.align(Alignment.BottomCenter).padding(bottom = foot).fillMaxWidth(0.73f))
        }
    }
}

/**
 * Decline and Answer, equally easy to hit. Both in words, or, where one of the words is too long to stand beside the
 * other, both as a handset, put down and picked up; a screen reader hears the words either way. Their outer corners turn
 * with the dial, which would cut squarer ones.
 */
@Composable
private fun RingKeys(onDecline: () -> Unit, onAnswer: () -> Unit, modifier: Modifier) {
    val decline = stringResource(R.string.wear_decline)
    val answer = stringResource(R.string.wear_answer)
    val measurer = rememberTextMeasurer()
    val style = sans(14, FontWeight.SemiBold)
    BoxWithConstraints(modifier) {
        val room = with(LocalDensity.current) { ((maxWidth - KeyGap) / 2 - 16.dp).toPx() }
        val words = remember(measurer, decline, answer, style, room) {
            listOf(decline, answer).all { measurer.measure(it, style = style, maxLines = 1, softWrap = false).size.width <= room }
        }
        val outer = 20.dp.onDial
        val low = 30.dp.onDial
        val left = RoundedCornerShape(topStart = outer, topEnd = KeyInner, bottomEnd = KeyInner, bottomStart = low)
        val right = RoundedCornerShape(topStart = KeyInner, topEnd = outer, bottomEnd = low, bottomStart = KeyInner)
        Row(horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
            WatchKey(decline, onDecline, Modifier.weight(1f), icon = R.drawable.ic_call_end.takeUnless { words }, shape = left)
            WatchKey(answer, onAnswer, Modifier.weight(1f), look = KeyLook.Lit, icon = R.drawable.ic_call.takeUnless { words }, shape = right)
        }
    }
}

/** Why Hermes calls, never what it asks: [agent], it called on its own, and says why on the call. */
@StringRes
internal fun ringReason(approval: Boolean, agent: Boolean = false): Int = when {
    agent -> R.string.wear_ring_agent
    approval -> R.string.wear_ring_approval
    else -> R.string.wear_ring_question
}

private val KeyGap = 6.dp

/** The corners the two keys have towards each other. */
private val KeyInner = 12.dp

/** How near the edge comes in a call: not all the way, so that it is flat enough for three keys to stand on. */
private const val CALL_NEAR = 0.7f

/** The most of what is being said that a call shows, in characters: about what the page holds, and a scroll of what came before. */
private const val CALL_WORDS = 160
