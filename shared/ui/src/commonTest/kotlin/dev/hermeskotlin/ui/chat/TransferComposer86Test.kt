package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModelStore
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.models.ModelsApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.pet.PetApi
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.slash.SlashApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.sync86.TransferSource86
import dev.hermeskotlin.core.voice.*
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class TransferComposer86Test {
    @Test fun onlyRetiresTheApprovedDraftAndFilesNeverSwitchesChatsOrSends() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val vms = ViewModelStore()
        val client = createHttpClient(MockEngine { error("no network on local retire") })
        try {
            val store = InMemoryKeyValueStore()
            val drafts = DraftStore(store)
            val connection = GatewayConnection(AuthApi(client, PersistentCookiesStorage(store)), { _, _ -> error("no socket") }, backgroundScope)
            val sessions = SessionsApi(client)
            val host = ChatHost(connection, sessions, backgroundScope)
            val settings = SettingsStore(store, backgroundScope)
            settings.settings.first { it != null }
            val vm = ChatViewModel(
                connection, host, LastChatStore(store), drafts, ModelsApi(connection), MediaApi(client), SlashApi(connection),
                sessions, ProfilesApi(client), settings, PetApi(connection), JourneyApi(client), AudioApi(client),
                object : VoiceRecorder {
                    override suspend fun record(activity: VoiceActivity, onLevel: (Float) -> Unit, onSpeech: () -> Unit): Recording = error("no audio")
                    override fun finish() = Unit
                }, object : SpeechPlayer { override suspend fun play(audio: SpokenAudio) = Unit },
                backgroundScope, BotsApi(connection), { null }, object : VoiceKeepAlive {
                    override fun hold(onEnd: () -> Unit, onLost: () -> Unit) = false
                    override fun release() = Unit
                }, NoDeviceDictation, { _, _ -> null },
            )
            vms.put("chat", vm)
            val gateway = SavedGateway("https://gateway.example")
            val target = ChatTarget(gateway, null, null, nonce = 12, profile = "work")
            vm.open(target)
            runCurrent()
            val chat = assertNotNull(host.session.value)
            val photo = OutgoingAttachment("a", "moon.png", "image/png", byteArrayOf(1, 2))
            vm.addAttachments(listOf(photo))
            vm.composer.setTextAndPlaceCursorAtEnd("changed")
            assertFalse(vm.retireTransfer86(chat, target, TransferSource86("old", listOf(photo))))
            assertFalse(vm.retireTransfer86(chat, target, TransferSource86("changed", emptyList())))
            assertEquals("changed", vm.composer.text.toString())
            assertSame(photo, vm.attachments.value.single())
            val source = TransferSource86("changed", listOf(photo))
            drafts.set(gateway.gatewayUrl, null, "another window", "work")
            assertFalse(vm.retireTransfer86(chat, target, source))
            assertEquals("another window", drafts.get(gateway.gatewayUrl, null, "work"))
            drafts.set(gateway.gatewayUrl, null, "changed", "work")
            assertTrue(vm.retireTransfer86(chat, target, source))
            assertTrue(vm.composer.text.isEmpty() && vm.attachments.value.isEmpty())
            assertNull(drafts.get(gateway.gatewayUrl, null, "work"))
            vm.open(target.copy(profile = "other"))
            vm.composer.setTextAndPlaceCursorAtEnd("changed")
            vm.addAttachments(listOf(photo))
            assertFalse(vm.retireTransfer86(chat, target, source))
            assertSame(photo, vm.attachments.value.single())
            assertEquals("changed", vm.composer.text.toString())
        } finally {
            vms.clear()
            client.close()
            Dispatchers.resetMain()
        }
    }
}
