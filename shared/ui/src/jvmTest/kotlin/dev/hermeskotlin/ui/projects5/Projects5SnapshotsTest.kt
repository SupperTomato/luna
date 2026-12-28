package dev.hermeskotlin.ui.projects5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chatlist4.GatewayLink
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.profiles.Profile
import dev.hermeskotlin.core.profiles.ProfileRoster
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects5.ProjectAgents5
import dev.hermeskotlin.core.projects5.ProjectPin5
import dev.hermeskotlin.core.projects5.ProjectPinboard5
import dev.hermeskotlin.core.projects5.ProjectPinboards5
import dev.hermeskotlin.core.projects5.ProjectPins5Io
import dev.hermeskotlin.core.projects5.RoomPeers5
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.BotsOrder5Reorder
import dev.hermeskotlin.ui.chat.LocalLunaSheetInline
import dev.hermeskotlin.ui.magpie.magpieLunaSnapshot
import dev.hermeskotlin.ui.rooms.MemberLine
import dev.hermeskotlin.ui.rooms.RoomFind5Mark
import dev.hermeskotlin.ui.rooms.RoomFind5Panel
import dev.hermeskotlin.ui.rooms.RoomFind5State
import dev.hermeskotlin.ui.rooms.RoomPeers5Dialog
import dev.hermeskotlin.ui.rooms.UserLine
import dev.hermeskotlin.ui.rooms.marks
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertTrue

/** Pictures of projects5's new dialogs and panels, in Night and Dawn at phone width and on the 340x350 cover. */
class Projects5SnapshotsTest {
    private fun both(name: String, height: Int = 760, content: @Composable () -> Unit) {
        for (dark in listOf(true, false)) {
            val mode = if (dark) "night" else "dawn"
            assertTrue(magpieLunaSnapshot("p5-$name-$mode", 360, height, dark) { content() }.exists())
            assertTrue(magpieLunaSnapshot("p5-$name-$mode-cover", 340, 350, dark) { content() }.exists())
        }
    }

