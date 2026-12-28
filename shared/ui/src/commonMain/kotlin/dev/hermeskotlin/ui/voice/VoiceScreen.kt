package dev.hermeskotlin.ui.voice

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.VoiceInputMode
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Camera
import dev.hermeskotlin.designsystem.icons.Captions
import dev.hermeskotlin.designsystem.icons.CaptionsOff
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Keyboard
import dev.hermeskotlin.designsystem.icons.MessageSquareText
import dev.hermeskotlin.designsystem.icons.MonitorSmartphone
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LocalReplySpeaker
import dev.hermeskotlin.ui.chat.LocalReplySpeakerPicture
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetGroup
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.look4.Look4SpeakingAvatar
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A voice chat over the whole screen: a still sky, the Moon's edge rising from the foot with the voice for its light
 * ([LunaVoiceHorizon]), and over it the words, as a book sets them. What it's doing stands at the top in a word beside its
 * small moon, the captions' key and More across from it; Mute, End and Type stand on the Moon. Push to talk and Talk make
 * the whole ground the key. Everything else is in More, grouped ([VoiceMore]).
 *
 * Back folds it to the panel above the chat; Type ends the call for the keyboard. [voiceLayout] fits it to the window: the
 * keys are measured first, so Mute and End stay on the shortest screen, whatever stands between them and the top.
 */
@Composable
internal fun VoiceScreen(
    /** Showing and taking Back; false while it fades out. */
    active: Boolean,
    chatTitle: String,
    state: VoiceChatState,
    /** Hermes's last reply, shown quiet until something new is said. */
    lastReply: String?,
    captions: Boolean,
    onToggleCaptions: () -> Unit,
    onMinimize: () -> Unit,
    onSkip: () -> Unit,
    onMute: () -> Unit,
    onEnd: () -> Unit,
    onType: () -> Unit,
    /** Sends what's been heard without waiting for the pause. */
    onSendNow: () -> Unit = {},
    /** Plays the last spoken line again (VoiceController.repeatLast). */
    onRepeat: () -> Unit = {},
    /** Takes a photo for the next thing said (voice mode with the camera); null where there's no camera. */
    onCamera: (() -> Unit)? = null,
    /** Photos waiting for the next thing said. */
    photos: Int = 0,
    /** What the call's replies held that's better seen than heard (LiveCallViews.kt); null for none. */
    visuals: LiveCallVisuals? = null,
    /** A tap brings a call on standby back (VoiceController.wakeLive). */
    onWake: () -> Unit = {},
    /** Switches how the chained chat takes what's said, from the next turn on; null hides the choice. */
    onInputMode: ((VoiceInputMode) -> Unit)? = null,
    /** What you said last, shown over Hermes's words while it answers; kept from [state]'s captions as they come. */
    heard: String? = null,
    mobileControls: Boolean = !isDesktop,
    onHandoff: (() -> Unit)? = null,
) {
    PlatformBackHandler(enabled = active, onBack = onMinimize)
    var more by rememberSaveable { mutableStateOf(false) }
    // Where More was pressed, for the desktop's popover.
    var moreFrom by remember { mutableStateOf<Rect?>(null) }
    // Your last words, kept here so that they outlive the caption that held them.
    var yours by remember { mutableStateOf(heard) }
    val mine = state.caption.takeUnless { state.captionIsVoice }
    LaunchedEffect(mine) { if (mine != null) yours = mine }
    LunaVoicePage(
        Modifier
            // Swallows taps so nothing reaches the chat beneath, without becoming a button itself.
            .pointerInput(Unit) { detectTapGestures {} }
            .semantics { isTraversalGroup = true },
        top = { page ->
            VoiceTopLine(
                state,
                captions,
                onToggleCaptions,
                onMore = { from ->
                    moreFrom = from
                    more = true
                },
                roomy = page.layout.roomy,
            )
        },
        middle = { page ->
            // A request held for the go-ahead has the page to itself: the words step back.
            val room = Modifier.weight(1f).fillMaxWidth().then(if (state.spoken4Decision != null) Modifier.alpha(0.3f) else Modifier)
            if (captions) VoiceWords(state, lastReply, yours, page, room) else VoiceStateAlone(state, page, room)
            VoiceAsides(state, visuals.takeIf { captions }, if (onCamera != null) photos else 0, onWake, page.layout.roomy)
        },
        ground = { page -> VoiceGround(state, page.layout, onSkip, onMute, onEnd, onType, onSendNow, onRepeat) },
    )
    VoiceMore(
        visible = more && active,
        onDismiss = { more = false },
        anchor = moreFrom,
        chatTitle = chatTitle,
        state = state,
        onShowChat = onMinimize,
        onCamera = onCamera.takeIf { state.phase != VoicePhase.Connecting },
        photos = photos,
        onHandoff = onHandoff.takeIf { state.live && state.canOfferHandoff },
        onInputMode = onInputMode.takeIf { !state.live && mobileControls },
        tunable = listeningTunable(state) && mobileControls,
    )
}

