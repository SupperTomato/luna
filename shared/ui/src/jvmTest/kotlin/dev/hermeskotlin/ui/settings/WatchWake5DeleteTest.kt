package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.core.voice.handsfree.*
import dev.hermeskotlin.core.voice.listen4.*
import dev.hermeskotlin.designsystem.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The keyword pack's Delete says first what stops using it, and afterwards the phone's and the watch's settings agree (W5-1). */
@OptIn(ExperimentalTestApi::class)
class WatchWake5DeleteTest {
    private class Pack : HandsFreeModelPack {
        override val spec = Listen4Packs.keywords
        override val state = MutableStateFlow<HandsFreePackState>(HandsFreePackState.Installed)
        override val folder = "/fixture.example/keyword-spotter"
        var deletes = 0

        override fun metered() = false

        override fun freeBytes() = 8_000_000_000L

        override fun download() = Unit

        override fun cancel() = Unit

        override suspend fun delete() {
            deletes++
            state.value = HandsFreePackState.NotInstalled
        }
    }

    private val everything = SETTINGS.copy(
        wakePhrase = true,
        watchWakePhrase = true,
        watchWakeListenWith = Listen4WakeEngineChoice.KeywordModel,
        listen4 = Listen4Settings(wakeEngine = Listen4WakeEngineChoice.KeywordModel, callCommands = true),
    )

    private fun assertAllBackToTheRecognizer(settings: AppSettings) {
        assertEquals(Listen4WakeEngineChoice.Recognizer, settings.watchWakeListenWith)
        assertEquals(Listen4WakeEngineChoice.Recognizer, settings.listen4.wakeEngine)
        assertFalse(settings.listen4.callCommands)
    }

    @Test
    fun theWatchRowsDeleteAsksThenEverythingGoesBackToTheRecognizer() = runComposeUiTest {
        var settings by mutableStateOf(everything)
        val pack = Pack()
        setContent { HermesTheme(ColorScheme.Light) { LunaStack { LunaGroup("Watch") { WatchWake5ListenWithRow(settings, { settings = it(settings) }, pack) } } } }
        onNodeWithText("Delete").performClick()
        // Asked first, with what stops using it; Cancel leaves all as it was.
        onNodeWithText("Delete the keyword model?").assertExists()
        onNodeWithText("Cancel").performClick()
        assertEquals(0, pack.deletes)
        assertEquals(everything, settings)
        onNodeWithText("Delete").performClick()
        onAllNodesWithText("Delete").onLast().performClick()
        waitForIdle()
        assertEquals(1, pack.deletes)
        assertAllBackToTheRecognizer(settings)
        // The watch's choice is the recognizer now, so it deletes its own copy; the row says the model is gone.
        onNodeWithText("Keyword model deleted. The watch deletes its copy and listens with its recognizer.").assertExists()
    }

    @Test
    fun thePhonesWakePhrasePageAsksTooAndTheWatchFollows() = runComposeUiTest {
        var settings by mutableStateOf(everything)
        val pack = Pack()
        setContent { HermesTheme(ColorScheme.Light) { LunaStack { LunaGroup("Wake phrase") { Listen4WakeRows(settings, { settings = it(settings) }, pack, phone = true) } } } }
        onNodeWithText("Delete").performClick()
        onNodeWithText("Delete the keyword model?").assertExists()
        onAllNodesWithText("Delete").onLast().performClick()
        waitForIdle()
        assertEquals(1, pack.deletes)
        assertAllBackToTheRecognizer(settings)
    }

    @Test
    fun otherPacksStillDeleteAtOnce() = runComposeUiTest {
        var gone = 0
        val pack = Pack()
        setContent { HermesTheme(ColorScheme.Light) { LunaStack { LunaGroup("Packs") { WakeListening3PackRow(pack, "Other pack", "fixture.example", onDeleted = { gone++ }) } } } }
        onNodeWithText("Delete").performClick()
        waitForIdle()
        assertEquals(1, gone)
        assertEquals(1, pack.deletes)
    }

    @Test
    fun theSettingsHelperResetsAllThree() {
        assertAllBackToTheRecognizer(watchWake5KeywordPackDeleted(everything))
        assertEquals(everything.wakePhrase, watchWake5KeywordPackDeleted(everything).wakePhrase)
    }

    private companion object {
        val SETTINGS = AppSettings()
    }
}
