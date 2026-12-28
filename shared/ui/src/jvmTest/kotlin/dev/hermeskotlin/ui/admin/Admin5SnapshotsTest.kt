package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.components.SkyBackground
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.magpie.magpieSnapshot
import dev.hermeskotlin.ui.settings.LunaGroup
import org.jetbrains.compose.resources.stringResource
import dev.hermeskotlin.ui.resources.*
import kotlin.test.Test
import kotlin.test.assertTrue

/** Draws [content] as admin5's snapshot [name] in Night and Dawn ("admin5-<name>-night/dawn.png"). */
internal fun admin5Shoot(name: String, widthDp: Int = 360, heightDp: Int = 640, content: @Composable () -> Unit) {
    for (dark in listOf(true, false)) {
        val file = magpieSnapshot("admin5-$name-${if (dark) "night" else "dawn"}", widthDp = widthDp, heightDp = heightDp, dark = dark) {
            ProvideAppLanguage("en") {
                CompositionLocalProvider(LocalAccentPalette provides AccentPalette.Moonlight, LocalLunaMotion provides false) {
                    hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(if (dark) MoonlightNight else MoonlightDawn) {
                        SkyBackground(Modifier.fillMaxSize()) { content() }
                    }
                }
            }
        }
        assertTrue(file.length() > 1000, "nothing drawn to $file")
    }
}

/** admin5's admin pages at phone width (360 dp) and on the cover screen (340 x 350 dp), Night and Dawn. */
class Admin5SnapshotsTest {
    private fun shoot(name: String, widthDp: Int = 360, heightDp: Int = 640, content: @Composable () -> Unit) = admin5Shoot(name, widthDp, heightDp, content)

    @Composable
    private fun RestartWaitPage() {
        AdminScaffold(stringResource(Res.string.gwadmin_maintenance), onBack = {}, onRefresh = {}) {
            LunaGroup(stringResource(Res.string.gwadmin_section_gateway), flat = true) {
                RestartWait5Preview(live = 2, minutesLeft = 27)
            }
        }
    }

    @Test
    fun restartWaitingForLiveChats() {
        shoot("restart-wait") { RestartWaitPage() }
        shoot("restart-wait-cover", widthDp = 340, heightDp = 350) { RestartWaitPage() }
    }
}
