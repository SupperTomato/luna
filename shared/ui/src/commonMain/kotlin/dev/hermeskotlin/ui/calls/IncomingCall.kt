package dev.hermeskotlin.ui.calls

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Phone
import dev.hermeskotlin.designsystem.icons.PhoneOff
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.approvals3.Approvals3DeclineNotes
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.ProvideAppWords
import dev.hermeskotlin.ui.darkStyleScheme
import dev.hermeskotlin.ui.rememberAppAccent
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.CallAudioOutputButton
import dev.hermeskotlin.ui.voice.FootKey
import dev.hermeskotlin.ui.voice.LunaVoiceGround
import dev.hermeskotlin.ui.voice.LunaVoiceKey
import dev.hermeskotlin.ui.voice.LunaVoiceKeys
import dev.hermeskotlin.ui.voice.LunaVoiceNotice
import dev.hermeskotlin.ui.voice.LunaVoicePage
import dev.hermeskotlin.ui.voice.LunaVoiceState
import dev.hermeskotlin.ui.voice.RouteSwitch
import dev.hermeskotlin.ui.voice.VoicePage
import dev.hermeskotlin.ui.voice.VoicePhase
import dev.hermeskotlin.ui.voice.VoiceRim
import dev.hermeskotlin.ui.voice.VoiceSign
import dev.hermeskotlin.ui.voice.VoiceWords
import dev.hermeskotlin.ui.voice.muteKey
import dev.hermeskotlin.ui.voice.mutedAside
import dev.hermeskotlin.ui.voice.rememberRouteSwitch
import dev.hermeskotlin.ui.voice.voiceRim
import dev.hermeskotlin.ui.voice.voiceSign
import dev.hermeskotlin.ui.voice.voiceWordsBefore
import dev.hermeskotlin.ui.voice.voiceWordsNow
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.time.TimeSource

/**
 * The full screen an approval or a question rings with while the phone is locked or its screen is off: who's
 * calling and why, Answer or Decline. Always dark, as calls are. The question itself isn't shown here, over the
 * lock screen: Answer unlocks first, then Hermes asks it on the call ([InCallScreen]), or the chat opens on it.
 */
@Composable
fun IncomingCallScreen(
    caller: String,
    why: String,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    /** Decline with a note (approvals3); null hides it. [typedNote]: a typed note too, not just the quick ones. */
    onDeclineNote: ((String) -> Unit)? = null,
    typedNote: Boolean = false,
) {
    val settings = koinInject<SettingsStore>().settings.collectAsState().value ?: return
    val palette = rememberAppAccent(settings.accent)
    hermesTheme(palette)(darkStyleScheme(settings)) {
        CompositionLocalProvider(LocalAccentPalette provides palette) {
            ProvideAppWords { IncomingCallView(caller, why, onAnswer, onDecline, onDeclineNote, typedNote) }
        }
    }
}

/**
 * The screen itself, stateless so previews can draw it: who's calling, in the largest serif, and why under it; at the foot
 * the Moon's edge with the caller's own world ([RisingWorld]) coming up behind it, and on it Decline and Answer, the lit
 * one. The two keys are measured first, so they stay on a cover screen and with the decline notes open, which scroll.
 */