    @Composable
    private fun Centered(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) { content() }
    }

    private val gateway = GatewayUrl.parse("https://hermes.fixture.example")
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    private val board = ProjectPinboard5(
        updatedAt = 10,
        pins = listOf(
            ProjectPin5("n1", ProjectPin5.NOTE, "Ground rules", text = "Plant in rows of six. Keep the north bed for herbs."),
            ProjectPin5("l1", ProjectPin5.LINK, "Soil guide", url = "https://docs.fixture.example/soil", line = "Which beds want lime"),
            ProjectPin5("f1", ProjectPin5.FILE, "", path = "/srv/orchard/.luna/pinned/layout.pdf", size = 48_000, line = "The site plan"),
        ),
    )

    private val pinsIo = object : ProjectPins5Io {
        override suspend fun read(url: GatewayUrl, profile: String?, path: String): String? =
            if (path.endsWith("index.json")) HermesJson.encodeToString(ProjectPinboard5.serializer(), board) else null
        override suspend fun write(url: GatewayUrl, profile: String?, path: String, text: String): String? = null
        override suspend fun upload(url: GatewayUrl, folder: String, file: OutgoingAttachment): String? = null
        override suspend fun delete(url: GatewayUrl, path: String) = Unit
    }

    @Test
    fun pinboard() {
        both("pins", 820) {
            val boards = remember { ProjectPinboards5(pinsIo, scope) { 1_000L } }
            ProjectPinsSheet(Projects5PinsRequest(gateway, null, "/srv/orchard", "Orchard"), boards, onDismiss = {})
        }
    }

    private val lines = listOf(
        RoomLine.Message(1, fromUser = true, speaker = null, text = "Where should the apple trees go?", eventId = "e1"),
        RoomLine.Message(2, fromUser = false, speaker = "Scout", text = "The apple trees go on the south slope, where the sun stays longest.", eventId = "e2", profile = "scout"),
        RoomLine.Message(3, fromUser = false, speaker = "Critic", text = "Apple roots need drainage; the slope gives it.", eventId = "e3", profile = "critic"),
    )
    private val members = listOf(RoomMember("scout", "scout", "scout", "Scout"), RoomMember("critic", "critic", "critic", "Critic"))
    private val faces = BotFaces(listOf(Bot("scout", displayName = "Scout"), Bot("critic", displayName = "Critic")))

    @Test
    fun roomFind() {
        both("room-find", 640) {
            val find = remember {
                RoomFind5State().apply {
                    open = true
                    query.setTextAndPlaceCursorAtEnd("apple")
                    speaker = "bot:scout"
                    foundSeq = 2
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RoomFind5Panel(find, lines, members, canLoadEarlier = true, loadingEarlier = false, busy = false, keysEnabled = false, onLoadEarlier = {})
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    lines.forEach { line ->
                        line as RoomLine.Message
                        RoomFind5Mark(found = line.seq == find.foundSeq, words = find.marks()?.on(line)) {
                            if (line.fromUser) UserLine(line) else MemberLine(line, continued = false, faces = faces)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun roomFindEveryone() {
        both("room-find-all", 640) {
            val find = remember {
                RoomFind5State().apply {
                    open = true
                    query.setTextAndPlaceCursorAtEnd("apple")
                    foundSeq = 3
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RoomFind5Panel(find, lines, members, canLoadEarlier = false, loadingEarlier = false, busy = false, keysEnabled = false, onLoadEarlier = {})
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    lines.forEach { line ->
                        line as RoomLine.Message
                        RoomFind5Mark(found = line.seq == find.foundSeq, words = find.marks()?.on(line)) {
                            if (line.fromUser) UserLine(line) else MemberLine(line, continued = false, faces = faces)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun botsReorder() {
        val bots = listOf("Scout", "Critic", "Scribe", "Gardener").map { Bot(it.lowercase(), displayName = it) }
        both("bots-reorder", 640) {
            Column(Modifier.padding(12.dp)) { BotsOrder5Reorder(bots, listOf(Bot("archive", displayName = "Archive")), onDone = {}, onCancel = {}) }
        }
    }

    private fun agents(supported: Boolean) = ProjectAgents5(
        call = { method, _ ->
            when (method) {
                "projects.list" -> HermesJson.parseToJsonElement(
                    if (supported) """{"projects":[{"id":"p1","agents":["default","scout"]}]}""" else """{"projects":[{"id":"p1"}]}""",
                )
                else -> null
            }
        },
        scope = scope,
    )

    private val roster = ProfileRoster(
        listOf(Profile("default", isDefault = true, displayName = "Hermes"), Profile("scout", displayName = "Scout"), Profile("critic", displayName = "Critic"), Profile("scribe", displayName = "Scribe")),
        launch = "default",
    )

    @Test
    fun shareSheet() {
        val project = Project("p1", "Orchard", "/srv/orchard", 4)
        for (supported in listOf(true, false)) {
            both(if (supported) "share" else "share-old", 640) {
                val a = remember { agents(supported) }
                ProjectShareSheet(Projects5ShareRequest(gateway, "default", project), a, profilesOf = { roster }, onDismiss = {})
            }
        }
    }

    private val away = SavedGateway("https://away.fixture.example", name = "Workshop")

    private val lender = object : GatewayLink {
        override val gateway = away
        override val connected: Flow<Boolean> = flowOf(true)
        override val events: Flow<String> = flowOf()
        override suspend fun call(method: String, params: JsonObject, timeoutMs: Long, waitMs: Long): JsonElement = when (method) {
            "groups.capabilities" -> HermesJson.parseToJsonElement("""{"methods":["groups.peer.invite"]}""")
            "profiles.list" -> HermesJson.parseToJsonElement("""{"profiles":[{"name":"critic","display_name":"Critic"},{"name":"tinker","display_name":"Tinker"}]}""")
            else -> JsonObject(emptyMap())
        }
        override fun close() = Unit
    }

    @Test
    fun peerDialog() {
        both("peer", 600) {
            val peers = remember { RoomPeers5(home = { _, _ -> null }, links = { lender }, others = { listOf(away) }) }
            // The sheet in its place on the page: a picture has no window for one to rise in.
            CompositionLocalProvider(LocalLunaSheetInline provides true) { RoomPeers5Dialog("r1", peers, onDismiss = {}, onSeated = {}) }
        }
    }
}