/** What it's doing at the start of the line, the captions' key and More at its end. */
@Composable
private fun VoiceTopLine(
    state: VoiceChatState,
    captions: Boolean,
    onToggleCaptions: () -> Unit,
    onMore: (Rect?) -> Unit,
    roomy: Boolean,
) {
    val picture = LocalReplySpeakerPicture.current
    val face = voiceFace()
    Row(Modifier.fillMaxWidth().padding(start = PageGutter, end = PageCardSide), verticalAlignment = Alignment.CenterVertically) {
        LunaVoiceState(
            voiceSign(state),
            // With the captions off it stands in the words' place (VoiceStateAlone).
            if (captions) stateWord(state) else "",
            Modifier.weight(1f).padding(end = 8.dp).semantics(mergeDescendants = true) {},
            note = voiceNote(state),
            muted = state.mutedAside,
            trouble = state.trouble != null,
            leading = when {
                picture != null -> ({ Image(picture, contentDescription = null, modifier = Modifier.size(28.dp).clip(CircleShape), contentScale = ContentScale.Crop) })
                // On a tall screen it has the Moon's ground to itself.
                face != null && !roomy -> ({ face(state.phase == VoicePhase.Speaking, 36.dp) })
                else -> null
            },
        )
        CaptionsKey(captions, onToggleCaptions)
        val place = remember { arrayOfNulls<Rect>(1) }
        IconButton(
            Glyphs.Ellipsis,
            stringResource(Res.string.chat_reply_more),
            onClick = { onMore(place[0]) },
            modifier = Modifier.onGloballyPositioned { place[0] = it.boundsInWindow() },
        )
    }
}