@Composable
internal fun IncomingCallView(
    caller: String,
    why: String,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onDeclineNote: ((String) -> Unit)? = null,
    typedNote: Boolean = false,
) {
    // The words come first: as they take the room (a long name, the notes opened), the world sets behind the edge.
    var room by remember { mutableIntStateOf(0) }
    var taken by remember { mutableIntStateOf(0) }
    LunaVoicePage(
        top = {
            LunaVoiceState(
                VoiceSign.Connecting,
                stringResource(Res.string.call_title),
                Modifier.padding(horizontal = PageGutter).semantics(mergeDescendants = true) {},
            )
        },
        middle = { page ->
            Column(Modifier.weight(1f).fillMaxWidth().onSizeChanged { room = it.height }.verticalScrollWithBar()) {
                Column(Modifier.onSizeChanged { taken = it.height }.padding(top = page.layout.air, bottom = 8.dp)) {
                    CallerAndWhy(caller, why, page)
                    if (onDeclineNote != null) {
                        // Its key has air of its own round its words, which stand on the page's margin.
                        Box(
                            Modifier.padding(
                                start = PageGutter - ButtonSize.Small.horizontalPadding,
                                end = PageGutter - ButtonSize.Small.horizontalPadding,
                                top = if (page.layout.roomy) 16.dp else 4.dp,
                            ),
                        ) { Approvals3DeclineNotes(typedNote, onDeclineNote) }
                    }
                }
            }
        },
        ground = { page ->
            val measures = callMeasures(page.height)
            val free = with(LocalDensity.current) { (room - taken).toDp() } - 12.dp
            val rise by animateDpAsState(
                minOf(measures.world * WORLD_SHOWS, free).coerceAtLeast(0.dp),
                if (lunaMotionAllowed()) tween(RISE_MS, easing = LinearOutSlowInEasing) else snap(),
                label = "rise",
            )
            Box {
                RisingWorld(caller, measures.world, rise, Modifier.matchParentSize())
                LunaVoiceGround(VoiceRim.Working, level = 0f, layout = page.layout) {
                    Row(Modifier.widthIn(max = 440.dp).fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            LunaVoiceKey(Glyphs.PhoneOff, stringResource(Res.string.call_decline), onDecline, disc = measures.main)
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            LunaVoiceKey(Glyphs.Phone, stringResource(Res.string.call_answer), onAnswer, lit = true, disc = measures.main)
                        }
                    }
                }
            }
        },
    )
}

/** What a call's screen gives the caller's [world] while it rings, and its [main] keys. */
@Immutable
internal data class CallMeasures(val world: Dp, val main: Dp)

/** The measures for a window [height] tall, its system bars taken off: the world gives way before the words and the keys. */
internal fun callMeasures(height: Dp): CallMeasures = when {
    // A cover screen, or a phone on its side.
    height < 480.dp -> CallMeasures(world = 88.dp, main = 60.dp)
    height < 600.dp -> CallMeasures(world = 132.dp, main = 64.dp)
    else -> CallMeasures(world = (height * 0.26f).coerceIn(150.dp, 232.dp), main = 72.dp)
}

@Composable
private fun CallerAndWhy(caller: String, why: String, page: VoicePage) {
    val roomy = page.layout.roomy
    Text(
        caller,
        style = Theme[typography][if (roomy) display else title].atMost(page.across * 0.135f),
        color = Theme[colors][text],
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = PageGutter),
    )
    Text(
        why,
        style = voiceWordsBefore(page.across, roomy),
        color = Theme[colors][textSecondary],
        modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = if (roomy) 10.dp else 4.dp),
    )
}

/**
 * Who calls, as the world that is always theirs ([World]), [across] wide and risen [rise] over the top of the ground it
 * comes up behind. Its picture is made for a list, so it's cut to a clean disc here, with a lit limb, and sinks into the
 * night toward the ground.
 */
