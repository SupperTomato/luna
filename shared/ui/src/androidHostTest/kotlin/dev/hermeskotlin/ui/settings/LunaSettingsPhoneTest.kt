package dev.hermeskotlin.ui.settings

import android.content.ComponentName
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.HermesLook
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.components.SkyBackground
import dev.hermeskotlin.designsystem.hermesTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * On the phone, where most rows are: every page draws in light and dark without Koin, every switch it shows is in the
 * search's index under it, and no row is on two of the pages Settings draws. The first page calls the device a phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LunaSettingsPhoneTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterHostActivity()).around(composeRule)

    private val opened = AppSettings(dictation = true, otherChatsAlerts = true, suggestedReplies = true, wakePhrase = true, pushAnywhere = true)

    @Test
    fun everyPageDrawsAndEverySwitchIsIndexedOnce() {
        val recorder = LunaSettingsRecorder()
        var shown by mutableStateOf<Pair<LunaSettingsPage, Boolean>?>(null)
        composeRule.setContent {
            val current = shown
            HermesTheme(if (current?.second == true) ColorScheme.Dark else ColorScheme.Light) {
                Box {
                    LunaSettingsIndex(recorder, lunaSettingsSearchedPages()) { p ->
                        LunaSettingsPageBody(p, LunaSettingsDeps(opened, pushAvailable = true), onOpen = {})
                    }
                    if (current != null) {
                        key(current) {
                            SettingsView(opened, GatewayInfo(), "https://fixture.example", {}, {}, {}, {}, pushAvailable = true, startPage = current.first)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val rows = recorder.rows()
        assertTrue("the index has ${rows.size} rows", rows.size > 150)
        val twice = rows.filter { !it.first.overlay }
            .groupBy { it.second }.mapValues { (_, at) -> at.map { it.first }.distinct() }.filterValues { it.size > 1 }
        assertTrue("rows on two pages: $twice", twice.isEmpty())

        // Every page is checked before failing, so one run names every switch the search misses.
        val notIndexed = mutableListOf<String>()
        for (page in LunaSettingsPage.drawn.filter(::lunaSettingsPageShown)) {
            for (dark in listOf(false, true)) {
                composeRule.runOnIdle { shown = page to dark }
                composeRule.waitForIdle()
                val indexed = recorder.rows().filter { it.first == page }.map { it.second }.toSet()
                val switches = composeRule.onAllNodes(isToggleable()).fetchSemanticsNodes().mapNotNull { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
                }
                val missing = switches.filter { it !in indexed }
                if (missing.isNotEmpty()) notIndexed += "$page${if (dark) " (dark)" else ""}: $missing"
            }
        }
        assertTrue("pages draw switches the search doesn't know: $notIndexed", notIndexed.isEmpty())
    }

    /** The first page as a phone has it, drawn to `shared/ui/build/magpie-snapshots/luna-settings-phone-*.png` in Night and Dawn. */
    @Test
    @Config(qualifiers = "w360dp-h880dp-xhdpi")
    fun theFirstPageIsAPhones() {
        var scheme by mutableStateOf<ColorScheme>(MoonlightNight)
        composeRule.activityRule.scenario.onActivity { it.actionBar?.hide() }
        composeRule.setContent {
            hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(scheme) {
                CompositionLocalProvider(LocalLunaMotion provides false, LocalAccentPalette provides AccentPalette.Moonlight) {
                    SkyBackground(Modifier.fillMaxSize().testTag(PAGE)) {
                        SettingsView(AppSettings(), GatewayInfo(), "https://fixture.example", {}, {}, {}, {})
                    }
                }
            }
        }
        for ((mode, colors) in listOf("night" to MoonlightNight, "dawn" to MoonlightDawn)) {
            composeRule.runOnIdle { scheme = colors }
            composeRule.waitForIdle()
            val out = File("build/magpie-snapshots/luna-settings-phone-$mode.png").absoluteFile
            out.parentFile.mkdirs()
            val picture = composeRule.onNodeWithTag(PAGE).captureToImage().asAndroidBitmap()
            out.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertEquals("a phone's page is 360 dp wide", 720, picture.width)
        }
        composeRule.onNodeWithText("This phone").assertExists()
        composeRule.onNodeWithText("This computer").assertDoesNotExist()
    }

    private class RegisterHostActivity : TestRule {
        override fun apply(base: Statement, description: Description): Statement = object : Statement() {
            override fun evaluate() {
                val app = RuntimeEnvironment.getApplication()
                Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                    ComponentName(app.packageName, ComponentActivity::class.java.name),
                )
                base.evaluate()
            }
        }
    }

    private companion object {
        const val PAGE = "settings"
    }
}