/** The captions on or off: a switch, named by what a press does. */
@Composable
private fun CaptionsKey(on: Boolean, onToggle: () -> Unit) {
    val words = stringResource(if (on) Res.string.voice_hide_captions else Res.string.voice_show_captions)
    val ink = Theme[colors][if (on) textSecondary else textTertiary]
    val interaction = remember { MutableInteractionSource() }
    Tooltip(words) {
        Box(
            Modifier
                .size(MinTouchTarget)
                .clip(CircleShape)
                .background(pressFill(interaction))
                .handCursor()
                .toggleable(on, interaction, rememberHoverIndication(ink, CircleShape), role = Role.Switch) { onToggle() }
                .semantics { contentDescription = words },
            contentAlignment = Alignment.Center,
        ) {
            UnstyledIcon(if (on) Glyphs.Captions else Glyphs.CaptionsOff, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        }
    }
}

/** The quiet line under the state: the tool at work, that Android shut the microphone, or the call's task still running. */
@Composable
private fun voiceNote(state: VoiceChatState): String? = when {
    state.working != null -> state.working
    state.mutedBySystem -> stringResource(Res.string.live_calls_muted_by_android)
    else -> state.calls3.tasks.lastOrNull { it.running }?.name
}

/** What it's doing in a word or two, as the page says it: no dots after it, the light on the Moon's edge already moves. */
@Composable
internal fun stateWord(state: VoiceChatState): String = label(state).trimEnd('…', '.', ' ')

/**
 * The words over the Moon's edge, here and in a call. While you talk they are yours, under what Hermes said last; while
 * Hermes answers, its own, under what you said ([yours]). Before anything is said its last reply stands there, quiet, or
 * else what to do. A screen too short for both keeps to who speaks.
 */
@Composable
internal fun VoiceWords(state: VoiceChatState, lastReply: String?, yours: String?, page: VoicePage, modifier: Modifier) {
    val layout = page.layout
    val across = page.across
    val you = stringResource(Res.string.voice_you)
    val bot = LocalReplySpeaker.current?.name ?: "Hermes"
    val said = state.caption?.takeIf { it.isNotBlank() }
    val mine = said != null && !state.captionIsVoice
    val asked = yours?.takeIf { it.isNotBlank() }
    val reply = lastReply?.takeIf { it.isNotBlank() }
    val roomy = layout.roomy
    LunaVoiceWordsRoom(turn = mine to (said != null), modifier.padding(horizontal = PageGutter)) {
        Spacer(Modifier.height(layout.air))
        when {
            said != null && mine -> {
                if (roomy && reply != null) {
                    LunaVoiceWords(bot, remember(reply) { lastSentences(reply, BEFORE_MOST) }, across, roomy, Modifier.padding(bottom = 30.dp), before = true)
                }
                LunaVoiceWords(you, tail(said, NOW_MOST), across, roomy, follow = true)
            }
            said != null -> {
                if (roomy && asked != null) {
                    LunaVoiceWords(you, remember(asked) { lastSentences(asked, BEFORE_MOST) }, across, roomy, Modifier.padding(bottom = 30.dp), before = true)
                }
                // A live call's voice shows as it's heard; the chained chat's reply is all here before it's read.
                val timed = state.calls3.voiceCaption?.takeIf { state.live && it.text.isNotBlank() }
                if (timed != null) TimedCaptionLine(bot, timed, across, roomy) else LunaVoiceWords(bot, tail(said, NOW_MOST), across, roomy)
            }
            asked != null && state.phase == VoicePhase.Thinking -> LunaVoiceWords(you, tail(asked, NOW_MOST), across, roomy, follow = true)
            reply != null -> LunaVoiceWords(bot, remember(reply) { lastSentences(reply, BEFORE_MOST * 2) }, across, roomy, before = true)
            state.phase != VoicePhase.Off -> voiceHintText(state).takeIf { it.isNotEmpty() }?.let {
                Text(it, style = voiceWordsBefore(across, roomy), color = Theme[colors][textTertiary])
            }
        }
        // The last line stands just over the Moon.
        Spacer(Modifier.height(if (roomy) 26.dp else 12.dp))
    }
}

/** With the captions off, what the voice is doing stands in the words' place, and under it what to do. */
@Composable
private fun VoiceStateAlone(state: VoiceChatState, page: VoicePage, modifier: Modifier) {
    val layout = page.layout
    val across = page.across
    val word = stateWord(state)
    if (word.isBlank()) return Box(modifier)
    val (lit, tone) = if (state.trouble != null) 1f to PhaseTone.NeedsYou else voiceMark(voiceSign(state))
    Column(modifier.padding(start = PageGutter, end = PageGutter, top = layout.air).semantics(mergeDescendants = true) {}) {
        if (layout.roomy) PhaseMark(lit, Modifier.padding(bottom = 16.dp), size = 20.dp, tone = tone)
        Text(word, style = voiceWordsNow(word.length, across, layout.roomy), color = Theme[colors][text])
        if (state.mutedAside) Text(stringResource(Res.string.voice_muted), style = voiceWordsBefore(across, layout.roomy), color = Theme[colors][textTertiary])
        val under = voiceNote(state) ?: voiceHintText(state).takeIf { it.isNotEmpty() } ?: return@Column
        Text(under, style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.padding(top = 10.dp))
    }
}

/** [hintText] as this screen has it: with push to talk its ground is the key and says so, so the hint adds what else is worth knowing. */
@Composable
private fun voiceHintText(state: VoiceChatState): String = when {
    talkButton(state) == TalkButton.Send -> stringResource(Res.string.moon_voice_send_hint)
    state.waitingToTalk && talkButton(state) != null -> stringResource(Res.string.moon_voice_ready_hint)
    else -> hintText(state)
}

/**
 * What the voice has to say for itself, between the words and the Moon's edge: what went wrong, the request that waits for
 * an answer, standby, what is better seen than heard. Scrolls where a short screen can't hold it all; the words give way
 * first.
 */
@Composable
private fun VoiceAsides(state: VoiceChatState, visuals: LiveCallVisuals?, photos: Int, onWake: () -> Unit, roomy: Boolean) {
    // Words out of a pane stand where a pane's do.
    val line = Modifier.padding(horizontal = PageGutter - PageCardSide)
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScrollWithBar()
            // Inside the scroll, so a pane's soft shadow isn't cut to a band.
            .padding(horizontal = PageCardSide, vertical = if (roomy && state.spoken4Decision != null) 14.dp else 4.dp),
        verticalArrangement = Arrangement.spacedBy(if (roomy) 12.dp else 6.dp),
    ) {
        state.trouble?.let {
            LunaVoiceNotice(Glyphs.TriangleAlert, it, line.semantics { liveRegion = LiveRegionMode.Polite }, tint = Theme[colors][eclipse], maxLines = if (roomy) 5 else 3)
        }
        // A reply about to play with the volume all but off says so (VoiceOutputLine). Its key at the end has air of its own.
        SpokenVolumeNotice(Modifier.padding(start = PageGutter - PageCardSide), bare = true)
        // Only noise heard, or the phone's microphone took over (voice4, Voice4VoiceNote.kt).
        Voice4VoiceNote(state.voice4Note, line, compact = !roomy)
        // This phone picked and Kokoro not here yet: the phone's voice reads meanwhile, and a tap gets it (kokoro4).
        Kokoro4VoiceHint(state.live, compact = !roomy)
        Spoken4DecisionCard(state.spoken4Decision, listening = state.phase == VoicePhase.Listening, compact = !roomy)
        LiveCallScreenExtras(state, visuals, onWake)
        // A photo goes with the next thing said (a question, or a request a live call hands over).
        if (photos > 0) LunaVoiceNotice(Glyphs.Camera, pluralStringResource(Res.plurals.live_calls_voice_photos_waiting, photos, photos), line)
    }
}

