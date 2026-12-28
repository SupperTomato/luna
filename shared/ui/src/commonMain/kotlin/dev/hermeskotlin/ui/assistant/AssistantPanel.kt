package dev.hermeskotlin.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatLink
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.ThemeMode
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.LocalCodeWrap
import dev.hermeskotlin.designsystem.components.LocalGlow
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.designsystem.scrim
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.KeepScreenOn
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.ReleaseFocusWhenKeyboardPutAway
import dev.hermeskotlin.ui.chat.InputRequestPanel
import dev.hermeskotlin.ui.chat.ProvideReplySpeaker
import dev.hermeskotlin.ui.chat.connectionLabel
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.ProvideAppWords
import dev.hermeskotlin.ui.entry3.Entry3PanelPrompts
import dev.hermeskotlin.ui.entry3.entry3AskAboutScreen
import dev.hermeskotlin.ui.entry3.entry3OffersPrompts
import dev.hermeskotlin.ui.hideKeyboardOnSend
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.DictationState
import dev.hermeskotlin.ui.voice.briefError
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * The assistant panel, drawn over whatever app was in front: a horizon at the foot of the screen with the chat so far, the
 * screen it will ask about, and a line to ask on. Tapping above it closes it, as with any assistant. Themed like the app,
 * since it is Luna, whatever the app behind looks like.
 */
@Composable
fun AssistantPanel(
    model: AssistantPanelModel,
    /** Whether the app may record; without it the microphone asks first ([onAllowMicrophone]). */
    microphoneAllowed: Boolean,
    onOpenLuna: (ChatLink?) -> Unit,
    onAllowMicrophone: () -> Unit,
    /** The system's assistant settings, where the screen is shared with the assistant or not. */
    onOpenScreenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val settings = koinInject<SettingsStore>().settings.collectAsState().value ?: return
    val dark = when (settings.theme) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val scheme = when {
        !dark -> dev.hermeskotlin.ui.lunaLightScheme(settings)
        else -> dev.hermeskotlin.ui.darkStyleScheme(settings)
    }
    val density = LocalDensity.current
    val palette = dev.hermeskotlin.ui.rememberAppAccent(settings.accent)
    hermesTheme(palette)(scheme) {
        CompositionLocalProvider(
            LocalAccentPalette provides palette,
            LocalAppSettings provides settings,
            LocalCodeWrap provides settings.wrapCode,
            LocalGlow provides settings.glow,
            LocalDensity provides Density(density.density, density.fontScale * settings.textSize.scale),
        ) {
            ProvideAppWords { Panel(model, microphoneAllowed, onOpenLuna, onAllowMicrophone, onOpenScreenSettings, onClose) }
        }
    }
}

/** The panel inside the app's theme: the backdrop, and the panel or the circle to search. */
@Composable
private fun Panel(
    model: AssistantPanelModel,
    microphoneAllowed: Boolean,
    onOpenLuna: (ChatLink?) -> Unit,
    onAllowMicrophone: () -> Unit,
    onOpenScreenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    // Each call-up comes in again: the panel rises, the backdrop dims in (AssistantEntrance).
    val shows by model.shows.collectAsState()
    val entrance = rememberAssistantEntrance(shows)
    AssistantBackdrop(onClose, dim = entrance.dim.value) {
        val circling by model.circling.collectAsState()
        if (circling) {
            val screen by model.screen.collectAsState()
            CircleOverlay(screen, onCircled = model::circled, onCancel = model::cancelCircling)
            MessengerEdge(model, Modifier.fillMaxSize())
        } else {
            MessengerEdge(model, Modifier.fillMaxSize())
            Box(Modifier.assistantCardEntrance(entrance)) {
                Card(model, microphoneAllowed, onOpenLuna, onAllowMicrophone, onOpenScreenSettings, onClose)
            }
        }
    }
}