@Composable
private fun RisingWorld(caller: String, across: Dp, rise: Dp, modifier: Modifier) {
    val night = Theme[colors][background]
    val lit = Theme[colors][limb]
    val glowing = LocalGlow.current
    Box(
        modifier
            // Its size is its own: the ground stays as tall as its keys.
            .wrapContentSize(Alignment.TopCenter, unbounded = true)
            .offset { IntOffset(0, -rise.roundToPx()) }
            .size(across)
            .drawWithCache {
                val r = size.minDimension / 2
                val disc = Path().apply { addOval(Rect(Offset.Zero, size)) }
                val dusk = Brush.verticalGradient(
                    0f to night.copy(alpha = 0f), 0.24f to night.copy(alpha = 0.10f), 0.5f to night.copy(alpha = 0.52f), 0.74f to night.copy(alpha = 0.92f), 1f to night,
                )
                val air = Brush.radialGradient(0.7f to lit.copy(alpha = 0.16f), 0.8f to lit.copy(alpha = 0.05f), 1f to lit.copy(alpha = 0f), radius = r * WORLD_AIR)
                val line = Stroke(1.2.dp.toPx())
                val edge = Brush.verticalGradient(0f to lit.copy(alpha = 0.85f), 0.3f to lit.copy(alpha = 0.4f), 0.62f to lit.copy(alpha = 0f))
                onDrawWithContent {
                    if (glowing) drawCircle(air, radius = r * WORLD_AIR)
                    clipPath(disc) {
                        // A little over its size, so that the disc's edge is this one and not the picture's.
                        scale(1.05f) { this@onDrawWithContent.drawContent() }
                        drawRect(dusk)
                    }
                    drawCircle(edge, radius = r - line.width / 2, style = line)
                }
            },
    ) { World(caller, size = across) }
}

/** How much of the caller's world shows over the Moon's edge, how far its light reaches round it, and how long it takes to rise. */
private const val WORLD_SHOWS = 0.62f
private const val WORLD_AIR = 1.36f
private const val RISE_MS = 1_400

/**
 * A call picked up: Hermes on the line. Who it is, how long it's been, what's being said as captions, and
 * Mute and End, as a phone call shows them. No chat behind it; Hermes asks and listens by voice.
 */
@Composable
fun InCallScreen(model: PhoneCallModel) {
    val settings = koinInject<SettingsStore>().settings.collectAsState().value ?: return
    val state = model.state.collectAsState().value ?: return
    val palette = rememberAppAccent(settings.accent)
    // The call's length, from when it was picked up.
    val since = remember { TimeSource.Monotonic.markNow() }
    val seconds by produceState(0L) {
        while (true) {
            value = since.elapsedNow().inWholeSeconds
            delay(1_000)
        }
    }
    hermesTheme(palette)(darkStyleScheme(settings)) {
        CompositionLocalProvider(LocalAccentPalette provides palette) {
            ProvideAppWords { InCallView(state, seconds, onMute = model::toggleMute, onEnd = model::hangUp) }
        }
    }
}

/**
 * The call screen itself, stateless so previews can draw it: the voice screen's page with who is on the line and the time
 * running at its top. The words are the voice screen's too ([VoiceWords]); on the Moon's ground stand Mute, End and where
 * the voice comes out.
 */
@Composable
internal fun InCallView(state: PhoneCallState, seconds: Long, onMute: () -> Unit, onEnd: () -> Unit) {
    val voice = state.voice
    // What each of you said last, kept here: the voice only has what is being said.
    var yours by remember { mutableStateOf<String?>(null) }
    var its by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(voice.caption, voice.captionIsVoice) {
        val said = voice.caption ?: return@LaunchedEffect
        if (voice.captionIsVoice) its = said else yours = said
    }
    // A refused switch of the output is said for a moment, and each one anew.
    val route = rememberRouteSwitch(voice.audioOutput.takeUnless { state.ended })
    val refused = route?.refused ?: 0
    LaunchedEffect(route, refused) {
        if (refused != 0) {
            delay(4_000)
            route?.forget()
        }
    }
    LunaVoicePage(
        top = { CallLine(state, seconds) },
        middle = { page ->
            val room = Modifier.weight(1f).fillMaxWidth()
            if (state.ended) CallOver(state, page, room) else VoiceWords(voice, lastReply = its, yours = yours, page = page, modifier = room)
            if (!state.ended && state.error != null) {
                LunaVoiceNotice(Glyphs.TriangleAlert, state.error, Modifier.padding(horizontal = PageGutter, vertical = 8.dp).announced(), tint = Theme[colors][eclipse], maxLines = 6)
            }
        },
        ground = { page ->
            LunaVoiceGround(
                voiceRim(callSign(state)),
                voice.level,
                page.layout,
                trouble = state.error != null,
                between = {
                    if (refused != 0) {
                        LunaVoiceNotice(
                            Glyphs.TriangleAlert,
                            stringResource(Res.string.call_audio_output_error),
                            Modifier.padding(horizontal = PageGutter, vertical = 4.dp).announced(),
                            tint = Theme[colors][eclipse],
                        )
                    }
                },
            ) {
                CallKeys(state, route, callMeasures(page.height).main, onMute, onEnd)
            }
        },
    )
}

