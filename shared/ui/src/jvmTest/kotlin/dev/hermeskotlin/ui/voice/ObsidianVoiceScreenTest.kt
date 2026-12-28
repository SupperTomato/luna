package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.chrisbanes.haze.rememberHazeState
import dev.hermeskotlin.core.settings.VoiceInputMode
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.HermesLook
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.chat.LocalLunaSheetInline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The voice screen and its folded panel on the windows that used to squeeze them: Mute and End stay on the screen whatever
 * stands over them, the newest words stay in view, and every state says itself in words. All invented.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianVoiceScreenTest {
    private val windows = listOf(360f to 640f, 320f to 520f, 340f to 350f, 760f to 340f)

    @Test
    fun muteAndEndStayInReachWhateverStandsOverThem() {
        val trouble = VoiceChatState(VoicePhase.Listening, caption = SAID, error = "That couldn’t be written down. Say it again, or type it instead.")
        val asked = VoiceChatState(VoicePhase.Listening, caption = SAID, spoken4Decision = Spoken4Decision(REQUEST))
        for ((width, height) in windows) {
            for (state in listOf(trouble, asked)) {
                runSkikoComposeUiTest(size = Size(width, height), density = Density(1f)) {
                    setContent { Talk(state, photos = 2) }
                    for (name in listOf("Mute", "End voice chat")) control(name, width, height)
                }
            }
        }
    }

    /** A request that waits for the go-ahead takes the words' room, and is read whole over its answers. */
    @Test
    fun aRequestThatWaitsForAnAnswerShowsOnEveryWindow() {
        for ((width, height) in windows) {
            runSkikoComposeUiTest(size = Size(width, height), density = Density(1f)) {
                setContent { Talk(VoiceChatState(VoicePhase.Listening, spoken4Decision = Spoken4Decision(REQUEST))) }
                val request = onNodeWithText(REQUEST, useUnmergedTree = true).fetchSemanticsNode()
                val seen = request.boundsInRoot
                assertTrue(seen.height >= 14f && seen.height >= request.size.height - 1f, "$width by $height: only $seen of ${request.size} shows")
                assertTrue(seen.bottom <= control("End voice chat", width, height).top, "$width by $height: $seen runs under the keys")
            }
        }
    }

    @Test
    fun howItListensIsInMoreOnEveryWindow() {
        for ((width, height) in windows) {
            runSkikoComposeUiTest(size = Size(width, height), density = Density(1f)) {
                setContent { CompositionLocalProvider(LocalLunaSheetInline provides true) { Talk(VoiceChatState(VoicePhase.Listening, caption = SAID)) } }
                onAllNodesWithText("Cut in by talking", useUnmergedTree = true).assertCountEquals(0)
                control("More", width, height)
                onNodeWithContentDescription("More").performClick()
                waitForIdle()
                onNodeWithText("Cut in by talking", useUnmergedTree = true).assertExists()
                for (mode in listOf("Hands-free", "Push to talk", "Talk")) {
                    val row = onNode(hasText(mode) and hasClickAction()).fetchSemanticsNode().size
                    assertTrue(row.height >= 48 && row.width >= 48, "$mode is too small to tap at $width by $height: $row")
                }
            }
        }
    }

    @Test
    fun aLongReplyKeepsItsNewestWordsInViewWhateverTheWindow() {
        for ((width, height) in windows) {
            runSkikoComposeUiTest(size = Size(width, height), density = Density(1f)) {
                setContent { Talk(VoiceChatState(VoicePhase.Speaking, caption = LONG, captionIsVoice = true), heard = SAID) }
                val node = onNodeWithText(NEWEST, substring = true, useUnmergedTree = true)
                val layouts = mutableListOf<TextLayoutResult>()
                node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { read ->
                    read(layouts)
                    Unit
                }
                val text = node.fetchSemanticsNode()
                val layout = layouts.single()
                val last = layout.getBoundingBox(layout.layoutInput.text.text.lastIndex).translate(text.positionInRoot)
                val seen = text.boundsInRoot
                assertTrue(
                    seen.height >= 14f && last.top >= seen.top - 1f && last.bottom <= seen.bottom + 1f,
                    "${width.toInt()} by ${height.toInt()}: the last word at $last is out of what shows, $seen",
                )
                for (name in listOf("Skip the reply", "End voice chat")) control(name, width, height)
            }
        }
    }

    @Test
    fun onAPhoneOnItsSideTheWordsStandUnderTheStatesLine() = runSkikoComposeUiTest(size = Size(760f, 340f), density = Density(1f)) {
        setContent { Talk(VoiceChatState(VoicePhase.Listening, caption = SAID)) }
        val state = onNodeWithText("Listening", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val caption = onNodeWithText(SAID, substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(caption.height >= 14f && caption.top >= state.bottom, "the captions at $caption aren't under $state")
        for (name in listOf("Mute", "Hide captions", "Type instead", "End voice chat")) control(name, 760f, 340f)
    }

    @Test
    fun onAPhoneOnItsSideTheToolAtWorkFitsBetweenTheStateAndTheControls() = runSkikoComposeUiTest(size = Size(760f, 340f), density = Density(1f)) {
        setContent { Talk(VoiceChatState(VoicePhase.Thinking, working = "web_search"), heard = SAID) }
        val state = onNodeWithText("Thinking", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val tool = onNodeWithText("web_search", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val mute = control("Mute", 760f, 340f)
        assertTrue(tool.top >= state.bottom && tool.bottom <= mute.top, "$tool isn't between $state and $mute")
    }

    @Test
    fun aShutMicrophoneSaysSoOnceWhateverHermesIsDoing() = runSkikoComposeUiTest(size = Size(360f, 740f), density = Density(1f)) {
        val state = mutableStateOf(VoiceChatState(VoicePhase.Listening, live = true, muted = true))
        setContent { Talk(state.value) }
        onAllNodesWithText("Muted", useUnmergedTree = true).assertCountEquals(1)

        runOnIdle { state.value = VoiceChatState(VoicePhase.Speaking, live = true, muted = true) }
        onNodeWithText("Speaking", useUnmergedTree = true).assertExists()
        onAllNodesWithText("Muted", useUnmergedTree = true).assertCountEquals(1)

        runOnIdle { state.value = VoiceChatState(VoicePhase.Speaking, live = true) }
        onAllNodesWithText("Muted", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun heldByAPhoneCallItNeverSaysItsListening() = runSkikoComposeUiTest(size = Size(360f, 740f), density = Density(1f)) {
        setContent { Talk(VoiceChatState(VoicePhase.Listening, live = true, calls3 = LiveCalls3View(otherCall = true))) }
        onAllNodesWithText("Paused for a phone call", useUnmergedTree = true).assertCountEquals(1)
        onAllNodesWithText("Listening", useUnmergedTree = true).assertCountEquals(0)
        // Nor asks for words that nobody would hear.
        onAllNodesWithText("Just talk", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    /** With the captions off the state's word stands in the words' place, and nowhere else. */
    @Test
    fun withTheCaptionsOffOnlyTheStateIsSaid() = runSkikoComposeUiTest(size = Size(360f, 740f), density = Density(1f)) {
        setContent { Talk(VoiceChatState(VoicePhase.Speaking, caption = SAID, captionIsVoice = true), captions = false) }
        onAllNodesWithText("Speaking", useUnmergedTree = true).assertCountEquals(1)
        onAllNodesWithText(SAID, substring = true, useUnmergedTree = true).assertCountEquals(0)
        control("Show captions", 360f, 740f)
    }

    /** The Moon still takes the tap; a screen reader hears of it once, as the control that names it. */
    @Test
    fun aTapOnTheMoonSkipsTheReplyAndIsNamedOnce() = runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
        var skipped = 0
        setContent { Talk(VoiceChatState(VoicePhase.Speaking, caption = SAID, captionIsVoice = true), onSkip = { skipped++ }) }
        val end = control("End voice chat", 360f, 640f)
        onRoot().performTouchInput { click(Offset(180f, end.top - 24f)) }
        runOnIdle { assertEquals(1, skipped) }
        onNode(hasContentDescription("Skip the reply") and hasClickAction()).performClick()
        runOnIdle { assertEquals(2, skipped) }
    }

    /** Push to talk: the whole of the Moon's ground takes the press, and there is no Mute where the microphone is shut anyway. */
    @Test
    fun inPushToTalkTheMoonIsTheKey() = runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
        var pressed = 0
        setContent { Talk(VoiceChatState(VoicePhase.Listening, inputMode = VoiceInputMode.PushToTalk, waitingToTalk = true), onSendNow = { pressed++ }) }
        val ground = control("Talk", 360f, 640f)
        val end = control("End voice chat", 360f, 640f)
        assertTrue(ground.width == 360f && ground.top < end.top - 40f && ground.bottom == 640f, "the key is only $ground")
        onRoot().performTouchInput { click(Offset(180f, end.top - 24f)) }
        runOnIdle { assertEquals(1, pressed) }
        onAllNodes(hasContentDescription("Mute")).assertCountEquals(0)
        val type = control("Type instead", 360f, 640f)
        // The key under the thumb speaks; End stands before it, where nobody presses to talk.
        assertTrue(end.right <= 130f && type.left >= 230f, "End at $end and Type at $type don't leave the middle to the talk key")
        onRoot().performTouchInput { click(Offset(180f, end.top + 28f)) }
        runOnIdle { assertEquals(2, pressed) }
    }

    /** Pressed to talk, a shut microphone is opened where one would have talked, and End keeps its place through it all. */
    @Test
    fun wherePressingTalksEndNeverMoves() = runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
        val state = mutableStateOf(VoiceChatState(VoicePhase.Listening, inputMode = VoiceInputMode.PushToTalk, waitingToTalk = true))
        setContent { Talk(state.value) }
        val end = control("End voice chat", 360f, 640f)
        for (next in listOf(
            state.value.copy(waitingToTalk = false, talking = true),
            VoiceChatState(VoicePhase.Transcribing, inputMode = VoiceInputMode.PushToTalk),
            VoiceChatState(VoicePhase.Speaking, caption = SAID, captionIsVoice = true, inputMode = VoiceInputMode.PushToTalk),
            VoiceChatState(VoicePhase.Speaking, caption = SAID, captionIsVoice = true, inputMode = VoiceInputMode.Talk),
            VoiceChatState(VoicePhase.Listening, inputMode = VoiceInputMode.PushToTalk, muted = true),
        )) {
            runOnIdle { state.value = next }
            waitForIdle()
            assertEquals(end, control("End voice chat", 360f, 640f), "End moved in ${next.phase}")
        }
        val unmute = control("Unmute", 360f, 640f)
        assertTrue(unmute.center.x in 150f..210f, "Unmute isn't in the middle: $unmute")
    }

    @Test
    fun rightToLeftTheTopLineAndTheControlsAreMirrored() = runSkikoComposeUiTest(size = Size(360f, 740f), density = Density(1f)) {
        setContent { Talk(VoiceChatState(VoicePhase.Listening), rtl = true) }
        val state = onNodeWithText("Listening", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val captions = control("Hide captions", 360f, 740f)
        val more = control("More", 360f, 740f)
        val mute = control("Mute", 360f, 740f)
        val end = control("End voice chat", 360f, 740f)
        assertTrue(state.left > 180f && captions.right < 180f && more.right <= captions.left, "the top line isn't mirrored: $state, $captions, $more")
        assertTrue(mute.left > end.right, "the controls aren't mirrored: $mute, $end")
    }

    @Test
    fun theFoldedPanelIsLowAndItsHeadOpensTheVoiceScreen() = runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
        var opened = 0
        setContent {
            Luna {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    VoicePanel(
                        rememberHazeState(),
                        VoiceChatState(VoicePhase.Listening, muted = true, caption = LONG),
                        onSkip = {},
                        onMute = {},
                        onEnd = {},
                        onExpand = { opened++ },
                    )
                }
            }
        }
        // The head, Unmute and End: one button each, and none behind another.
        onAllNodes(hasClickAction()).assertCountEquals(3)
        val head = onNodeWithText("Muted").fetchSemanticsNode().boundsInRoot
        val end = control("End voice chat", 320f, 640f)
        assertTrue(end.bottom - head.top <= 190f, "the panel stands ${end.bottom - head.top} tall over the chat")
        control("Unmute", 320f, 640f)
        onNodeWithText("Muted").performClick()
        runOnIdle { assertEquals(1, opened) }
    }

    /** The one button named [name]: a thumb's size, all of it in the window. */
    private fun SkikoComposeUiTest.control(name: String, width: Float, height: Float): Rect {
        val bounds = onNode(hasContentDescription(name) and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.width >= 48f && bounds.height >= 48f, "$name is too small to tap at ${width.toInt()} by ${height.toInt()}: $bounds")
        assertTrue(
            bounds.left >= 0f && bounds.top >= 0f && bounds.right <= width && bounds.bottom <= height,
            "$name is off the screen at ${width.toInt()} by ${height.toInt()}: $bounds",
        )
        return bounds
    }

    @Composable
    private fun Talk(
        state: VoiceChatState,
        heard: String? = null,
        rtl: Boolean = false,
        captions: Boolean = true,
        photos: Int = 0,
        onSkip: () -> Unit = {},
        onSendNow: () -> Unit = {},
    ) {
        Luna(rtl) {
            VoiceScreen(
                active = true,
                chatTitle = "Trip to Kyoto",
                state = state,
                lastReply = null,
                captions = captions,
                onToggleCaptions = {},
                onMinimize = {},
                onSkip = onSkip,
                onMute = {},
                onEnd = {},
                onType = {},
                onSendNow = onSendNow,
                onCamera = {},
                photos = photos,
                onInputMode = {},
                heard = heard,
                mobileControls = true,
            )
        }
    }

    @Composable
    private fun Luna(rtl: Boolean = false, content: @Composable () -> Unit) {
        ProvideAppLanguage("en") {
            hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) {
                CompositionLocalProvider(
                    LocalLunaMotion provides false,
                    LocalAccentPalette provides AccentPalette.Moonlight,
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    content = content,
                )
            }
        }
    }

    private companion object {
        const val SAID = "Could we swap Day 2 for Nara instead?"
        const val REQUEST = "Send the new plan to the travel group."
        const val NEWEST = "the tea ceremony to Day 3?"
        const val LONG = "Sure. Nara is about 45 minutes from Kyoto on the Kintetsu line, so Day 2 can start early at the deer park, " +
            "where the deer bow for crackers you can buy from the stalls. After that, Todai-ji is a short walk away. Lunch could be " +
            "near Naramachi, then the Kasuga shrine with its lanterns, and the train back before dinner. Shall I move $NEWEST"
    }
}