/**
 * The Moon's ground. Its lit edge is the voice; on it stand the microphone's key, End, and what the moment offers or Type.
 * In push to talk and Talk all of it is the key, the full moon in the middle shows where, and the serif says what a press does. While a reply is read a tap on the
 * ground skips it, as the key that names it does. A request that waits for an answer needs the height, so the ground sinks
 * to its keys meanwhile.
 */
@Composable
private fun VoiceGround(
    state: VoiceChatState,
    layout: VoiceLayout,
    onSkip: () -> Unit,
    onMute: () -> Unit,
    onEnd: () -> Unit,
    onType: () -> Unit,
    onSendNow: () -> Unit,
    onRepeat: () -> Unit,
) {
    val talk = talkButton(state)
    val press = remember { MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    val holding = state.spoken4Decision != null
    val least by animateDpAsState(
        if (holding) 0.dp else layout.ground,
        if (lunaMotionAllowed()) tween(GROUND_MS) else snap(),
        label = "ground",
    )
    LunaVoiceGround(
        voiceRim(voiceSign(state)),
        state.level,
        layout,
        least = least,
        trouble = state.trouble != null,
        // The mood of the last reply (Settings › Voice › Mood tags) lends the light its colour.
        tint = moodTint(state.mood).takeUnless { state.muted },
        held = held && talk != null,
        under = {
            if (talk != null) {
                val name = stringResource(talk.label)
                Box(
                    Modifier
                        .matchParentSize()
                        .handCursor()
                        .clickable(press, indication = null, role = Role.Button, onClick = onSendNow)
                        .semantics { contentDescription = name },
                )
            } else if (!state.live && state.phase == VoicePhase.Speaking) {
                // Silent: a screen reader has Skip on its key.
                Box(Modifier.matchParentSize().clearAndSetSemantics {}.clickable(press, indication = null, onClick = onSkip))
            }
        },
        between = {
            val face = voiceFace()
            if (talk != null) {
                TalkWords(state, talk, layout.roomy, press)
            } else if (face != null && layout.roomy && !holding) {
                face(state.phase == VoicePhase.Speaking, 104.dp)
            }
        },
    ) {
        val mute = muteKey(state, onMute)
        val moment = momentKey(state, onSkip, onSendNow, onRepeat)
        val type = FootKey(Glyphs.Keyboard, stringResource(Res.string.luna_voice_type), stringResource(Res.string.voice_type_instead), onClick = onType)
        if (state.pressToTalk) {
            LunaVoicePressKeys(state, mute, moment, layout.disc, onEnd, onSendNow, last = type, ground = true)
        } else {
            LunaVoiceKeys(
                before = { LunaVoiceKey(mute, layout.disc) },
                end = { LunaVoiceKey(endKey(onEnd), layout.disc, lit = true) },
                after = { LunaVoiceKey(moment ?: type, layout.disc) },
            )
        }
    }
}

/** What a press on the ground does: in full ink while the chat waits for one, quiet while a press would only cut in. */
@Composable
private fun TalkWords(state: VoiceChatState, talk: TalkButton, roomy: Boolean, press: InteractionSource) {
    val awaited = talkAwaited(state)
    val ink = Theme[colors][if (awaited) text else textTertiary]
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val words = when {
        talk == TalkButton.Send -> Res.string.moon_voice_tap_to_send
        awaited -> Res.string.port2_bedside_tap
        else -> Res.string.moon_voice_tap_to_cut_in
    }
    // The key is the whole ground; a mouse over it and the keyboard's focus show here, round what names it.
    Box(
        Modifier
            .clip(shape)
            .indication(press, rememberHoverIndication(ink, shape))
            .padding(horizontal = 20.dp, vertical = if (roomy) 8.dp else 2.dp)
            .clearAndSetSemantics {},
    ) {
        Text(stringResource(words), style = Theme[typography][if (roomy) title else section], color = ink, textAlign = TextAlign.Center)
    }
}

/**
 * What doesn't need a key of its own, grouped by what it's for: back to the chat, a photo, moving the call to another
 * device; how it listens ([onInputMode], and [tunable]); where the voice comes out; and the tasks of a live call. A group
 * with nothing to offer isn't there.
 */
@Composable
private fun VoiceMore(
    visible: Boolean,
    onDismiss: () -> Unit,
    anchor: Rect?,
    chatTitle: String,
    state: VoiceChatState,
    onShowChat: () -> Unit,
    onCamera: (() -> Unit)?,
    photos: Int,
    onHandoff: (() -> Unit)?,
    onInputMode: ((VoiceInputMode) -> Unit)?,
    tunable: Boolean,
) {
    fun leaving(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }
    // Out here, so that closing the sheet doesn't stop a switch on its way.
    val route = rememberRouteSwitch(state.audioOutput)
    LunaChatSheet(visible, onDismiss, anchor = anchor) {
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar().padding(bottom = 8.dp)) {
            LunaSheetTitle(stringResource(Res.string.voice_chat), chatTitle.ifBlank { null })
            LunaSheetCard {
                LunaSheetRow(stringResource(Res.string.voice_show_chat), icon = Glyphs.MessageSquareText, onClick = leaving(onShowChat))
                if (onCamera != null) {
                    LunaSheetRow(
                        stringResource(Res.string.live_calls_voice_camera),
                        subtitle = if (photos > 0) pluralStringResource(Res.plurals.live_calls_voice_photos_waiting, photos, photos) else null,
                        icon = Glyphs.Camera,
                        onClick = leaving(onCamera),
                        titleMaxLines = 2,
                        subtitleMaxLines = 2,
                    )
                }
                if (onHandoff != null) {
                    LunaSheetRow(stringResource(Res.string.handoff86_title), icon = Glyphs.MonitorSmartphone, onClick = leaving(onHandoff), titleMaxLines = 2)
                }
            }
            if (onInputMode != null) VoiceModeChoice(state.inputMode, onInputMode)
            if (tunable) LunaSheetGroup(stringResource(Res.string.listen_tuning_show)) { ListeningTuning(state) }
            CallAudioRoutes(route)
            LiveTaskRows(state.calls3.tasks)
        }
    }
}