/** Who's on the line and what the call is doing, Muted beside that while it applies, and at the end how long it has been. */
@Composable
private fun CallLine(state: PhoneCallState, seconds: Long) {
    val status = callStatus(state, seconds)
    val words = callStatusText(status)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PageGutter).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LunaVoiceState(
            callSign(state),
            // Once it's over the page itself says so (CallOver).
            if (state.ended) state.caller else words,
            Modifier.weight(1f).padding(end = 16.dp),
            note = state.caller.takeUnless { state.ended },
            muted = !state.ended && state.voice.mutedAside,
            trouble = state.error != null,
            leading = {
                val picture = state.picture
                if (picture != null) {
                    Image(picture, contentDescription = null, modifier = Modifier.size(CallerSize).clip(CircleShape), contentScale = ContentScale.Crop)
                } else {
                    World(state.caller, size = CallerSize)
                }
            },
        )
        if (status is CallStatus.Live) {
            // Digits of one width, so nothing sways as the seconds count.
            Text(
                status.length,
                style = Theme[typography][label].copy(fontSize = 15.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
                color = Theme[colors][textSecondary],
                maxLines = 1,
            )
        }
    }
}

private val CallerSize = 36.dp

/** A call that is over: that it is, in large words, then what went wrong, and that what it rang for still waits. */
@Composable
private fun CallOver(state: PhoneCallState, page: VoicePage, modifier: Modifier) {
    val roomy = page.layout.roomy
    val over = callStatusText(CallStatus.Ended)
    val quiet = voiceWordsBefore(page.across, roomy)
    Column(modifier.verticalScrollWithBar().padding(horizontal = PageGutter), verticalArrangement = Arrangement.spacedBy(if (roomy) 14.dp else 6.dp)) {
        Spacer(Modifier.height(page.layout.air))
        Text(over, style = voiceWordsNow(over.length, page.across, roomy), color = Theme[colors][text])
        state.error?.let { Text(it, style = quiet, color = Theme[colors][textSecondary]) }
        if (state.notAsked?.request != null) Text(stringResource(Res.string.moon_voice_call_still_open), style = quiet, color = Theme[colors][textSecondary])
        Spacer(Modifier.height(8.dp))
    }
}

/** Mute, End and the audio output, which is there when there's a choice of two or more. End never moves for the others. */
@Composable
private fun CallKeys(state: PhoneCallState, route: RouteSwitch?, disc: Dp, onMute: () -> Unit, onEnd: () -> Unit) {
    val voice = state.voice
    // A live call mutes from the start; the chained chat once it listens.
    val mutable = !state.ended && (voice.live || voice.phase != VoicePhase.Off && voice.phase != VoicePhase.Connecting)
    LunaVoiceKeys(
        before = { LunaVoiceKey(muteKey(voice, onMute, can = mutable), disc) },
        end = {
            // Hung up, there is nothing left to end: the key only puts the page away.
            val words = stringResource(if (state.ended) Res.string.chat_close else Res.string.voice_end)
            LunaVoiceKey(FootKey(Glyphs.X, words, onClick = onEnd), disc, lit = !state.ended)
        },
        after = {
            CallAudioOutputButton(route) { description, icon, open ->
                LunaVoiceKey(icon, description, open, disc = disc)
            }
        },
    )
}

