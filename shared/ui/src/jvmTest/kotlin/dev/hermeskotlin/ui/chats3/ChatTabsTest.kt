package dev.hermeskotlin.ui.chats3

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chats3.ChatTab
import dev.hermeskotlin.core.chats3.OpenChatTabs
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Chats3Settings
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.ChatTarget
import kotlinx.coroutines.runBlocking
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/** The line of open chats over the chat, on a phone: no pointer there brings a tab its key. */
@OptIn(ExperimentalTestApi::class)
class ChatTabsTest {
    private val tabs = OpenChatTabs(InMemoryKeyValueStore())
    private val gateway = SavedGateway("https://gateway.example")

    // The frame reads the open tabs from the app's own store.
    @BeforeTest
    fun startStore() {
        startKoin { modules(module { single { tabs } }) }
    }

    @AfterTest
    fun stopStore() = stopKoin()

    @Test
    fun theOpenChatsTabHasAKeyToCloseItAndAnotherAnActionForAScreenReader() =
        runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
            runBlocking { tabs.opened(ChatTab(gateway.gatewayUrl.value, sessionId = "b", title = "Packing list")) }
            val owner = object : LifecycleOwner {
                override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.STARTED }
            }
            setContent {
                CompositionLocalProvider(
                    LocalLifecycleOwner provides owner,
                    LocalAppSettings provides AppSettings(chats3 = Chats3Settings(chatTabs = true)),
                ) {
                    HermesTheme(ColorScheme.Dark) {
                        Chats3ChatFrame(
                            target = ChatTarget(gateway, "a", "Weekend trip"), chatState = ChatState(), openSessionId = "a", chatsProfile = null,
                            railChats = emptyList(), railStatuses = emptyMap(), navigation = Chats3Navigation({}, {}),
                        ) {}
                    }
                }
            }
            onNodeWithText("Weekend trip").assertIsSelected()
            val actions = onNodeWithText("Packing list").assertIsNotSelected().fetchSemanticsNode().config[SemanticsActions.CustomActions]
            runOnIdle { actions.single { it.label == "Close tab" }.action() }
            onNodeWithText("Packing list").assertDoesNotExist()

            onNodeWithText("Weekend trip").assertExists()
            onNodeWithContentDescription("Close tab").performClick()
            onNodeWithText("Weekend trip").assertDoesNotExist()
        }
}
