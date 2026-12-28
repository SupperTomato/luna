package dev.hermeskotlin.ui.composer3

import androidx.compose.runtime.CompositionLocalProvider
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.magpie.magpieLunaSnapshot
import dev.hermeskotlin.ui.preview.PreviewChatActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertTrue

/** The composer's sheets in Night and Dawn at phone width, and the longest of them on the cover screen. Invented words. */
class ObsidianComposerSnapshotsTest {

    private val asked = "Every weekday at 9, check that the backups finished"

    private fun draw(name: String, width: Int = 360, height: Int = 760, open: Composer3Chat.() -> Unit) {
        for (dark in listOf(true, false)) {
            val chat = Composer3Chat(
                GatewayUrl.parse("https://hermes.example"), profile = null, botName = null, actions = PreviewChatActions(text = asked),
                settings = SettingsStore(InMemoryKeyValueStore(), CoroutineScope(Dispatchers.Unconfined)),
                jobs = null, drafts = null, links = null, sessionsApi = null, scope = CoroutineScope(Dispatchers.Unconfined),
            )
            chat.connected = true
            chat.open()
            val file = magpieLunaSnapshot("obsidian-composer-$name-${if (dark) "night" else "dawn"}", width, height, dark) {
                CompositionLocalProvider(
                    LocalAppSettings provides AppSettings(),
                    LocalBotFaces provides BotFaces(listOf(Bot("nova", displayName = "Nova"), Bot("field-notes", displayName = "Field notes"))),
                ) {
                    Composer3Sheets(chat)
                }
            }
            assertTrue(file.length() > 1000, "nothing drawn to $file")
        }
    }

    @Test
    fun theTools() = draw("tools") { toolsOpen = true }

    @Test
    fun theSavedPrompts() {
        draw("prompts") { promptsOpen = true }
        draw("prompts-cover", width = 340, height = 350) { promptsOpen = true }
    }

    @Test
    fun aJobToSchedule() = draw("schedule") { schedule = scheduleDraftFor(asked, fromComposer = true) }

    @Test
    fun theOutline() = draw("outline") {
        messages = listOf(
            ChatMessage.User("u1", "Plan the move to the new flat"),
            ChatMessage.Assistant("a1", "## Before the day\nPack early.\n### Boxes\nLabel each one.\n## On the day\nKeys first."),
            ChatMessage.User("u2", "What could go wrong?"),
            ChatMessage.Assistant("a2", "## Risks\nRain, and a lift out of order."),
        )
        outlineOpen = true
    }

    @Test
    fun theChatsDisplay() = draw("display") { displayOpen = true }

    @Test
    fun whereToForward() = draw("forward") { forwarding = ChatMessage.Assistant("a1", "Keys first, then the boxes marked fragile.") }
}