/** The veiled screen behind the panel, which closes it when tapped; [dim] fades it in. */
@Composable
internal fun AssistantBackdrop(onClose: () -> Unit, dim: Float = 1f, content: @Composable () -> Unit) {
    // Luna's scrim: Night's dark veil, the Day's light one, never a brown dim.
    val veil = Theme[colors][scrim]
    Box(
        Modifier
            .fillMaxSize()
            .background(veil.copy(alpha = veil.alpha * dim.coerceIn(0f, 1f)))
            // A tap beside the panel closes it. No button for a screen reader, which would find a nameless one the size of
            // the screen here: it has Close and Back.
            .pointerInput(onClose) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.BottomCenter,
    ) { content() }
}

/** What the panel shows, read off [AssistantPanelModel]; previews draw it from samples. */
internal data class AssistantCardState(
    val phase: AssistantPhase,
    val chat: ChatState = ChatState(),
    val connected: Boolean = false,
    /** What the first line says while the link is down. */
    val linkLabel: String = "",
    val screen: ScreenCapture = ScreenCapture(),
    val includeScreen: Boolean = false,
    val circled: ScreenContext? = null,
    val dictation: DictationState = DictationState(),
    /** What an instant phone command just did, instead of a question to Hermes. */
    val instantNote: String? = null,
    /** The answer is being read aloud: the moon glows with it. */
    val speaking: Boolean = false,
    /** The chat picked for the assistant is gone: said, and nothing is sent ([AssistantPanelModel.targetUnavailable]). */
    val targetUnavailable: Boolean = false,
    /** The screen is offered with this question: the call-up's first ([AssistantPanelModel.screenOffered]). */
    val screenOffered: Boolean = true,
)

/**
 * Over the lock screen, Android puts the screen out five seconds after the key press, and the panel with it: what was
 * being said is lost. The screen stays on while the panel listens, while a question is on its way ([sending], which
 * covers the wait for a picture and for the gateway to take the prompt), and while the answer is being written. It
 * goes back to the normal timeout while the turn waits on the person (an approval or a question), and when the
 * connection is gone, which can leave a turn marked running.
 */
internal fun holdsScreen(listening: Boolean, sending: Boolean, chat: ChatState, connection: ConnectionState): Boolean =
    listening || connection is ConnectionState.Connected && (sending || chat.running && chat.inputRequests.isEmpty())

/** What the panel does: [AssistantPanelModel]'s calls, or nothing in a preview. */
internal interface AssistantActions {
    val composer: TextFieldState
    fun send()
    /** [send], then [hideKeyboard] once it was accepted (Settings › Hide the keyboard after sending). */
    fun send(hideKeyboard: () -> Unit) = send()
    fun stop()
    fun answer(request: InputRequest, result: JsonObject)
    fun toggleDictation()
    fun toggleDictation(hideKeyboard: () -> Unit) = toggleDictation()
    fun setIncludeScreen(include: Boolean)
    fun startCircling()
    fun dropCircled()
}

