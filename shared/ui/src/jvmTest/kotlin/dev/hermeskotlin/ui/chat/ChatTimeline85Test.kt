package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.chat.TimelineEntry
import dev.hermeskotlin.core.chat.TimelineWindow
import dev.hermeskotlin.core.chat.TranscriptEvent
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.models.ModelsApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.pet.PetApi
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.slash.SlashApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.voice.AudioApi
import dev.hermeskotlin.core.voice.NoDeviceDictation
import dev.hermeskotlin.core.voice.NoSpeechPlayer
import dev.hermeskotlin.core.voice.NoVoiceRecorder
import dev.hermeskotlin.core.voice.VoiceKeepAlive
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.preview.PreviewChatActions
import dev.hermeskotlin.ui.voice.DictationState
import dev.hermeskotlin.ui.voice.VoiceChatState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ChatTimeline85Test {
    private val loaded = (100L..165L).map { ChatMessage.User("row-$it", "Recent $it", rowId = it) }

    @Test
    fun indexKeepsTheGatewayOrderAndUsesAlreadyLoadedCompactedAndLivePrompts() {
        val prompts = timelinePrompts(
            listOf(TimelineEntry(91, "First"), TimelineEntry(11, "Second")),
            listOf(ChatMessage.User("row-11", "Second (full)", reactionRowId = 11),
                ChatMessage.User("hidden", "Hidden", hidden = true), ChatMessage.User("sending", "Just sent")),
        )
        assertEquals(listOf(91L, 11L, null), prompts.map { it.rowId })
        assertEquals(listOf(null, "row-11", "sending"), prompts.map { it.localKey })
        assertEquals(listOf("First", "Second (full)", "Just sent"), prompts.map { it.preview })
    }

    @Test
    fun runningPromptUsesItsLiveKeyUntilTheCompletionReceiptNamesItsRow() {
        val index = listOf(TimelineEntry(91, "Again"), TimelineEntry(11, "Again", 102.0))
        val live = ChatMessage.User("local-1", "Again", timestamp = 100.0, submissionId = "sending")
        val stream = ChatMessage.Assistant("answer", "Starting", streaming = true)
        val prompts = timelinePrompts(index, listOf(live, stream))
        assertEquals(listOf(91L, 11L), prompts.map { it.rowId })
        assertEquals(listOf(null, live.key), prompts.map { it.localKey })
        assertEquals(prompts, timelinePrompts(index, listOf(live.copy(rowId = 11), stream)))
        val long = live.copy(text = "🤖\n  " + "x".repeat(130))
        val preview = "🤖 " + "x".repeat(117) + "…"
        assertEquals(long.key, timelinePrompts(listOf(TimelineEntry(12, preview)), listOf(long)).single().localKey)
    }

    @Test
    fun matchingWordsDoNotStealAStoredPromptOrTheEndOfAPartialPage() {
        val index = listOf(TimelineEntry(8, "Again", 100.0))
        val live = ChatMessage.User("local-1", "Again")
        val stored = ChatMessage.User("row-8", "Again", rowId = 8)
        assertEquals(listOf(stored.key, live.key), timelinePrompts(index, listOf(stored, live)).map { it.localKey })
        assertEquals(2, timelinePrompts(index, listOf(live), complete = false).size)
        for (other in listOf(live.copy(pending = true), live.copy(queued = true), live.copy(timestamp = 1000.0), live.copy(text = "Again!"))) {
            assertEquals(listOf(null, live.key), timelinePrompts(index, listOf(other)).map { it.localKey })
        }
    }

    @Test
    fun chatMenuRequiresTheBoundGatewayProfileAndSessionAndAnExplicitTap() = runComposeUiTest {
        val fixture = Fixture()
        val models = ViewModelStore()
        val target = ChatTarget(SavedGateway("https://example.org"), "s", "Chat", profile = "work")
        var route by mutableStateOf(target)
        var dismissed = 0
        try {
            val vm = runOnUiThread {
                fixture.viewModel().also {
                    models.put("chat", it)
                    it.open(target)
                }
            }
            waitUntil(timeoutMillis = 10_000) { vm.gatewayScreenOwner.value?.state?.value?.historyLoaded == true }
            setContent {
                HermesTheme(ColorScheme.Light) {
                    Box(Modifier.size(360.dp, 310.dp)) {
                        TimelineMenuAction(vm, route, route.storedSessionId) { dismissed++ }
                    }
                }
            }
            val menu = onNodeWithText("Conversation timeline")
            menu.assertIsDisplayed()
            for (other in listOf(target.copy(profile = "other"), target.copy(storedSessionId = "other"),
                target.copy(gateway = SavedGateway("https://other.example.org")))) {
                runOnIdle { route = other }
                menu.assertDoesNotExist()
            }
            runOnIdle {
                assertTrue("timeline" !in fixture.reads)
                route = target
            }
            menu.assertIsDisplayed().performClick()
            waitUntil(timeoutMillis = 10_000) { vm.gatewayScreenOwner.value?.timeline?.state?.value?.loading == false }
            runOnIdle {
                assertEquals(1, dismissed)
                assertEquals(1, fixture.reads.count { it == "timeline" })
                assertEquals(8L, vm.gatewayScreenOwner.value!!.timeline.state.value!!.entries.single().rowId)
            }
        } finally {
            runOnUiThread { models.clear() }
            fixture.close()
        }
    }

    @Test
    fun directJumpShowsTheAnchorNotTheEndAndReturnsToTheUpdatedTranscript() = runComposeUiTest {
        val firstIndex = CompletableDeferred<Unit>()
        val fixture = Fixture(paged = true, firstIndex = firstIndex)
        var live by mutableStateOf(loaded)
        var backfills = 0
        val actions = object : ChatActions by PreviewChatActions() {
            override fun loadOlder() { backfills++ }
            override fun loadWholeChat() { backfills++ }
        }
        try {
            setContent {
                HermesTheme(ColorScheme.Dark) {
                    Box(Modifier.size(360.dp, 640.dp)) {
                        ChatView(
                            title = "Chat", state = ChatState(storedSessionId = "s", historyLoaded = true, messages = live, olderMessages = true),
                            timeline = fixture.chat.timeline, picker = ModelPickerState(), connected = true,
                            attachments = emptyList(), attachmentError = null, voiceChat = VoiceChatState(),
                            dictation = DictationState(), suggestions = emptyList(), sprite = null, placeholder = "Message",
                            notice = null, actions = actions, onOpenSidebar = {},
                            onNewChat = null, onOpenMenu = null, onOpenModels = {}, onAttach = {}, onDictate = {},
                            onVoiceChat = {}, onOpenPets = {}, onViewImage = {}, onNotice = {},
                        )
                    }
                }
            }
            onNodeWithText("Recent 165").assertIsDisplayed()
            runOnIdle { fixture.chat.timeline.open() }
            // Force a frame before the index arrives. A disabled preview here can swallow a tap,
            // leaving the dialog and the old transcript end on screen at the same time.
            onNodeWithText("Conversation timeline").assertIsDisplayed()
            onNodeWithText("Recent 103").assertDoesNotExist()
            firstIndex.complete(Unit)
            waitUntil(timeoutMillis = 10_000) { fixture.chat.timeline.state.value?.loading == false }
            // A loaded prompt takes the live list out of follow mode without reading a history window.
            onNodeWithText("Recent 103").assertIsDisplayed().assertIsEnabled().performClick()
            onNodeWithText("Conversation timeline").assertDoesNotExist()
            runOnIdle { assertNull(fixture.chat.timeline.state.value) }
            onNodeWithText("Recent 103").assertIsDisplayed()
            onNodeWithText("Recent 165").assertDoesNotExist()
            runOnIdle { fixture.chat.timeline.open() }
            waitUntil(timeoutMillis = 10_000) { fixture.chat.timeline.state.value?.loading == false }
            onNodeWithText("Opening preview").assertIsDisplayed()
            onNodeWithText("Early preview").assertDoesNotExist()
            onNodeWithText("Load more prompts · 1/2").performClick()
            waitUntil(timeoutMillis = 10_000) { fixture.chat.timeline.state.value?.entries?.size == 2 }
            onNodeWithText("Early preview").assertIsDisplayed().performClick()
            waitUntil(timeoutMillis = 10_000) { fixture.chat.timeline.state.value?.window != null }
            onNodeWithText("Early prompt").assertIsDisplayed()
            onNodeWithText("First answer").assertIsDisplayed()
            onNodeWithText("Following 40").assertDoesNotExist()
            runOnIdle { live = live + ChatMessage.User("row-166", "New arrival", rowId = 166) }
            onNodeWithText("Early prompt").assertIsDisplayed()
            onNodeWithContentDescription("Back").performClick()
            onNodeWithText("Early preview").performClick()
            waitUntil(timeoutMillis = 10_000) { fixture.chat.timeline.state.value?.window != null }
            onNodeWithText("Jump to latest").performClick()
            onNodeWithText("Early prompt").assertDoesNotExist()
            onNodeWithText("New arrival").assertIsDisplayed()
            runOnIdle {
                assertEquals(listOf("timeline", "timeline", "timeline", "around", "around"), fixture.reads)
                assertEquals(0, backfills)
            }
        } finally {
            fixture.close()
        }
    }

    @Test
    fun explicitlySelectedRoutineStaysVisibleWithoutRevealingOtherFilteredRoutines() = runComposeUiTest {
        val selected = ChatMessage.Event("row-8", TranscriptEvent.Routine("Daily", "Selected output", result = true))
        val other = ChatMessage.Event("row-9", TranscriptEvent.Routine("Other", "Filtered output", result = true))
        val page = TimelineWindow(selected.key, listOf(selected, other), hasOlder = false, hasNewer = false)
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalAppSettings provides AppSettings(showRoutines = false)) {
                    TimelineHistory(page, Modifier.size(360.dp, 480.dp))
                }
            }
        }
        onNodeWithText("Selected output").assertIsDisplayed()
        onNodeWithText("Filtered output").assertDoesNotExist()
    }

    @Test
    fun unsupportedRouteKeepsLoadedPromptsSearchableInAShortWindow() = runComposeUiTest {
        val fixture = Fixture(unsupported = true)
        var picked: String? = null
        try {
            fixture.chat.timeline.open()
            waitUntil(timeoutMillis = 10_000) { fixture.chat.timeline.state.value?.loading == false }
            setContent {
                HermesTheme(ColorScheme.Light) {
                    Box(Modifier.size(360.dp, 310.dp)) {
                        TimelineContent(fixture.chat.timeline, fixture.chat.timeline.state.value!!, loaded,
                            onLocal = { picked = it }, onLatest = {})
                    }
                }
            }
            onNodeWithText("This gateway can only show loaded prompts.").assertIsDisplayed()
            onNode(hasSetTextAction()).performTextInput("113")
            onNodeWithText("Recent 113").assertIsDisplayed().performClick()
            runOnIdle {
                assertEquals("row-113", picked)
                assertTrue(fixture.reads == listOf("timeline"))
            }
        } finally {
            fixture.close()
        }
    }

    private class Fixture(
        unsupported: Boolean = false,
        paged: Boolean = false,
        firstIndex: CompletableDeferred<Unit>? = null,
    ) {
        val reads = java.util.concurrent.CopyOnWriteArrayList<String>()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val json = headersOf(HttpHeaders.ContentType, "application/json")
        private val client = createHttpClient(MockEngine { request ->
            val path = request.url.encodedPath.substringAfterLast('/')
            reads += path
            if (path == "timeline") firstIndex?.await()
            when {
                unsupported -> respond("""{"detail":"Not Found"}""", HttpStatusCode.NotFound, json)
                path == "messages" -> respond("""{"session_id":"s","profile":"work","messages":[]}""", headers = json)
                path == "timeline" && paged && request.url.parameters["after_row_id"] == null ->
                    respond("""{"session_id":"s","profile":"work","entries":[{"row_id":77,"preview":"Opening preview"}],
                        "pagination":{"limit":500,"after_row_id":0,"returned":1,"total":2,"has_more":true,"next_cursor":6}}""", headers = json)
                path == "timeline" && paged && request.url.parameters["after_row_id"] == "6" ->
                    respond("""{"session_id":"s","profile":"work","entries":[{"row_id":8,"preview":"Early preview"}],
                        "pagination":{"limit":500,"after_row_id":6,"returned":1,"total":2,"has_more":false,"next_cursor":8}}""", headers = json)
                path == "timeline" -> respond("""{"session_id":"s","profile":"work","entries":[{"row_id":8,"preview":"Early preview"}],
                    "pagination":{"limit":500,"after_row_id":0,"returned":1,"total":1,"has_more":false,"next_cursor":null}}""", headers = json)
                path == "around" -> {
                    val more = (10..40).joinToString { """{"role":"user","id":$it,"content":"Following $it"}""" }
                    respond("""{"session_id":"s","profile":"work","messages":[{"role":"user","id":8,"content":"Early prompt"},
                        {"role":"assistant","id":9,"content":"First answer"},$more],"pagination":{"limit":120,"row_id":8,
                        "returned":33,"offset":8,"total":200,"order":"oldest","has_older":true,"has_newer":true}}""", headers = json)
                }
                else -> error(path)
            }
        })
        private val connection = GatewayConnection(AuthApi(client, PersistentCookiesStorage(InMemoryKeyValueStore())),
            { _, _ -> error("timeline does not use RPC") }, scope)
        val chat = ChatSession(GatewayUrl.parse("https://example.org"), "s", null, connection, SessionsApi(client), scope, profile = "work")

        fun viewModel(): ChatViewModel {
            val store = InMemoryKeyValueStore()
            val sessions = SessionsApi(client)
            return ChatViewModel(
                connection, ChatHost(connection, sessions, scope), LastChatStore(store), DraftStore(store),
                ModelsApi(connection), MediaApi(client), SlashApi(connection), sessions, ProfilesApi(client),
                SettingsStore(store, scope), PetApi(connection), JourneyApi(client), AudioApi(client),
                NoVoiceRecorder, NoSpeechPlayer, scope, BotsApi(connection), { null },
                object : VoiceKeepAlive {
                    override fun hold(onEnd: () -> Unit, onLost: () -> Unit) = false
                    override fun release() = Unit
                }, NoDeviceDictation, { _, _ -> null },
            )
        }

        fun close() {
            scope.cancel()
            client.close()
        }
    }
}