/** Said by a screen reader as it appears. */
private fun Modifier.announced(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

/** The sign beside [callStatus]'s words: the voice's own, a call still on its way until the voice starts, or hung up. */
internal fun callSign(state: PhoneCallState): VoiceSign = when {
    state.ended -> VoiceSign.Off
    state.voice.phase == VoicePhase.Off || state.voice.phase == VoicePhase.Connecting -> VoiceSign.Connecting
    else -> voiceSign(state.voice)
}

/** At the top of the call: its state, or its length with what Hermes is doing now. */
internal fun callStatus(state: PhoneCallState, seconds: Long): CallStatus {
    val voice = state.voice
    if (state.ended) return CallStatus.Ended
    val length = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    val doing = when (voice.phase) {
        VoicePhase.Off, VoicePhase.Connecting -> return CallStatus.Connecting
        VoicePhase.Listening -> if (voice.muted) CallStatus.Doing.Muted else CallStatus.Doing.Listening
        // The recording is over and being written down: the microphone is shut, so it isn't listening any more.
        VoicePhase.Transcribing -> CallStatus.Doing.Thinking
        VoicePhase.Thinking -> if (voice.working != null) CallStatus.Doing.Working else CallStatus.Doing.Thinking
        VoicePhase.Speaking -> CallStatus.Doing.Speaking
    }
    // Another call has the audio: nothing is heard or said on this one until it ends.
    if (voice.calls3.otherCall) return CallStatus.Live(length, CallStatus.Doing.Paused)
    return CallStatus.Live(length, doing, voice.working.takeIf { doing == CallStatus.Doing.Working })
}

/** What [callStatus] found; [callStatusText] words it. */
internal sealed interface CallStatus {
    data object Ended : CallStatus
    data object Connecting : CallStatus

    /** [length] as m:ss; [tool] is what Hermes runs, while [doing] is [Doing.Working]. */
    data class Live(val length: String, val doing: Doing, val tool: String? = null) : CallStatus

    enum class Doing { Listening, Muted, Thinking, Working, Speaking, Paused }
}

/** What the call is doing, in a word or two. Its length stands apart from them, at the end of the line. */
@Composable
private fun callStatusText(status: CallStatus): String = when (status) {
    CallStatus.Ended -> stringResource(Res.string.call_ended)
    // No dots after it: the light on the Moon's edge already moves.
    CallStatus.Connecting -> stringResource(Res.string.voice_connecting).trimEnd('…', '.', ' ')
    is CallStatus.Live -> when (status.doing) {
        CallStatus.Doing.Listening -> stringResource(Res.string.call_listening)
        CallStatus.Doing.Muted -> stringResource(Res.string.voice_muted)
        CallStatus.Doing.Thinking -> stringResource(Res.string.call_thinking)
        CallStatus.Doing.Working -> stringResource(Res.string.call_working, status.tool.orEmpty())
        CallStatus.Doing.Speaking -> stringResource(Res.string.call_speaking)
        CallStatus.Doing.Paused -> stringResource(Res.string.lc3_other_call)
    }
}

/**
 * Why it rings, in a few words: what the agent waits for, never the command or the question itself. In English,
 * for the call's notification, whose other words are English too; [IncomingCallScreen] shows [callReasonText].
 */
fun callReason(approval: Boolean): String = if (approval) "Needs your approval" else "Has a question for you"

/** Why a call the agent placed rings, over the lock screen: not what it's about, which Hermes says on the line. */
fun agentCallReason(): String = "Calling you"

/** [callReason] in the app's language, for the call screen. */
@Composable
fun callReasonText(approval: Boolean): String =
    stringResource(if (approval) Res.string.call_reason_approval else Res.string.call_reason_question)

/** [agentCallReason] in the app's language, for the call screen. */
@Composable
fun agentCallReasonText(): String = stringResource(Res.string.call_reason_agent)
