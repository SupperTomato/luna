package dev.hermeskotlin.wear

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.wear.compose.foundation.curvedComposable
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.timeTextCurvedText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import dev.hermeskotlin.wearlink.ReplyPhase
import dev.hermeskotlin.wearlink.WatchRing
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Luna on the watch. The chats are its first page, and over them lies the page of whatever is opened: the talk page, a chat
 * to read, the settings. Swiping goes back one, and out of the app from the chats.
 *
 * [ringing] are the approvals and questions that ring now ([onRing] opens one). [onMic] starts talking, [onFinishRecording]
 * sends what was said, and [onDropRecording] lets it go.
 */
@Composable
fun LunaWatchApp(
    link: WatchLink,
    store: WatchStore,
    speech: SpeechOut,
    listening: StateFlow<Listening>,
    ringing: StateFlow<Map<String, WatchRing>>,
    onRing: (WatchRing) -> Unit,
    onMic: () -> Unit,
    onFinishRecording: () -> Unit,
    onDropRecording: () -> Unit,
    onDismissListeningError: () -> Unit,
) {
    val accent by store.accent.collectAsState()
    LunaWatchTheme(accent) {
        AppScaffold(
            timeText = {
                val phone by link.phone.collectAsState()
                WatchClock(phone)
            },
        ) {
            val nav = rememberSwipeDismissableNavController()

            // One page for however many taps come before it is there.
            fun goTo(page: String) = nav.navigate(page) { launchSingleTop = true }

            // Never a second one over the first: leaving the talk page drops a recording.
            fun toTalkPage() {
                if (nav.currentDestination?.route == TALK || nav.popBackStack(TALK, inclusive = false)) return
                nav.popBackStack(HOME, inclusive = false)
                nav.navigate(TALK)
            }

            fun talk() {
                toTalkPage()
                onMic()
            }

            val profileReset by link.profileReset.collectAsState()
            LaunchedEffect(profileReset) {
                // What is open belongs to the profile or gateway left behind. The talk page follows by itself.
                if (profileReset > 0 && nav.currentDestination?.route != TALK && !nav.popBackStack(TALK, inclusive = false)) {
                    nav.popBackStack(HOME, inclusive = false)
                }
            }
            // The one ask that isn't followed on the talk page: a reply into a thread, which comes in where it was written.
            var threadAsk by rememberSaveable { mutableStateOf<String?>(null) }
            // The tile, a shake, a raised wrist, the wake phrase or a ring answered can start talking from any page.
            val now by remember(link, listening) { combine(link.call, link.turn, listening, ::talkNow).distinctUntilChanged() }.collectAsState(null)
            LaunchedEffect(now) { if (now != null && now != threadAsk) toTalkPage() }

            SwipeDismissableNavHost(navController = nav, startDestination = HOME) {
                composable(HOME) {
                    WatchHomeScreen(
                        link = link,
                        store = store,
                        speech = speech,
                        ringing = ringing,
                        onRing = onRing,
                        onTalk = { talk() },
                        onTalkPage = { toTalkPage() },
                        onChatPage = { goTo(HISTORY) },
                        onAllChats = { goTo(CHATS) },
                        onPrompts = { goTo(PROMPTS) },
                        onGateways = { goTo(GATEWAYS) },
                        onSettings = { goTo(SETTINGS) },
                    )
                }
                composable(TALK) {
                    WatchTalkScreen(
                        link = link,
                        store = store,
                        speech = speech,
                        listening = listening,
                        onMic = onMic,
                        onFinishRecording = onFinishRecording,
                        onDropRecording = onDropRecording,
                        onDismissListeningError = onDismissListeningError,
                        onChats = { goTo(CHATS) },
                        onHistory = { goTo(HISTORY) },
                        onPrompts = { goTo(PROMPTS) },
                    )
                }
                // Quick prompts the phone picked (B1-8): a tap sends one to the chat the watch is on, and only one.
                composable(PROMPTS) {
                    WatchQuickPromptsScreen { prompt ->
                        if (nav.currentDestination?.route != PROMPTS) return@WatchQuickPromptsScreen
                        link.ask(prompt.text)
                        toTalkPage()
                    }
                }
                composable(CHATS) {
                    WatchChatsScreen(
                        link = link,
                        store = store,
                        onNewChat = { toTalkPage() },
                        // In place of the list, so that going back leads past it.
                        onPicked = {
                            nav.popBackStack(CHATS, inclusive = true)
                            goTo(HISTORY)
                        },
                    )
                }
                // Switched, the phone's new gateway leaves nothing open that belongs to the last one (profileReset above).
                composable(GATEWAYS) { WatchGatewaysScreen(link = link, onPicked = { nav.popBackStack(GATEWAYS, inclusive = true) }) }
                composable(HISTORY) {
                    WatchHistoryScreen(link, store, speech, onTalk = { talk() }, onTalkPage = { toTalkPage() }, onThreadAsk = { threadAsk = it })
                }
                composable(SETTINGS) { WatchSettingsScreen(link = link, store = store) }
            }
        }
    }
}

