package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.chatextras4.ChatExtras4SettingsGroup
import dev.hermeskotlin.ui.magpie.magpieLunaSnapshot
import dev.hermeskotlin.ui.settings.*
import kotlin.test.Test
import kotlin.test.assertTrue

/** Settings › Chats › Replies › For me with chatfinish5's icon count, in Night and Dawn, phone and cover. */
class ChatFinish5ForMeSnapshotsTest {
    private val page: @Composable () -> Unit = {
        CompositionLocalProvider(LocalLunaSettingsLook provides true) {
            Column(Modifier.padding(12.dp)) {
                ChatExtras4SettingsGroup(AppSettings(forMeFromHermes = true, forMeBadge = false)) {}
            }
        }
    }

    @Test
    fun theForMeGroupDraws() {
        for ((mode, dark) in listOf("night" to true, "dawn" to false)) {
            assertTrue(magpieLunaSnapshot("chatfinish5-forme-settings-$mode", 360, 420, dark, content = page).length() > 1000)
            assertTrue(magpieLunaSnapshot("chatfinish5-forme-settings-cover-$mode", 340, 350, dark, content = page).length() > 1000)
        }
    }
}