@Composable
private fun Card(
    model: AssistantPanelModel,
    microphoneAllowed: Boolean,
    onOpenLuna: (ChatLink?) -> Unit,
    onAllowMicrophone: () -> Unit,
    onOpenScreenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val phase by model.phase.collectAsState()
    val session by model.session.collectAsState()
    val chat by (session?.state ?: remember { emptyFlow() }).collectAsState(ChatState())
    val connection by model.connectionState.collectAsState()
    val screen by model.screen.collectAsState()
    val includeScreen by model.includeScreen.collectAsState()
    val circled by model.circledPart.collectAsState()
    val dictation by model.voice.dictation.collectAsState()
    val shows by model.shows.collectAsState()
    val speaker by model.speaker.collectAsState()
    val sending by model.sending.collectAsState()
    val reading by model.voice.reading.collectAsState()
    val answerPending by model.answerPending.collectAsState()
    val instantNote by model.instantNote.collectAsState()
    val targetUnavailable by model.targetUnavailable.collectAsState()
    val screenOffered by model.screenOffered.collectAsState()
    // Also while a spoken question's answer is on its way or read aloud. An approval or a question asked on the way
    // ends the wait for the answer, so it lets the screen time out here too. Paused for a minute, the reading may wait
    // for good, so the screen goes dark as usual, as in the chat; a moment of other audio pausing it doesn't.
    val pausedForGood by produceState(false, reading.paused) {
        value = false
        if (reading.paused) {
            delay(60_000)
            value = true
        }
    }
    KeepScreenOn(holdsScreen(dictation.active, sending > 0, chat, connection) || answerPending || reading.key != null && !pausedForGood)

    // Calling the assistant up is asking to talk: listen straight away, on every call-up, when the app may; in a chat
    // picked for the assistant too. Once the panel is ready on a chat that's there and the last call-up's recognizer
    // has let go, which can come after this call-up is drawn (upstream #418).
    LaunchedEffect(model, shows, microphoneAllowed) {
        if (!microphoneAllowed) return@LaunchedEffect
        model.awaitListenReady()
        if (model.listenStillWanted(shows) && model.claimListening(shows)) model.toggleDictation()
    }
    val actions = remember(model) {
        object : AssistantActions {
            override val composer get() = model.composer
            override fun send() = model.send()
            override fun send(hideKeyboard: () -> Unit) = model.send(hideKeyboard)
            override fun stop() = model.stop()
            override fun answer(request: InputRequest, result: JsonObject) = model.answer(request, result)
            override fun toggleDictation() = model.toggleDictation()
            override fun toggleDictation(hideKeyboard: () -> Unit) = model.toggleDictation(hideKeyboard)
            override fun setIncludeScreen(include: Boolean) = model.setIncludeScreen(include)
            override fun startCircling() = model.startCircling()
            override fun dropCircled() = model.dropCircled()
        }
    }
    // Until a call-up is ready the model still holds the last one's chat, which this one needn't go on with.
    val ready = phase == AssistantPhase.Ready
    // The bot answering, named in the panel's first line; null leaves it to the moon and "Hermes".
    ProvideReplySpeaker(speaker) {
        AssistantCard(
            state = AssistantCardState(
                phase, if (ready) chat else ChatState(), connection is ConnectionState.Connected, connectionLabel(connection), screen, includeScreen, circled, dictation,
                instantNote = instantNote,
                speaking = reading.key != null && !reading.paused,
                targetUnavailable = ready && targetUnavailable,
                screenOffered = screenOffered,
            ),
            actions = actions,
            microphoneAllowed = microphoneAllowed,
            onOpenLuna = { onOpenLuna(model.storedChatLink()) },
            onSignIn = { onOpenLuna(null) },
            // Luna opens on the settings page where the assistant's chat is picked (Shortcuts › Digital assistant chat).
            onChooseChat = {
                dev.hermeskotlin.ui.settings.LunaSettingsLinks.open(dev.hermeskotlin.ui.settings.LunaSettingsPage.Shortcuts)
                onOpenLuna(null)
            },
            onAllowMicrophone = onAllowMicrophone,
            onOpenScreenSettings = onOpenScreenSettings,
            onClose = onClose,
        )
    }
}

/**
 * The panel itself, low and wide on its horizon ([OverAppPanel]): a first line ([AssistantHead]), what was asked and
 * answered or what could be, the screen on offer, and the line to ask on with the one lit key. While it listens, what is
 * being said stands in the serif over the rim of a dark moon that answers to the voice ([ListeningRim]), with the key
 * under it.
 */
