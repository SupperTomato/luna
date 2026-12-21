package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import dev.hermeskotlin.core.admin.RestartWait5State
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.components.SheetHeader
import kotlin.test.Test

/** The model picker's "updated but not restarted" notice, phone and cover screen, Night and Dawn. */
class CodeSkew5SnapshotsTest {
    private val gateway = GatewayUrl.parse("https://hermes.fixture.example")

    @Test
    fun theNoticeInThePicker() {
        for ((name, wait) in listOf(
            "code-skew" to null,
            "code-skew-waiting" to RestartWait5State.Waiting(gateway, null, 2, 0, 1),
        )) {
            admin5Shoot(name, heightDp = 520) { Notice(wait) }
            admin5Shoot("$name-cover", widthDp = 340, heightDp = 350) { Notice(wait) }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Notice(wait: RestartWait5State?) {
        Column(Modifier.fillMaxWidth()) {
            SheetHeader("Model")
            CodeSkew5View(wait, gateway, canRestart = true, onRecheck = {}, onRestart = {}, onCancel = {}, recheckMs = 3_600_000L)
        }
    }
}
