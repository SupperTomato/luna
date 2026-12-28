package dev.hermeskotlin.android

import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import dev.hermeskotlin.core.voice.AndroidLiveCall
import dev.hermeskotlin.core.voice.AndroidSpeechPlayer
import dev.hermeskotlin.core.voice.ChatAudioRoute
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.util.ReflectionHelpers
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BluetoothRoute86Test {
    private val context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audio = shadowOf(manager)
    private val speaker = device(11, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
    private val sco = device(12, AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
    private val ble = device(13, AudioDeviceInfo.TYPE_BLE_HEADSET)
    private val music = device(14, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)

    private fun device(id: Int, type: Int) = AudioDeviceInfoBuilder.newBuilder().setType(type).build().also {
        val port = ReflectionHelpers.getField<Any>(it, "mPort")
        ReflectionHelpers.setField(ReflectionHelpers.getField<Any>(port, "mHandle"), "mId", id)
    }

    // Only connect's Android routing step, internal to shared:core. Never open a native peer or microphone.
    private fun AndroidLiveCall.routeAudio() {
        AndroidLiveCall::class.java.declaredMethods.single { it.name.substringBefore('$') == "routeAudio" }.invoke(this)
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test fun losingTheSelectedScoSilencesBothChatsEvenWithAnotherCallHeadsetConnected() {
        val route = ChatAudioRoute()
        val player = AndroidSpeechPlayer(context, route)
        audio.setOutputDevices(listOf(speaker, sco, ble, music))
        audio.setAvailableCommunicationDevices(listOf(speaker, sco, ble))
        val lost = mutableListOf<String>()
        val first = player.chainedChatAudio(talkOver = true, callAudio = true) { lost += "first" }
        val second = player.chainedChatAudio(talkOver = false, callAudio = true) { lost += "second" }
        assertEquals(sco, manager.communicationDevice)
        audio.removeOutputDevice(music, true)
        idle()
        assertTrue(lost.isEmpty())
        audio.setAvailableCommunicationDevices(listOf(speaker, ble))
        audio.removeOutputDevice(sco, true)
        idle()
        assertEquals(listOf("first", "second"), lost)
        assertFalse(route.callAudio())
        assertNull(manager.communicationDevice)
        assertEquals(AudioManager.MODE_NORMAL, manager.mode)
        context.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        idle()
        assertEquals(2, lost.size)
        first()
        second()
        val retry = player.chainedChatAudio(talkOver = false, callAudio = true) { lost += "retry" }
        first()
        assertEquals(ble, manager.communicationDevice)
        retry()
        assertNull(manager.communicationDevice)
    }

    @Test fun reacquiringAfterAModeResetKeepsTheSameHeadsetOrSilencesTheChat() {
        val route = ChatAudioRoute()
        audio.setOutputDevices(listOf(speaker, sco, ble))
        audio.setAvailableCommunicationDevices(listOf(speaker, sco, ble))
        var lost = 0
        val close = AndroidSpeechPlayer(context, route).chainedChatAudio(talkOver = false, callAudio = true) { lost++ }
        assertEquals(sco, manager.communicationDevice)
        manager.clearCommunicationDevice()
        manager.mode = AudioManager.MODE_NORMAL
        audio.setAvailableCommunicationDevices(listOf(speaker, ble, sco))
        assertTrue(route.callAudio())
        assertEquals(sco, manager.communicationDevice)
        // The next listen can see the port disappear before the removal callback arrives.
        audio.setAvailableCommunicationDevices(listOf(speaker, ble))
        assertFalse(route.callAudio())
        assertNull(manager.communicationDevice)
        assertEquals(1, lost)
        close()
    }

    @Test fun anExplicitBleRemovalWinsEvenBeforeTheCommunicationListCatchesUp() {
        audio.setOutputDevices(listOf(speaker, ble, music))
        audio.setAvailableCommunicationDevices(listOf(speaker, ble))
        var lost = 0
        val close = AndroidSpeechPlayer(context).chainedChatAudio(talkOver = false, callAudio = true) { lost++ }
        assertEquals(ble, manager.communicationDevice)
        audio.removeOutputDevice(ble, true)
        idle()
        assertEquals(1, lost)
        assertNull(manager.communicationDevice)
        close()
        audio.removeOutputDevice(music, true)
        idle()
        assertEquals(1, lost)
    }

    @Test fun aLiveRouteNeverShowsARemovedBluetoothIdAsSelectedWhileAndroidReroutes() = runTest {
        audio.setOutputDevices(listOf(speaker, sco))
        audio.setAvailableCommunicationDevices(listOf(speaker, sco))
        val call = AndroidLiveCall(context)
        call.routeAudio()
        val output = assertNotNull(call.audioOutput)
        assertEquals(sco.id, output.state.value.selectedId)
        audio.setAvailableCommunicationDevices(listOf(speaker))
        audio.removeOutputDevice(sco, true)
        idle()
        assertEquals(listOf(speaker.id), output.state.value.routes.map { it.id })
        assertNull(output.state.value.selectedId)
        assertFalse(output.select(sco.id))
        assertTrue(output.select(speaker.id))
        assertEquals(speaker.id, output.state.value.selectedId)
        call.close()
        assertNull(manager.communicationDevice)
    }

    @Test fun repeatingLiveRouteSetupDoesNotOverwriteTheModeToRestore() {
        audio.setOutputDevices(listOf(speaker, sco))
        audio.setAvailableCommunicationDevices(listOf(speaker, sco))
        val call = AndroidLiveCall(context)
        call.routeAudio()
        call.routeAudio()
        assertEquals(sco, manager.communicationDevice)
        call.close()
        assertEquals(AudioManager.MODE_NORMAL, manager.mode)
        assertNull(manager.communicationDevice)
    }

    @Test fun losingMediaOnlyBluetoothEndsTheLiveCallAndDoesNotSelectTheSpeaker() {
        audio.setOutputDevices(listOf(speaker, music))
        audio.setAvailableCommunicationDevices(listOf(speaker))
        val call = AndroidLiveCall(context)
        call.routeAudio()
        assertNull(manager.communicationDevice)
        audio.removeOutputDevice(music, true)
        idle()
        assertTrue(call.events.tryReceive().isClosed)
        assertNull(manager.communicationDevice)
        assertEquals(AudioManager.MODE_NORMAL, manager.mode)
    }
}
