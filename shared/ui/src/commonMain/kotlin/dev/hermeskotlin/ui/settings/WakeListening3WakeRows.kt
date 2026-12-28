package dev.hermeskotlin.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.WAKE_RESUME_PHRASES_DEFAULT
import dev.hermeskotlin.core.voice.DeviceDictation
import dev.hermeskotlin.core.voice.dictationLanguageFor
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.WakeListening3Phrases
import dev.hermeskotlin.ui.voice.WakePhraseMic
import dev.hermeskotlin.ui.voice.WakePhrases
import dev.hermeskotlin.ui.voice.WakeTaught
import dev.hermeskotlin.ui.voice.rememberMicrophonePermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/*
 * Rows of the wake phrase (phone only), under Settings › Voice › Wake phrase while it's on (WakePhraseRows draws them in
 * their order), and the scene in which Luna learns from the user's voice, which Voice Match has too.
 */

/** Phrases to type, separated by commas: saved as typed, once typing rests. */
@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
internal fun WakePhrasesField(name: String, detail: String, saved: String, placeholder: String, onSave: (String) -> Unit) {
    val phrases = rememberTextFieldState(saved)
    val stored by rememberUpdatedState(saved)
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(phrases) {
        snapshotFlow { phrases.text.toString() }.distinctUntilChanged().debounce(PHRASES_SETTLE_MS).collect { typed -> if (typed != stored) save(typed) }
    }
    Field(name, detail = detail) { TextField(phrases, Modifier.fillMaxWidth(), placeholder = placeholder) }
}

private const val PHRASES_SETTLE_MS = 300L

/** While charging: the wake phrase is listened for all the time. */
@Composable
internal fun WakeListening3ChargingRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) = DeviceSwitch(
    title = stringResource(Res.string.wl3_charging_title),
    short = stringResource(Res.string.moon_device_wake_charging_short),
    full = stringResource(Res.string.wl3_charging_detail),
    checked = settings.wakeListening3.wakeWhileCharging,
    onCheckedChange = { on -> wakeListening3Update(onUpdate) { it.copy(wakeWhileCharging = on) } },
)

/** The resume phrase: on or off (off by default), and its phrases. */
@Composable
internal fun WakeListening3ResumeRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val prefs = settings.wakeListening3
    DeviceSwitch(
        title = stringResource(Res.string.wl3_resume_title),
        short = stringResource(Res.string.moon_device_wake_resume_short),
        full = stringResource(Res.string.wl3_resume_detail),
        checked = prefs.wakeResume,
        onCheckedChange = { on ->
            // Off forgets the bookmarks too: nothing is kept for a phrase that isn't listened for.
            wakeListening3Update(onUpdate) { it.copy(wakeResume = on, resumeBookmarks = if (on) it.resumeBookmarks else emptyMap()) }
        },
        cost = stringResource(Res.string.moon_device_wake_resume_keeps),
    )
    if (!prefs.wakeResume) return
    Divider()
    WakePhrasesField(
        stringResource(Res.string.wl3_resume_phrases),
        stringResource(Res.string.wl3_resume_phrases_detail),
        saved = prefs.wakeResumePhrases,
        placeholder = WAKE_RESUME_PHRASES_DEFAULT,
    ) { typed -> wakeListening3Update(onUpdate) { it.copy(wakeResumePhrases = typed) } }
}

/** Teaching it how the phrase is said, and what it learnt of that so far. */
@Composable
internal fun WakeListening3TeachRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val dictation = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<DeviceDictation>() }.getOrNull()?.takeIf { it.available() } }
    val learned = settings.wakeListening3.wakeLearned
    var teaching by remember { mutableStateOf(false) }
    WakeTaughtRow(
        name = stringResource(Res.string.wl3_teach_title),
        state = heardAs(learned),
        taught = learned.isNotEmpty(),
        short = stringResource(Res.string.moon_device_wake_teach_short),
        full = stringResource(Res.string.wl3_teach_detail),
    ) {
        DeviceLineKey(stringResource(Res.string.wl3_teach_start), onClick = { teaching = true }, enabled = dictation != null)
        if (learned.isNotEmpty()) {
            DeviceLineKey(stringResource(Res.string.wl3_teach_forget), onClick = { wakeListening3Update(onUpdate) { it.copy(wakeLearned = emptyList()) } })
        }
    }
    if (teaching && dictation != null) WakeListening3TeachSheet(settings, dictation, onUpdate) { teaching = false }
}

