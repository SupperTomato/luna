package dev.hermeskotlin.wear

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.android.gms.wearable.Node
import dev.hermeskotlin.wearlink.WatchRing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertNull

/**
 * How the app's pages lie over each other: it opens on the chats, a chat opens as its own page, and what is said or asked,
 * wherever that starts, brings the talk page up. The link is the real one, to a phone that never answers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w227dp-h227dp-round-watch-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatchPagesTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterHostActivity()).around(composeRule)

    private val context = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = WatchStore(context)
    private val speech = SpeechOut(context)
    private val link by lazy { WatchLink(context, store, speech, scope, WatchRings(context), SilentPhone()) }
    private val listening = MutableStateFlow(Listening())
    private val ringing = MutableStateFlow(emptyMap<String, WatchRing>())

    private class SilentPhone : WatchPhoneTransport {
        override suspend fun reachablePhones(): Set<Node> = awaitCancellation()
        override suspend fun connectedNodes(): List<Node> = emptyList()
        override suspend fun send(node: String, path: String, data: ByteArray) = Unit
        override fun bind(node: String) = Unit
    }

    @After
    fun hangUp() = scope.cancel()

    private fun words(id: Int): String = context.getString(id)

    private fun show() = composeRule.setContent {
        LunaWatchApp(
            link, store, speech, listening, ringing, onRing = {}, onMic = { listening.value = Listening(recording = true) },
            onFinishRecording = {}, onDropRecording = {}, onDismissListeningError = {},
        )
    }

    @Test
    fun theAppOpensOnTheChatsAndItsKeyTalksOnThePageForIt() {
        show()
        composeRule.onNodeWithText(words(R.string.wear_new_chat)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(words(R.string.wear_talk_to_hermes)).performClick()
        composeRule.onNodeWithContentDescription(words(R.string.wear_done_talking)).assertIsDisplayed()
    }

    @Test
    fun aRecordingThatStartsWithoutATapBringsTheTalkPageUp() {
        show()
        composeRule.onNodeWithText(words(R.string.wear_new_chat)).assertIsDisplayed()
        // As after a shake, a raised wrist or the wake phrase.
        composeRule.runOnIdle { listening.value = Listening(recording = true) }
        composeRule.onNodeWithContentDescription(words(R.string.wear_done_talking)).assertIsDisplayed()
    }

    @Test
    fun whatIsAskedFromTheTileComesUpOverTheChatThatIsOpen() {
        store.setChat("c1", "Weekend in Kyoto")
        show()
        composeRule.onNodeWithText("Weekend in Kyoto").performClick()
        // Its own page, to read.
        composeRule.onNodeWithText(words(R.string.wear_history_refresh)).assertIsDisplayed()
        composeRule.runOnIdle { link.ask("Will it rain on Saturday?") }
        composeRule.onNodeWithText("Will it rain on Saturday?").assertIsDisplayed()
    }

    @Test
    fun aNewChatBeginsOnTheTalkPage() {
        store.setChat("c1", "Weekend in Kyoto")
        show()
        composeRule.onNodeWithText(words(R.string.wear_new_chat)).performClick()
        composeRule.onNodeWithText(words(R.string.moon_watch_new_question)).assertIsDisplayed()
        composeRule.runOnIdle { assertNull(store.chat.value.id) }
    }
}