/** Hands-free, push to talk or Talk, for the chained chat, each with what it means; the change applies from the next turn. */
@Composable
private fun VoiceModeChoice(mode: VoiceInputMode, onInputMode: (VoiceInputMode) -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    LunaSheetGroup(stringResource(Res.string.moon_voice_how_it_listens), Modifier.selectableGroup()) {
        for (choice in VoiceInputMode.entries) {
            val (name, detail) = when (choice) {
                VoiceInputMode.Automatic -> Res.string.port_voice_input_automatic to Res.string.port_voice_input_automatic_detail
                VoiceInputMode.PushToTalk -> Res.string.port_voice_input_push_to_talk to Res.string.port_voice_input_push_to_talk_detail
                VoiceInputMode.Talk -> Res.string.port_voice_input_talk to Res.string.port_voice_input_talk_detail
            }
            LunaSheetRow(
                stringResource(name),
                Modifier.clip(shape).selectable(selected = choice == mode, role = Role.RadioButton, onClick = { onInputMode(choice) }),
                subtitle = stringResource(detail),
                selected = choice == mode,
                subtitleMaxLines = 8,
            )
        }
    }
}

/**
 * Hermes's drawn face for those who picked one (Settings › Look), its mouth moving with its voice: called with whether it
 * speaks and how large it is. Null without one, and on E Ink, where it could only smear.
 */