/** How the recognizer writes the phrase down in this user's voice, beside the phrase itself. */
@Composable
private fun heardAs(learned: List<String>): String =
    if (learned.isEmpty()) stringResource(Res.string.wl3_teach_none) else stringResource(Res.string.wl3_teach_learned, learned.joinToString(", "))

/**
 * Asks for the wake phrase [WakeListening3Phrases.TEACH_TIMES] times and keeps how the phone's recognizer wrote each
 * one down that the phrase didn't already match. The audio goes to the recognizer for that one listen; nothing of it is
 * kept or sent anywhere else.
 */
@Composable
private fun WakeListening3TeachSheet(settings: AppSettings, dictation: DeviceDictation, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val microphone = rememberMicrophonePermission()
    val phrase = WakePhrases.parse(settings.wakePhrases).ifEmpty { WakePhrases.parse(WakePhrases.DEFAULT) }.first()
    val results = remember { mutableStateListOf<String>() }
    var lesson by remember { mutableStateOf(WakeLesson.Rest) }
    var problem by remember { mutableStateOf<String?>(null) }
    val nothing = stringResource(Res.string.wl3_teach_nothing)
    val micNeeded = stringResource(Res.string.moon_device_teach_mic)
    val already = stringResource(Res.string.wl3_teach_already)
    val added = stringResource(Res.string.wl3_teach_added)
    val language = dictationLanguageFor(settings.dictationLanguage)?.tag
    fun listenOnce() {
        problem = null
        lesson = WakeLesson.Listening
        // The wake listen lets go of the microphone for this one.
        WakePhraseMic.claim()
        scope.launch {
            try {
                var said = ""
                withTimeoutOrNull(WakeListening3Phrases.TEACH_WINDOW_MS) {
                    said = dictation.listen(language, onPartial = {
                        said = it
                        if (it.isNotBlank() && lesson == WakeLesson.Listening) lesson = WakeLesson.Hearing
                    })
                }
                dictation.finish()
                val now = settings.wakeListening3.wakeLearned
                when (val taught = WakeListening3Phrases.teach(said, WakePhrases.parse(settings.wakePhrases), now)) {
                    WakeTaught.Nothing -> problem = nothing
                    is WakeTaught.Already -> results += already.replace("%1\$s", taught.heard)
                    is WakeTaught.Learned -> {
                        results += added.replace("%1\$s", taught.heard)
                        // Read again from the settings as they are now: another listen may have added one meanwhile.
                        onUpdate { app ->
                            val again = WakeListening3Phrases.teach(said, WakePhrases.parse(app.wakePhrases), app.wakeListening3.wakeLearned)
                            if (again is WakeTaught.Learned) app.copy(wakeListening3 = app.wakeListening3.copy(wakeLearned = again.learned)) else app
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = e.message
            } finally {
                lesson = WakeLesson.Rest
            }
        }
    }
    val finished = results.size >= WakeListening3Phrases.TEACH_TIMES
    WakeTeachSheet(
        name = stringResource(Res.string.wl3_teach_title),
        about = stringResource(Res.string.wl3_teach_sheet_detail, phrase),
        say = phrase,
        phrase = true,
        heard = results.size,
        times = WakeListening3Phrases.TEACH_TIMES,
        lesson = lesson,
        state = when {
            lesson != WakeLesson.Rest -> stringResource(Res.string.wl3_teach_say, phrase)
            finished -> results.joinToString("\n")
            else -> problem ?: results.lastOrNull() ?: heardAs(settings.wakeListening3.wakeLearned)
        },
        onDismiss = {
            dictation.finish()
            onDismiss()
        },
    ) {
        if (finished) {
            Button(stringResource(Res.string.app_done), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        } else {
            Button(
                stringResource(Res.string.wl3_teach_listen, results.size + 1, WakeListening3Phrases.TEACH_TIMES),
                onClick = { microphone.withMicrophone(onDenied = { problem = micNeeded }) { listenOnce() } },
                modifier = Modifier.fillMaxWidth(),
                loading = lesson != WakeLesson.Rest,
            )
        }
    }
}

/**
 * Something Luna learns from the user's voice: its name, where that stands in a sentence, and the [keys] that teach it or
 * forget it again. [waits] when something that is already on needs it.
 */
@Composable
internal fun WakeTaughtRow(
    name: String,
    state: String,
    taught: Boolean,
    short: String? = null,
    full: String? = null,
    waits: Boolean = false,
    keys: @Composable () -> Unit,
) {
    if (!settingRowShown(name, state, short, full)) return
    Column(Modifier.fillMaxWidth().lunaSettingTarget(name).padding(horizontal = LunaRowInset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        LunaRowTitle(name, Theme[colors][text])
        if (short != null) DeviceWords(short, full)
        Beside(
            start = { if (waits) DeviceNeedWords(state) else StatusDot(if (taught) Status.Ok else Status.Neutral, state) },
            end = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { keys() } },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        )
    }
}

/** What the moon of the one being said shows: nobody listens, Luna listens, or it hears the voice. */
internal enum class WakeLesson { Rest, Listening, Hearing }

/**
 * Luna learning from the user's voice, a small scene of its own: what to [say] in the serif ([phrase] for a word or two,
 * larger than a sentence), a moon for each of the [times] it is asked for, and under them where it stands. The moon fills
 * as Luna hears the voice and stays full once that one counted. The one [key] is at the sheet's foot.
 */
@Composable
internal fun WakeTeachSheet(
    name: String,
    about: String,
    say: String?,
    phrase: Boolean,
    heard: Int,
    times: Int,
    lesson: WakeLesson,
    state: String,
    onDismiss: () -> Unit,
    failed: Boolean = false,
    key: @Composable () -> Unit,
) {
    BottomSheet(visible = true, onDismiss = onDismiss) {
        SheetHeader(name)
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar().padding(horizontal = SheetGutter)) {
            Text(about, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            if (say != null) {
                Text(say, style = Theme[typography][if (phrase) pageTitle else title], color = Theme[colors][text], modifier = Modifier.padding(top = 24.dp))
            }
            WakeMoons(heard, times, lesson, Modifier.padding(top = 20.dp))
            Text(
                state,
                style = Theme[typography][body],
                color = Theme[colors][if (failed) danger else textSecondary],
                // Read out as it changes, but never while the microphone is open: it would hear the reader's voice.
                modifier = Modifier.padding(top = 14.dp).then(if (lesson == WakeLesson.Rest) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
            )
        }
        Box(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 22.dp)) { key() }
    }
}

/** One moon for each time: full for those [heard], filling and cool for the one being said, dark for the rest. */
@Composable
private fun WakeMoons(heard: Int, times: Int, lesson: WakeLesson, modifier: Modifier = Modifier) {
    val words = stringResource(Res.string.moon_device_teach_heard, heard, times)
    val moves = lunaMotionAllowed()
    Row(modifier.semantics { contentDescription = words }, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        for (i in 0 until times) {
            val now = i == heard && lesson != WakeLesson.Rest
            val lit by animateFloatAsState(
                when {
                    i < heard -> 1f
                    !now -> 0f
                    lesson == WakeLesson.Hearing -> 0.6f
                    else -> 0.15f
                },
                if (moves) tween(MOON_FILLS_MS) else snap(),
                label = "lesson",
            )
            PhaseMark(lit, size = 28.dp, tone = if (now) PhaseTone.Working else PhaseTone.Lit)
        }
    }
}

private const val MOON_FILLS_MS = 700