/**
 * The clock along the top edge, in the page's own ink. While the phone isn't simply there a small moon stands beside it:
 * half lit while Luna there reconnects, dark while there is no phone, no Luna on it or nobody signed in. [fixed] is a
 * picture's time.
 */
@Composable
internal fun WatchClock(phone: PhoneState, fixed: String? = null) {
    val moon = phoneMoon(phone)
    val words = phoneLabel(phone)?.text().orEmpty()
    val style = remember { CurvedTextStyle(color = Ink, fontSize = 14.sp, fontFamily = WatchText, fontWeight = FontWeight.SemiBold) }
    TimeText { time ->
        timeTextCurvedText(fixed ?: time, style)
        if (moon != null) {
            curvedComposable {
                StateMoon(moon, Modifier.padding(start = 6.dp).semantics { contentDescription = words }, size = 8.dp)
            }
        }
    }
}

/** The moon beside the clock for how the phone stands; none while it is there, or hasn't said. */
internal fun phoneMoon(phone: PhoneState): MoonState? = when (phone) {
    PhoneState.Unknown, PhoneState.Ready -> null
    PhoneState.Reconnecting -> MoonState.Working
    PhoneState.NotConnected, PhoneState.NoLuna, PhoneState.SignedOut, PhoneState.Unreachable -> MoonState.Gone
}

/** How the phone stands, in a word; null while it hasn't said. */
internal fun phoneLabel(phone: PhoneState): WatchLine? = when (phone) {
    PhoneState.Unknown -> null
    PhoneState.Ready -> WatchLine.Res(R.string.wear_phone_connected)
    PhoneState.Reconnecting -> WatchLine.Res(R.string.wear_phone_reconnecting)
    PhoneState.NotConnected, PhoneState.NoLuna, PhoneState.SignedOut, PhoneState.Unreachable -> WatchLine.Res(R.string.wear_phone_not_connected)
}

/** Why the phone can't answer, and what to do about it; null while it can, or may yet. */
@StringRes
internal fun phoneProblem(phone: PhoneState): Int? = when (phone) {
    PhoneState.NotConnected -> R.string.wear_phone_not_connected_detail
    PhoneState.NoLuna -> R.string.wear_phone_no_app
    PhoneState.SignedOut -> R.string.wear_phone_signed_out
    PhoneState.Unreachable -> R.string.wear_phone_unreachable
    PhoneState.Unknown, PhoneState.Ready, PhoneState.Reconnecting -> null
}

/** How long ago [epochSeconds] was, the way a list says it: "now", "5m", "3h", "2d". */
internal fun ago(epochSeconds: Double?, nowMillis: Long = System.currentTimeMillis()): WatchLine? {
    epochSeconds ?: return null
    val minutes = ((nowMillis / 1000.0 - epochSeconds) / 60).toLong()
    return when {
        minutes < 1 -> WatchLine.Res(R.string.wear_ago_now)
        minutes < 60 -> WatchLine.Res(R.string.wear_ago_minutes, listOf(minutes))
        minutes < 60 * 24 -> WatchLine.Res(R.string.wear_ago_hours, listOf(minutes / 60))
        minutes < 60 * 24 * 7 -> WatchLine.Res(R.string.wear_ago_days, listOf(minutes / (60 * 24)))
        else -> WatchLine.Res(R.string.wear_ago_weeks, listOf(minutes / (60 * 24 * 7)))
    }
}

/** What Hermes does for a turn: the [activity] it named, else what the turn's [phase] says. */
internal fun activityLine(phase: ReplyPhase, activity: String?): WatchLine = activity?.let { WatchLine.Raw(it) } ?: when (phase) {
    ReplyPhase.Transcribing -> WatchLine.Res(R.string.wear_transcribing)
    ReplyPhase.Sending -> WatchLine.Res(R.string.wear_sending)
    ReplyPhase.WaitingOnPhone -> WatchLine.Res(R.string.wear_waiting_on_phone)
    ReplyPhase.Working -> WatchLine.Res(R.string.wear_thinking)
    ReplyPhase.Done, ReplyPhase.Failed -> WatchLine.Raw("")
}

private const val HOME = "home"
private const val TALK = "talk"
private const val CHATS = "chats"
private const val HISTORY = "history"
private const val SETTINGS = "settings"
private const val GATEWAYS = "gateways"
private const val PROMPTS = "prompts"