@Composable
internal fun AssistantCard(
    state: AssistantCardState,
    actions: AssistantActions,
    microphoneAllowed: Boolean,
    onOpenLuna: () -> Unit,
    onSignIn: () -> Unit,
    onAllowMicrophone: () -> Unit,
    onOpenScreenSettings: () -> Unit,
    onClose: () -> Unit,
    /** The picked chat is gone: opens Luna where another is picked. */
    onChooseChat: () -> Unit = onSignIn,
) {
    val chat = state.chat
    val messages = remember(chat.messages) { assistantExchanges(chat.messages) }
    val waits = chat.inputRequests.isNotEmpty()
    // Signed out, with the picked chat gone or with a question of Hermes's open there is nothing to ask on.
    val asks = state.phase != AssistantPhase.SignedOut && !state.targetUnavailable && !waits
    val answered = !chat.running && !waits && !state.dictation.active && messages.lastOrNull().let { it is ChatMessage.Assistant && !it.streaming }
    var focused by remember { mutableStateOf(false) }
    ReleaseFocusWhenKeyboardPutAway(focused)
    // Only while the panel's field is still focused with nothing newer typed (upstream #754).
    val hideKeyboard = hideKeyboardOnSend { focused && actions.composer.text.isEmpty() }
    val keys = AssistantKeys(state, actions, microphoneAllowed, onAllowMicrophone, hideKeyboard)
    // They go once something is heard: from then on the words are the question.
    val prompts = asks && state.phase == AssistantPhase.Ready && !chat.running &&
        entry3OffersPrompts(LocalAppSettings.current, chat, state.screen, state.connected) &&
        !(state.dictation.active && actions.composer.text.isNotBlank())
    OverAppPanel { window ->
        val fit = assistantCardFit(window)
        val rim = asks && state.dictation.active && assistantShowsRim(fit.maxHeight)
        if (rim) ListeningRim(if (state.dictation.recording) state.dictation.level else 0f, Modifier.matchParentSize())
        PanelParts(
            Modifier.overAppColumn(fit.maxHeight),
            askFirst = rim && messages.isEmpty(),
            head = {
                if (fit.header) {
                    AssistantHead(
                        state, rim,
                        onCircle = actions::startCircling.takeIf { waits && state.screen.screenshot != null },
                        onOpenLuna = onOpenLuna.takeIf { state.phase != AssistantPhase.SignedOut && !answered },
                        onClose = onClose,
                    )
                }
            },
            middle = {
                if (messages.isNotEmpty()) {
                    AssistantExchanges(messages, answered, onOpenLuna)
                } else if (prompts) {
                    val scroll = rememberScrollState()
                    Column(Modifier.fillMaxWidth().fadeWhereMore(scroll).verticalScroll(scroll)) {
                        Entry3PanelPrompts { prompt -> entry3AskAboutScreen(actions.composer, actions::setIncludeScreen, actions::send, prompt) }
                    }
                }
            },
            aside = { if (asks) AssistantScreenLine(state, actions, onOpenScreenSettings) },
            ask = {
                Column(Modifier.fillMaxWidth()) {
                    val error = (chat.error ?: state.dictation.error?.let(::briefError)).takeIf { !state.targetUnavailable }
                    if (error != null) {
                        Text(
                            error, style = Theme[typography][bodySmall], color = Theme[colors][danger],
                            modifier = Modifier.padding(start = SheetGutter, end = SheetGutter, top = 4.dp, bottom = 6.dp),
                        )
                    }
                    when {
                        state.phase == AssistantPhase.SignedOut -> Errand(
                            stringResource(Res.string.assistant_sign_in), Theme[typography][body], quiet = true,
                            key = stringResource(Res.string.assistant_open_app), onKey = onSignIn,
                        )
                        // Not an error to read and dismiss: a sentence with the one way on.
                        state.targetUnavailable -> Errand(
                            stringResource(Res.string.pl4_asst_chat_gone), Theme[typography][headingStyle], quiet = false,
                            key = stringResource(Res.string.pl4_asst_choose_chat), onKey = onChooseChat,
                        )
                        waits -> Box(Modifier.padding(start = PageCardSide, end = PageCardSide, bottom = 12.dp)) {
                            InputRequestPanel(chat.inputRequests, state.connected, onAnswer = actions::answer, onStop = actions::stop.takeIf { chat.running })
                        }
                        // On a cover screen a third line of what is said would stand in the rim's light.
                        else -> AssistantAskLine(keys, rim, headed = fit.header, lines = if (!rim) 4 else if (fit.maxHeight < 400.dp) 2 else 3, onFocus = { focused = it })
                    }
                }
            },
            foot = { if (rim) AssistantRimKey(keys) },
        )
    }
}