@Composable
internal fun voiceFace(): (@Composable (speaking: Boolean, size: Dp) -> Unit)? {
    val settings = LocalAppSettings.current
    if (!settings.look4.avatar || settings.eInk4.enabled) return null
    return { speaking, size -> Look4SpeakingAvatar(settings.look4.avatarModel, speaking, size, Modifier) }
}

/** The last [max] characters of [text] or so, starting on a word, after "…"; short text as is. */
internal fun tail(text: String, max: Int): String {
    val trimmed = text.trim()
    if (trimmed.length <= max) return trimmed
    val cut = trimmed.takeLast(max)
    val start = cut.indexOf(' ').takeIf { it in 0 until max / 3 }?.plus(1) ?: 0
    return "…" + cut.substring(start)
}

/** The end of [text] for the words said before: as many of its last sentences as fit in [max] characters, else its [tail]. */
internal fun lastSentences(text: String, max: Int): String {
    val all = text.trim()
    if (all.length <= max) return all
    var from = all.length
    while (true) {
        val start = sentenceStart(all.substring(0, from))
        if (all.length - start > max) break
        from = start
    }
    return if (from < all.length) all.substring(from) else tail(all, max)
}

/** How much is kept of what is being said, and of what was said before. */
internal const val NOW_MOST = 1_200
private const val BEFORE_MOST = 160

/** The Moon sinks to its keys, and rises again, in this time. */
private const val GROUND_MS = 360
