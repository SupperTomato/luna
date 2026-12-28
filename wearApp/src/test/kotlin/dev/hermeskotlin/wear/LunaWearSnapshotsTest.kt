package dev.hermeskotlin.wear

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.tiles.renderer.TileRenderer
import dev.hermeskotlin.wearlink.ChatList
import dev.hermeskotlin.wearlink.WatchBot
import dev.hermeskotlin.wearlink.WatchChat
import dev.hermeskotlin.wearlink.WatchGateway
import dev.hermeskotlin.wearlink.WatchQuickPrompt
import dev.hermeskotlin.wearlink.WatchRing
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Luna on the watch, drawn on the JVM with real pixels on a round 454 px screen (227dp at 2x, the size of a
 * Galaxy Watch's): the home, the talk page in its states, a chat, the chats, a call, a ring, the settings and the tile.
 * Each is written to `wearApp/build/magpie-snapshots/luna-wear-*.png` with the bezel masked. Reply pages also capture
 * the scroll end and check that the final action is displayed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w227dp-h227dp-round-watch-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LunaWearSnapshotsTest {

    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterHostActivity()).around(composeRule)

    private val now = 1_765_000_000_000L
    private val chats = ChatList(
        chats = listOf(
            WatchChat("c1", "Weekend in Kyoto", activityAt = (now - 4 * 60_000) / 1000.0),
            WatchChat("c2", "Garden watering plan", activityAt = (now - 3 * 3_600_000) / 1000.0),
            WatchChat("c3", "Book club notes", activityAt = (now - 2 * 86_400_000L) / 1000.0),
        ),
        bots = listOf(WatchBot("research", "Researcher", activityAt = (now - 600_000) / 1000.0)),
    )

    // From the app rather than the activity, which may not be asked for while a page is composed.
    private fun words(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    private fun talk(onClick: () -> Unit = {}) = FootKey(R.drawable.ic_wave, words(R.string.wear_talk_to_hermes), lit = true, onClick)
    private fun stop(onClick: () -> Unit = {}) = FootKey(R.drawable.ic_stop, words(R.string.wear_stop), lit = false, onClick)
    private fun done(onClick: () -> Unit = {}) = FootKey(R.drawable.ic_check, words(R.string.wear_done_talking), lit = true, onClick)

    // ── The home ────────────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun theHomeNamesWhatWaitsFirstAndLeadsEverywhere() {
        val ring = WatchRing("r1", "c9", "Nightly backup", approval = true)
        val opened = mutableListOf<String>()
        val scrollToEnd = mutableStateOf(false)
        snap("chats") {
            val state = rememberTransformingLazyColumnState()
            LaunchedEffect(scrollToEnd.value) {
                if (scrollToEnd.value) state.scrollToItem(9) // the end, after ring, here, new, earlier, two chats, all, settings
            }
            LunaHomeView(
                waiting = listOf(ring), here = ChatLine("Weekend in Kyoto", "Light rain after 4 pm", MoonState.Lit), startsNew = false,
                others = homeChats(chats.chats, "c1", listOf(ring)), key = talk { opened += "talk" },
                onRing = { opened += it.requestId }, onHere = { opened += "here" }, onNewChat = {}, onChat = {},
                onAllChats = {}, onSettings = { opened += "settings" }, onRetry = {}, listState = state, nowMillis = now,
            )
        }
        val waits = composeRule.onNodeWithText("Nightly backup").assertIsDisplayed()
        val here = composeRule.onNodeWithText("Weekend in Kyoto").assertIsDisplayed().assertIsSelected()
        val key = composeRule.onNodeWithContentDescription(words(R.string.wear_talk_to_hermes)).assertIsDisplayed()
        composeRule.onNodeWithText(words(R.string.wear_ring_approval)).assertIsDisplayed()
        assertTrue(waits.getUnclippedBoundsInRoot().top < here.getUnclippedBoundsInRoot().top, "what waits stands first")
        assertTrue(here.getUnclippedBoundsInRoot().bottom <= key.getUnclippedBoundsInRoot().top, "the key covers the chat")
        listOf(waits, here, key).forEach { it.assertIsLargeEnough().performClick() }
        composeRule.runOnIdle { scrollToEnd.value = true }
        composeRule.onNodeWithText(words(R.string.wear_settings)).assertIsDisplayed().performClick()
        capture("chats-end")
        composeRule.runOnIdle { assertEquals(listOf("r1", "here", "talk", "settings"), opened.toList()) }
    }

    @Test
    fun theHomeAtWorkSaysWhatHermesDoesThere() {
        snap("home") {
            LunaHomeView(
                waiting = emptyList(), here = ChatLine("Weekend in Kyoto", "Searching the web", MoonState.Working), startsNew = false,
                others = homeChats(chats.chats, "c1", emptyList()), key = talk(),
                onRing = {}, onHere = {}, onNewChat = {}, onChat = {}, onAllChats = {}, onSettings = {}, onRetry = {}, nowMillis = now,
            )
        }
        composeRule.onNodeWithText("Searching the web").assertIsDisplayed()
        composeRule.onNodeWithText(words(R.string.wear_new_chat)).assertIsDisplayed().assertHasClickAction()
    }

    @Test
    fun aWatchWithNoChatsYetOpensWithTheQuestion() {
        snap("home-first") {
            LunaHomeView(
                waiting = emptyList(), here = null, startsNew = true, others = emptyList(), key = talk(),
                onRing = {}, onHere = {}, onNewChat = {}, onChat = {}, onAllChats = {}, onSettings = {}, onRetry = {},
            )
        }
        composeRule.onNodeWithText(words(R.string.moon_watch_new_question)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(words(R.string.wear_talk_to_hermes)).assertIsDisplayed()
    }

    @Test
    fun aPhoneOutOfReachIsSaidAndCanBeTriedAgain() {
        var tries = 0
        snap("home-offline", phone = PhoneState.NotConnected) {
            LunaHomeView(
                waiting = emptyList(), here = ChatLine("Weekend in Kyoto", null, MoonState.Lit), startsNew = false,
                others = emptyList(), key = talk(), problem = words(R.string.wear_phone_not_connected_detail),
                onRing = {}, onHere = {}, onNewChat = {}, onChat = {}, onAllChats = {}, onSettings = {}, onRetry = { tries++ },
            )
        }
        composeRule.onNodeWithText(words(R.string.wear_phone_not_connected_detail)).assertIsDisplayed().assertIsLargeEnough().performClick()
        composeRule.runOnIdle { assertEquals(1, tries) }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
    fun aRowKeepsTheFirstLetterWhenItsLineWraps() {
        snap("compact-rows", checkLight = false) {
            LunaWatchList(rememberTransformingLazyColumnState()) {
                item {
                    WatchRow(
                        "Hermes", {}, line = "Waiting for you on your phone, with a question that takes two lines", lineInk = Eclipse,
                        end = { StateMoon(MoonState.NeedsYou) },
                    )
                }
            }
        }
        val title = composeRule.onNodeWithText("Hermes", useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        assertTrue(title.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
        // Semantics are intact even when an ancestor clips the paint. Both stems of H must start together.
        val h = layouts.single().getBoundingBox(0).translate(title.boundsInRoot.topLeft)
        val image = screenBitmap()
        fun firstInk(columns: IntRange) = (h.top.toInt() until h.bottom.toInt()).first { y ->
            columns.any { x -> Color.green(image.getPixel(x, y)) > 160 }
        }
        val left = firstInk(h.left.toInt() until h.center.x.toInt())
        val right = firstInk(h.center.x.toInt() until h.right.toInt())
        assertTrue(kotlin.math.abs(left - right) <= 1, "The row clipped its title: H starts at $left / $right")
    }

    // ── The talk page ───────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    @Config(sdk = [35], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
    fun talkAndChatsStayReachableWithLargeType() {
        var talks = 0
        var sends = 0
        var opens = 0
        val recording = mutableStateOf(false)
        snap("compact-cover") {
            LargeType(1.3f) {
                LunaTalkView(
                    mood = if (recording.value) WatchMood.Listening else WatchMood.Idle,
                    middle = if (recording.value) TalkMiddle.Words(WatchLine.Res(R.string.wear_listening), WatchLine.Raw("Hermes"))
                        else TalkMiddle.Cover("Weekend in Kyoto", WatchLine.Raw("Opus 5.5")),
                    key = if (recording.value) done { sends++ } else talk { talks++ },
                    onChats = { opens++ }, onNotice = {}, level = 0.1f,
                )
            }
        }
        composeRule.onNodeWithText("Weekend in Kyoto").assertIsDisplayed().assertHasClickAction().assertIsLargeEnough().performClick()
        composeRule.onNodeWithContentDescription(words(R.string.wear_talk_to_hermes)).assertHasClickAction().assertIsLargeEnough().performClick()
        assertReadsWhole("Weekend in Kyoto")
        composeRule.runOnIdle {
            assertEquals(1, opens)
            assertEquals(1, talks)
            recording.value = true
        }
        capture("compact-talk")
        val listening = words(R.string.wear_listening)
        composeRule.onNodeWithText(listening).assertIsDisplayed()
        assertReadsWhole(listening)
        composeRule.onNodeWithContentDescription(words(R.string.wear_done_talking)).assertIsDisplayed().assertIsLargeEnough().performClick()
        composeRule.runOnIdle { assertEquals(1, sends) }
    }

    @Test
    fun aNewChatOpensWithTheQuestionUnderTheMoon() = snap("talk-new") {
        LunaTalkView(WatchMood.Idle, TalkMiddle.Cover(title = null), talk(), onChats = {}, onNotice = {})
    }

    @Test
    fun aChatAtRest() = snap("talk-rest") {
        LunaTalkView(
            WatchMood.Idle, TalkMiddle.Cover("Weekend in Kyoto", WatchLine.Raw("Opus 5.5, context 42% full")), talk(),
            onChats = {}, onNotice = {}, onHistory = {},
        )
    }

    @Test
    fun voiceListening() = snap("voice") {
        LunaTalkView(
            WatchMood.Listening, TalkMiddle.Words(WatchLine.Res(R.string.wear_listening), WatchLine.Raw("Weekend in Kyoto")), done(),
            onChats = {}, onNotice = {}, level = 0.2f,
        )
    }

    @Test
    fun atWorkTheChatIsATurnOfTheCrownAway() {
        val scrollToEnd = mutableStateOf(false)
        // Its light is cool and its key soft: nothing on this page is in moonlight.
        snap("home-working", checkLight = false) {
            val state = rememberTransformingLazyColumnState()
            LaunchedEffect(scrollToEnd.value) { if (scrollToEnd.value) state.scrollToItem(3) } // the end, after the words and the chat's key
            LunaTalkView(
                WatchMood.Working,
                TalkMiddle.Words(WatchLine.Raw("What should we pack for Kyoto?"), WatchLine.Raw("Searching the web"), asked = true),
                stop(), onChats = {}, onNotice = {}, onHistory = {}, listState = state,
            )
        }
        composeRule.onNodeWithText("What should we pack for Kyoto?").assertIsDisplayed()
        composeRule.onNodeWithText("Searching the web").assertIsDisplayed()
        composeRule.runOnIdle { scrollToEnd.value = true }
        composeRule.onNodeWithText(words(R.string.wear_history_view)).assertIsDisplayed().assertHasClickAction()
        // What stops Hermes never leaves the page.
        composeRule.onNodeWithContentDescription(words(R.string.wear_stop)).assertIsDisplayed()
    }

    @Test
    fun aReplyWithItsQuestionOverIt() {
        val scrollToEnd = mutableStateOf(false)
        snap("home-reply") {
            val state = rememberTransformingLazyColumnState()
            LaunchedEffect(scrollToEnd.value) {
                if (scrollToEnd.value) state.scrollToItem(3) // the end, after the answer and the chat's key
            }
            LunaTalkView(
                WatchMood.Idle,
                TalkMiddle.Answer(
                    "Will it rain on Saturday?",
                    "Light rain **after 4 pm**, so plan the temples for the morning and keep the tea house for later.",
                ),
                talk(), onChats = {}, onNotice = {}, onHistory = {}, listState = state,
            )
        }
        // Taller than the screen, it still opens at its beginning: the question, clear of the clock.
        val asked = composeRule.onNodeWithContentDescription("${words(R.string.wear_history_you)}: Will it rain on Saturday?").assertIsDisplayed()
        assertTrue(asked.getUnclippedBoundsInRoot().top >= WatchClockInset, "the answer opened somewhere inside")
        composeRule.onNodeWithText("Light rain after 4 pm, so plan the temples for the morning and keep the tea house for later.").assertExists()
        composeRule.runOnIdle { scrollToEnd.value = true }
        composeRule.onNodeWithText(words(R.string.wear_history_view)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(words(R.string.wear_talk_to_hermes)).assertIsDisplayed()
        capture("home-reply-end")
    }

    @Test
    fun troubleIsPutAwayByATapOnIt() {
        var away = 0
        snap("talk-trouble") {
            LunaTalkView(
                WatchMood.Failed, TalkMiddle.Words(WatchLine.Res(R.string.wear_needs_microphone), notice = true), talk(),
                onChats = {}, onNotice = { away++ },
            )
        }
        composeRule.onNodeWithText(words(R.string.wear_needs_microphone)).assertIsDisplayed().assertIsLargeEnough().performClick()
        composeRule.runOnIdle { assertEquals(1, away) }
    }

    @Test
    fun waitingOnThePhone() = snap("talk-waiting", checkLight = false) {
        LunaTalkView(
            WatchMood.Waiting,
            TalkMiddle.Words(WatchLine.Raw("Run the backup now"), WatchLine.Res(R.string.wear_waiting_on_phone), asked = true),
            stop(), onChats = {}, onNotice = {},
        )
    }

    /** Each state is told from the others by its light alone, and at rest that light doesn't leave the edge: the pixels round it stay off. */
    @Test
    fun eachStateHasItsOwnLight() {
        val mood = mutableStateOf(WatchMood.Idle)
        composeRule.setContent { LunaWatchTheme(null) { WatchPage { MoonRim(mood.value, near = 1f) } } }
        fun lit(which: WatchMood): Bitmap {
            composeRule.runOnIdle { mood.value = which }
            return screenBitmap()
        }
        fun overTheEdge(image: Bitmap) = image.getPixel(image.width / 2, (image.height * 0.60f).toInt())

        assertEquals(Color.BLACK, overTheEdge(lit(WatchMood.Idle)))
        val listening = lit(WatchMood.Listening)
        val speaking = lit(WatchMood.Speaking)
        assertTrue(Color.red(overTheEdge(listening)) > 10, "listening, the light reaches out")
        assertTrue(Color.red(overTheEdge(speaking)) > Color.red(overTheEdge(listening)), "speaking, it reaches further")
        assertTrue(lit(WatchMood.Working).count { r, _, b -> b > 150 && b > r + 20 } > 20, "at work it is cool")
        assertTrue(lit(WatchMood.Waiting).count { r, g, b -> r > 180 && r - b > 90 && g - b > 24 } > 20, "waiting for you it is copper")
        assertTrue(lit(WatchMood.Failed).count { r, g, b -> r > 180 && r - b > 90 && g - b < 20 } > 20, "in trouble it is red")
        val muted = lit(WatchMood.Muted)
        assertEquals(Color.BLACK, overTheEdge(muted))
        assertEquals(0, muted.count { r, _, _ -> r > 130 }, "muted it is out")
    }

    // ── Reading, choosing, setting ──────────────────────────────────────────────────────────────────────────────────

    @Test
    fun aChat() {
        val scrollToEnd = mutableStateOf(false)
        snap("chat", checkLight = false) {
            val state = rememberTransformingLazyColumnState()
            LaunchedEffect(scrollToEnd.value) {
                if (scrollToEnd.value) state.scrollToItem(5) // the end, after title, older, question, reply
            }
            LunaHistoryView(
                title = "Weekend in Kyoto",
                replier = "Hermes",
                facts = "Opus 5.5",
                pieces = listOf(
                    HistoryPiece("1:0", "user", "Will it rain on Saturday?", null),
                    HistoryPiece("2:0", "assistant", "Light rain after 4 pm. Plan the temples for the morning.", "Light rain after 4 pm."),
                ),
                loading = false, error = null, empty = "", canLoadOlder = false, state = state,
                onOlder = {}, onRefresh = {}, onRead = { _, _ -> }, foot = WatchFoot(talk(), stays = false),
            )
        }
        // Who says what is told to a screen reader, message by message.
        composeRule.onNodeWithContentDescription("${words(R.string.wear_history_you)}: Will it rain on Saturday?").assertExists()
        composeRule.runOnIdle { scrollToEnd.value = true }
        composeRule.onNodeWithContentDescription(words(R.string.wear_history_read)).assertIsDisplayed().assertIsLargeEnough()
        composeRule.onNodeWithContentDescription(words(R.string.wear_talk_to_hermes)).assertIsDisplayed()
        capture("chat-end")
    }

    @Test
    fun chatSelectionAndTabNavigationAreAnnounced() {
        val bots = mutableStateOf(false)
        var picked: WatchBot? = null
        snap("picker") {
            LunaChatsView(
                list = chats, showBots = bots.value, onShowBots = { bots.value = it },
                pickedChat = "c1", pickedBot = null, onNewChat = {},
                onRetry = {}, onPickChat = {}, onPickBot = { picked = it }, nowMillis = now,
            )
        }
        val tab = words(R.string.wear_bots)
        composeRule.onNodeWithText("Weekend in Kyoto").assertIsSelected()
        composeRule.onNodeWithText(tab).assertIsLargeEnough().performClick()
        composeRule.onNodeWithText(tab).assertIsSelected()
        capture("bots", checkLight = false)
        composeRule.onNodeWithText("Researcher").performClick()
        composeRule.runOnIdle { assertEquals(chats.bots.single(), picked) }
    }

    @Test
    fun theGatewaysAndTheOneInUse() {
        snap("gateways") {
            LunaGatewaysView(
                listOf(
                    WatchGateway("https://home.example", "Home server", inUse = true),
                    WatchGateway("https://lab.example", "Lab", signedIn = false),
                ),
            ) { error("Neither can be picked") }
        }
        composeRule.onNodeWithText("Home server").assertIsSelected().assertIsNotEnabled()
        composeRule.onNodeWithText("Lab").assertIsNotEnabled()
        composeRule.onNodeWithText(words(R.string.wear_port_gateway_sign_in)).assertIsDisplayed()
    }

    @Test
    fun aPageOfSettings() = snap("settings") {
        LunaWatchList(rememberTransformingLazyColumnState(), spacing = 0.dp) {
            item { WatchHeading(words(R.string.wear_settings), words(R.string.wear_phone_connected)) }
            item { WatchPart(words(R.string.moon_watch_talking)) }
            item { VoiceSwitch(words(R.string.wear_talk_live), words(R.string.wear_talk_live_detail), true, {}) }
            item { VoiceSwitch(words(R.string.wl3_watch_shake), words(R.string.wl3_watch_shake_detail), false, {}) }
        }
    }

    @Test
    fun disabledSwitchStillExplainsWhy() {
        snap("switch-disabled", checkLight = false) {
            LunaWatchList(rememberTransformingLazyColumnState()) {
                item { VoiceSwitch("Listen out of view", "No on-device speech", false, { error("Disabled") }, enabled = false) }
            }
        }
        composeRule.onNodeWithText("Listen out of view").assertIsOff().assertIsNotEnabled()
        assertReadsWhole("No on-device speech")
    }

    @Test
    fun aLongPromptRemainsDistinguishableAndSendsOnlyTheChosenPrompt() {
        val option = WatchQuickPrompt("one", "Plan tomorrow’s schedule around the concert", "Plan the concert day.")
        val choices = mutableListOf<WatchQuickPrompt>()
        snap("quick-prompts", checkLight = false) {
            LunaQuickPromptsView(listOf(option)) { choices.add(it) }
        }
        val action = composeRule.onNodeWithText(option.label).assertIsDisplayed().assertHasClickAction().assertIsLargeEnough()
        assertReadsWhole(option.label)
        action.performClick()
        composeRule.runOnIdle { assertEquals(listOf(option), choices.toList()) }
    }

    // ── Calls ───────────────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun aCall() {
        snap("call") {
            CallScreen(
                WatchCallState("c1", CallStage.Live, caption = "The 9:10 gets you there for lunch.", captionIsVoice = true, speaking = true),
                WatchMood.Speaking, moving = false, title = "Weekend in Kyoto", onMute = {}, onEnd = {},
            )
        }
        composeRule.onNodeWithText("The 9:10 gets you there for lunch.").assertIsDisplayed()
        // The light says that it speaks, and so does the line under the words.
        composeRule.onNodeWithText(words(R.string.wear_now_speaking)).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
    fun mutedStatusClearsHangupAndControlsKeepIndependentTargets() {
        var unmuted = false
        var ended = false
        snap("compact-muted") {
            LargeType(1.35f) {
                CallScreen(
                    WatchCallState("c1", CallStage.Live, muted = true), WatchMood.Muted, moving = false,
                    title = "Weekend in Kyoto", onMute = { unmuted = true }, onEnd = { ended = true },
                )
            }
        }
        val muted = composeRule.onNodeWithText(words(R.string.wear_call_muted))
        val unmute = composeRule.onNodeWithContentDescription(words(R.string.wear_unmute))
        val end = composeRule.onNodeWithContentDescription(words(R.string.wear_end_call))
        val volume = composeRule.onNodeWithContentDescription(words(R.string.wear_volume))
        listOf(unmute, end, volume).forEach { it.assertIsDisplayed().assertHasClickAction().assertIsLargeEnough() }
        val (left, middle, right) = listOf(unmute, end, volume).map { it.getUnclippedBoundsInRoot() }
        assertTrue(left.right <= middle.left && middle.right <= right.left, "The keys overlap: $left $middle $right")
        assertTrue(muted.assertIsDisplayed().getUnclippedBoundsInRoot().bottom <= middle.top)
        unmute.performClick()
        composeRule.runOnIdle { assertTrue(unmuted && !ended) }
        end.performClick()
        composeRule.runOnIdle { assertTrue(ended) }
    }

    @Test
    fun aRing() {
        var answered = false
        snap("ring", time = false, scaffold = false) {
            RingScreen(title = "Weekend in Kyoto", approval = true, onDecline = {}, onAnswer = { answered = true })
        }
        composeRule.onNodeWithText("Weekend in Kyoto").assertIsDisplayed()
        composeRule.onNodeWithText(words(R.string.wear_ring_approval)).assertIsDisplayed()
        composeRule.onNodeWithText(words(R.string.wear_decline)).assertIsLargeEnough()
        composeRule.onNodeWithText(words(R.string.wear_answer)).assertIsLargeEnough().performClick()
        composeRule.runOnIdle { assertTrue(answered) }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
    fun aRingInLargeTypeAnswersWithSignsThatStillSayTheirWords() {
        var declined = false
        snap("compact-ring", time = false, scaffold = false) {
            LargeType(1.35f) { RingScreen(title = "Weekend in Kyoto", approval = true, onDecline = { declined = true }, onAnswer = {}) }
        }
        val decline = composeRule.onNodeWithContentDescription(words(R.string.wear_decline)).assertIsDisplayed().assertIsLargeEnough()
        val answer = composeRule.onNodeWithContentDescription(words(R.string.wear_answer)).assertIsDisplayed().assertIsLargeEnough()
        assertTrue(decline.getUnclippedBoundsInRoot().right <= answer.getUnclippedBoundsInRoot().left)
        decline.performClick()
        composeRule.runOnIdle { assertTrue(declined) }
    }

    // ── The Moon and the tile ───────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun theMoonLeavesOledBlackOutsideItsDisc() {
        snap("idle-disc", time = false, scaffold = false, checkLight = false) {
            WatchPage { RealMoon(Modifier.align(Alignment.Center).size(100.dp), phase = WatchMoonPhase(1.0, waxing = false)) }
        }
        val pixels = screenBitmap()
        val x = pixels.width / 2
        val y = pixels.height / 2
        val outside = (52 * composeRule.activity.resources.displayMetrics.density).toInt()
        assertTrue(pixels.getPixel(x, y) != Color.BLACK)
        assertEquals(Color.BLACK, pixels.getPixel(x + outside, y))
    }

    @Test
    fun theTile() {
        // A fixed moon, so that the picture is the same every night.
        tile("tile", LunaTileModel(LunaTileCounts(chatsToday = 2), lastReply = null, moon = 6))
        tile("tile-waits", LunaTileModel(LunaTileCounts(chatsToday = 2, approvals = 1), lastReply = null, moon = 6))
        tile("tile-reply", LunaTileModel(LunaTileCounts(), lastReply = "Light rain after 4 pm, so plan the temples for the morning.", moon = 6))
    }

    private fun tile(name: String, model: LunaTileModel) {
        val context = composeRule.activity
        val element = lunaTileLayout(context, model, lunaTileLaunch(context, "ask", true), lunaTileLaunch(context, "open", false))
        val layout = LayoutElementBuilders.Layout.Builder().setRoot(element).build()
        val parent = FrameLayout(context)
        val size = (227 * context.resources.displayMetrics.density).toInt()
        val renderer = TileRenderer(context, { it.run() }, {})
        val future = renderer.inflateAsync(layout, AskTileService.lunaTileResources(), parent)
        ShadowLooper.idleMainLooper()
        future.get(10, TimeUnit.SECONDS)
        parent.setBackgroundColor(Color.BLACK)
        parent.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, size, size)
        ShadowLooper.idleMainLooper()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        parent.draw(Canvas(bitmap))
        save(name, bitmap)
    }

    /** Type at [scale] times its size, as a user sets it on the watch. */
    @Composable
    private fun LargeType(scale: Float, content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = scale), content = content)

    /** A finger can hit it: 48dp each way at least. */
    private fun SemanticsNodeInteraction.assertIsLargeEnough(): SemanticsNodeInteraction = apply {
        val bounds = getUnclippedBoundsInRoot()
        assertTrue(bounds.width >= 48.dp && bounds.height >= 48.dp, "Small target: $bounds")
    }

    /** The text [words] shows is drawn whole, with no line cut and none left out. */
    private fun assertReadsWhole(words: String) {
        val text = composeRule.onNodeWithText(words, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        assertTrue(text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
        val layout = layouts.single()
        assertTrue(!layout.hasVisualOverflow && (0 until layout.lineCount).none { layout.isLineEllipsized(it) }, "Cut: $words")
    }

    /** Draws [content] full screen in the watch's theme, with the clock along the top as the app has it. */
    private fun snap(
        name: String,
        time: Boolean = true,
        scaffold: Boolean = true,
        checkLight: Boolean = true,
        phone: PhoneState = PhoneState.Ready,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            LunaWatchTheme(null) {
                if (scaffold) AppScaffold(timeText = { if (time) WatchClock(phone, "10:09") }) { content() } else content()
            }
        }
        capture(name, checkLight)
    }

    private fun capture(name: String, checkLight: Boolean = true) {
        save(name, screenBitmap(), checkLight)
    }

    private fun screenBitmap(): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView.findComposeView() ?: error("no compose view")
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun save(name: String, bitmap: Bitmap, checkLight: Boolean = true) {
        // The round screen: what's outside it isn't seen on the watch.
        val round = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(round).apply {
            drawBitmap(bitmap, 0f, 0f, null)
            val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
            val mask = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            Canvas(mask).drawCircle(bitmap.width / 2f, bitmap.height / 2f, bitmap.width / 2f, Paint(Paint.ANTI_ALIAS_FLAG))
            drawBitmap(mask, 0f, 0f, clear)
        }
        val dir = File("build/magpie-snapshots").apply { mkdirs() }
        File(dir, "luna-wear-$name.png").outputStream().use { round.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Moonlight is warmer than the words: a blank or failed drawing has none of it.
        if (checkLight) assertTrue(round.count { r, g, b -> r > 205 && g > 185 && r - b in 24..75 } > 40, "$name: the page's one light should show")
    }

    /** How many of this picture's pixels, every other one each way, are of the colour [which] looks for. */
    private fun Bitmap.count(which: (r: Int, g: Int, b: Int) -> Boolean): Int {
        var n = 0
        for (y in 0 until height step 2) for (x in 0 until width step 2) {
            val c = getPixel(x, y)
            if (which(Color.red(c), Color.green(c), Color.blue(c))) n++
        }
        return n
    }
}

/** The Compose root inside a view tree, without depending on Compose's internal class. */
private fun View.findComposeView(): View? {
    if (javaClass.name == "androidx.compose.ui.platform.AndroidComposeView") return this
    val group = this as? ViewGroup ?: return null
    for (index in 0 until group.childCount) group.getChildAt(index).findComposeView()?.let { return it }
    return null
}
