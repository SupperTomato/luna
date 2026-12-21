package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.core.voice.handsfree.*
import dev.hermeskotlin.core.voice.listen4.*
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.magpie.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Settings › Voice › Voice chat › Wake phrase on the watch › Watch listens with (watchwake5). */
@OptIn(ExperimentalTestApi::class)
class WatchWake5SettingsTest {
    private class Pack(state: HandsFreePackState) : HandsFreeModelPack {
        override val spec = Listen4Packs.keywords
        override val state = MutableStateFlow(state)
        override val folder = "/fixture.example/keyword-spotter"
        var downloads = 0

        override fun metered() = false

        override fun freeBytes() = 8_000_000_000L

        override fun download() {
            downloads++
        }

        override fun cancel() = Unit

        override suspend fun delete() = Unit
    }

    private val watchOn = AppSettings(watchWakePhrase = true)
    private val keyword = watchOn.copy(watchWakeListenWith = Listen4WakeEngineChoice.KeywordModel)

    @Composable
    private fun Rows(settings: AppSettings, pack: HandsFreeModelPack, onUpdate: ((AppSettings) -> AppSettings) -> Unit = {}) {
        LunaStack {
            LunaGroup("Talk on the watch") {
                TalkWatch4SettingsRowsBody(settings, onUpdate)
                WatchWake5ListenWithRow(settings, onUpdate, pack)
            }
        }
    }

    @Test
    fun theRecognizerUntilPickedAndTheModelDownloadsOnlyWhenAgreedTo() = runComposeUiTest {
        assertEquals(Listen4WakeEngineChoice.Recognizer, AppSettings().watchWakeListenWith)
        var settings by mutableStateOf(watchOn)
        val pack = Pack(HandsFreePackState.NotInstalled)
        setContent { HermesTheme(ColorScheme.Light) { Rows(settings, pack) { settings = it(settings) } } }
        onNodeWithText("Watch listens with").assertExists()
        onNodeWithText("Keyword model").performClick()
        assertEquals(0, pack.downloads)
        assertEquals(Listen4WakeEngineChoice.Recognizer, settings.watchWakeListenWith)
        onNodeWithText("Download").performClick()
        assertEquals(1, pack.downloads)
        assertEquals(Listen4WakeEngineChoice.KeywordModel, settings.watchWakeListenWith)
        // The phone's own wake engine is left as it was.
        assertEquals(Listen4WakeEngineChoice.Recognizer, settings.listen4.wakeEngine)
        onNodeWithText("Speech recognizer").performClick()
        assertEquals(Listen4WakeEngineChoice.Recognizer, settings.watchWakeListenWith)
    }

    @Test
    fun withTheModelOnThePhoneItIsPickedAtOnce() = runComposeUiTest {
        var settings by mutableStateOf(watchOn)
        val pack = Pack(HandsFreePackState.Installed)
        setContent { HermesTheme(ColorScheme.Light) { Rows(settings, pack) { settings = it(settings) } } }
        onNodeWithText("Keyword model").performClick()
        assertEquals(Listen4WakeEngineChoice.KeywordModel, settings.watchWakeListenWith)
        assertEquals(0, pack.downloads)
        onNodeWithText("Keyword model for the watch").assertExists()
    }

    @Test
    fun withTheWatchsWakePhraseOffThereIsNoChoice() = runComposeUiTest {
        setContent { HermesTheme(ColorScheme.Light) { Rows(AppSettings(), Pack(HandsFreePackState.Installed)) } }
        onNodeWithText("Watch listens with").assertDoesNotExist()
    }

    @Test
    fun snapshots() {
        for (dark in listOf(true, false)) {
            val mode = if (dark) "night" else "dawn"
            // As the page shows it: the keyword model picked and on both devices.
            val phone = magpieLunaSnapshot("watchwake5-settings-$mode", widthDp = 360, heightDp = 1500, dark = dark) {
                LunaStack(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    LunaGroup("Talk on the watch") {
                        TalkWatch4SettingsRowsBody(keyword) {}
                        WatchWake5ListenWithRow(keyword, {}, Pack(HandsFreePackState.Installed))
                    }
                }
            }
            assertTrue(phone.length() > 0)
            // Picked before this phone has the model: the note under the choice.
            magpieLunaSnapshot("watchwake5-settings-needs-model-$mode", widthDp = 360, heightDp = 360, dark = dark) {
                LunaStack(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    LunaGroup("Talk on the watch") {
                        WatchWake5ListenWithRow(keyword, {}, Pack(HandsFreePackState.NotInstalled))
                    }
                }
            }
            val cover = magpieLunaSnapshot("watchwake5-settings-cover-$mode", widthDp = 340, heightDp = 350, dark = dark) {
                LunaStack(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    LunaGroup("Voice chat") {
                        WatchWake5ListenWithRow(watchOn, {}, Pack(HandsFreePackState.NotInstalled))
                    }
                }
            }
            assertTrue(cover.length() > 0)
        }
    }
}
