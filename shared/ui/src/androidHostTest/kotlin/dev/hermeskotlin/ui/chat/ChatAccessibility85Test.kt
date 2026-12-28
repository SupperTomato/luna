package dev.hermeskotlin.ui.chat

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chats3.TemporaryChats
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.memorybots.IncognitoChats
import dev.hermeskotlin.core.memorybots.MemoryGuardApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.chats3.Chats3ChatFrame
import dev.hermeskotlin.ui.chats3.Chats3Navigation
import dev.hermeskotlin.ui.chats3.LocalChatFrameTop
import dev.hermeskotlin.ui.preview.PreviewChatActions
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatAccessibility85Test {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val app = RuntimeEnvironment.getApplication()
                Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                    ComponentName(app.packageName, ComponentActivity::class.java.name),
                )
                base.evaluate()
            }
        }
    }).around(compose)

    private fun prompt(text: String = "Plan a day trip", keyboard: Boolean = false): SemanticsNodeInteraction {
        compose.setContent {
            HermesTheme(ColorScheme.Light) {
                if (keyboard) {
                    val input = LocalInputModeManager.current
                    LaunchedEffect(input) { input.requestInputMode(InputMode.Keyboard) }
                }
                UserBubble(
                    ChatMessage.User(key = "prompt", text = text), PreviewChatActions(), connected = true,
                    editLabel = "Edit", onEdit = null, onBranch = null, editing = false,
                )
            }
        }
        return compose.onNodeWithText(text)
    }

    @Test
    fun accessibilityClickOpensMessageActions() {
        prompt().performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
        compose.onNodeWithText("Message actions").assertIsDisplayed()
        compose.onNodeWithText("Copy").assertIsDisplayed()
    }

    @Test
    fun accessibilityLongClickStillOpensMessageActions() {
        val bubble = prompt()
        assertEquals("Message actions", bubble.fetchSemanticsNode().config[SemanticsActions.OnLongClick].label)
        bubble.performSemanticsAction(SemanticsActions.OnLongClick) { assertTrue(it()) }
        compose.onNodeWithText("Message actions").assertIsDisplayed()
    }

    @Test
    fun enterOnTheFocusedPromptOpensMessageActions() {
        prompt(keyboard = true).performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }
            .assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        compose.onNodeWithText("Message actions").assertIsDisplayed()
    }

    @Test
    fun enterOnShowAllStillExpandsThePrompt() {
        prompt((1..20).joinToString("\n") { "Line $it" }, keyboard = true)
        compose.onNodeWithText("Show all").performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }
            .assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        compose.onNodeWithText("Show less").assertExists()
        compose.onNodeWithText("Message actions").assertDoesNotExist()
    }

    @Test
    fun touchStillRequiresALongPress() {
        val bubble = prompt()
        bubble.performTouchInput { click() }
        compose.onNodeWithText("Message actions").assertDoesNotExist()
        bubble.performTouchInput { longClick() }
        compose.onNodeWithText("Message actions").assertIsDisplayed()
    }

    private val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

    @Test
    fun temporaryChatReportsItsStateAndGatesIncognito() = withNewChat {
        val temporary = compose.onNodeWithText("Temporary chat").assert(switch).assertIsOff()
        compose.onNodeWithText("Incognito").assertDoesNotExist()
        temporary.performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }.assertIsOn()
        compose.onNodeWithText("Incognito").assertIsDisplayed()
        temporary.performTouchInput { click() }.assertIsOff()
        compose.onNodeWithText("Incognito").assertDoesNotExist()
    }

    @Test
    fun incognitoReportsItsStateAndResetsWithTemporaryChat() = withNewChat {
        val temporary = compose.onNodeWithText("Temporary chat").performClick()
        val incognito = compose.onNodeWithText("Incognito").assert(switch).assertIsOff()
        incognito.performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }.assertIsOn()
        temporary.performClick()
        incognito.assertDoesNotExist()
        temporary.performClick()
        incognito.assertIsOff()
    }

    @Test
    fun incognitoIsAnOffDisabledSwitchWithoutThePlugin() = withNewChat(HttpStatusCode.NotFound) {
        compose.onNodeWithText("Temporary chat").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Incognito") and isNotEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Incognito").assertIsNotEnabled().assert(switch).assertIsOff()
    }

    /** Host the same pair of rows the chat draws under its title, with a mock plugin response. */
    private fun withNewChat(status: HttpStatusCode = HttpStatusCode.OK, check: () -> Unit) {
        val client = createHttpClient(MockEngine { respond("{}", status, headersOf(HttpHeaders.ContentType, "application/json")) })
        startKoin {
            modules(module {
                single { TemporaryChats(InMemoryKeyValueStore(), SessionsApi(client), null) }
                single { MemoryGuardApi(client) }
                single { IncognitoChats(get()) }
            })
        }
        try {
            compose.setContent {
                HermesTheme(ColorScheme.Light) {
                    Chats3ChatFrame(
                        target = ChatTarget(SavedGateway("https://gateway.example"), null, null),
                        chatState = ChatState(), openSessionId = null, chatsProfile = null,
                        railChats = emptyList(), railStatuses = emptyMap(), navigation = Chats3Navigation({}, {}),
                    ) { Column { LocalChatFrameTop.current?.invoke() } }
                }
            }
            check()
        } finally {
            stopKoin()
            client.close()
        }
    }
}
