package dev.hermeskotlin.ui

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.hermeskotlin.ui.components.PaletteItem
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class PhonePalette81Test {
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

    @Test
    fun activeChatKeepsFindAndPhoneCommandsWithoutDesktopRowsOrKeyHints() {
        var items = emptyList<PaletteItem>()
        var roomItems = emptyList<PaletteItem>()
        var shortcut: Shortcut? = null
        val commands = HomeCommands(
            newChat = {},
            settings = {},
            gateways = {},
            openChat = {},
            openBot = {},
            chatMenu = {},
            usage = {},
            processes = {},
            checkpoints = {},
            theme = {},
            fire = { shortcut = it },
            talk = {},
        )
        compose.setContent {
            val entries = paletteItems(emptyList(), emptyList(), commands, pushAvailable = false)
            val inRoom = paletteItems(emptyList(), emptyList(), commands, pushAvailable = false, chatAvailable = false)
            SideEffect {
                items = entries
                roomItems = inRoom
            }
        }
        compose.runOnIdle {
            val labels = items.map { it.label }
            val required = listOf(
                "New chat", "Search chats", "Settings", "Home", "Open the menu", "Edit this menu",
                "Pick a model", "Find in chat", "Chat options", "Usage", "Processes", "Checkpoints",
            )
            assertEquals(emptyList(), required - labels, "Missing phone commands")
            items.single { it.label == "Find in chat" }.run()
            assertEquals(Shortcut.FindInChat, shortcut)

            val desktopOnly = setOf("Open in a new window", "Keyboard shortcuts")
            assertEquals(emptySet(), labels.intersect(desktopOnly), "Desktop commands on a phone")
            items.forEach { assertNull(it.hint, "Keyboard hint on ${it.label}") }
            val roomLabels = roomItems.map { it.label }
            val chatOnly = setOf("Pick a model", "Find in chat", "Chat options", "Usage", "Processes", "Checkpoints")
            assertEquals(emptySet(), roomLabels.intersect(chatOnly), "A room must not dispatch into a hidden chat")
            assertEquals(emptyList(), listOf("New chat", "Search chats", "Home") - roomLabels)
        }
    }
}