/** The one thing to do before anything can be asked: why, in a sentence, and the lit key for it over the whole width. */
@Composable
private fun Errand(why: String, style: TextStyle, quiet: Boolean, key: String, onKey: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(why, style = style, color = Theme[colors][if (quiet) textSecondary else textColor])
        Button(key, onClick = onKey, modifier = Modifier.fillMaxWidth(), size = ButtonSize.Large)
    }
}

/**
 * The panel's parts, one under the other, sharing out the height there is. The first line, the line to ask on and the
 * [foot] have theirs first; then the [aside], whole or not at all, since half a row can't be read or pressed. The [middle],
 * which scrolls, takes what is left, and nothing where that isn't a line. With [askFirst] the line to ask on stands over
 * the middle: what is being said takes the place where the question to it stood.
 */
@Composable
private fun PanelParts(
    modifier: Modifier,
    askFirst: Boolean,
    head: @Composable () -> Unit,
    middle: @Composable () -> Unit,
    aside: @Composable () -> Unit,
    ask: @Composable () -> Unit,
    foot: @Composable () -> Unit,
) {
    Layout(contents = listOf(head, middle, aside, ask, foot), modifier = modifier) { (heads, middles, asides, asks, feet), constraints ->
        var left = constraints.maxHeight
        fun List<Measurable>.inTurn(): List<Placeable> = map { part ->
            part.measure(constraints.copy(minHeight = 0, maxHeight = left)).also { left = (left - it.height).coerceAtLeast(0) }
        }
        val top = heads.inTurn()
        val line = asks.inTurn()
        val under = feet.inTurn()
        val beside = asides.map { it.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)) }
            .takeIf { whole -> whole.sumOf { it.height } <= left }.orEmpty()
        left -= beside.sumOf { it.height }
        val between = if (left < (LineRoom * fontScale).roundToPx()) emptyList() else middles.inTurn()
        val parts = if (askFirst) top + line + between + beside + under else top + between + beside + line + under
        layout(constraints.maxWidth, constraints.constrainHeight(parts.sumOf { it.height })) {
            var y = 0
            for (part in parts) {
                part.placeRelative(0, y)
                y += part.height
            }
        }
    }
}

/** How tall the assistant's panel may be, and whether its first line fits over the line to ask on ([assistantCardFit]). */
internal data class AssistantCardFit(val maxHeight: Dp, val header: Boolean)

/**
 * The panel's share of [window], what the keyboard leaves of the screen: three quarters of a tall one, the app behind
 * showing above it; more of a short one (the cover screen, a phone on its side), so a reply has room there; and with
 * the keyboard up on one of those, all but a strip and without the first line, so the field and its key stay whole. Back
 * puts the keyboard away, and the first line is there again. It never jumps while the keyboard slides.
 */
internal fun assistantCardFit(window: Dp): AssistantCardFit {
    val share = minOf(window * 0.88f, maxOf(window * 0.75f, 340.dp))
    val height = maxOf(share, minOf(window - WindowStrip, HeaderRoom))
    return AssistantCardFit(height, header = height >= HeaderRoom)
}

/** What a window too short for the first line still shows of the app behind. */
private val WindowStrip = 8.dp

/** What the first line and the line to ask on, with the screen on offer between them, take together. */
private val HeaderRoom = 240.dp

/** A line of words with the margins round it, before the user's text size. */
private val LineRoom = 44.dp
