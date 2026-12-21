package dev.hermeskotlin.ui.agents4

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.portal4.BillingState
import dev.hermeskotlin.ui.admin.admin5Shoot
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import kotlin.test.Test

/** The Portal page with a window plan's allowances and its credits switch, phone and cover screen, Night and Dawn. */
class PortalAllowances5SnapshotsTest {

    private val billing: BillingState by lazy {
        val soon = kotlin.time.Clock.System.now().toEpochMilliseconds()
        HermesJson.decodeFromString(
            BillingState.serializer(),
            """
            {"ok":true,"logged_in":true,"is_admin":true,"org_name":"Demo org","role":"OWNER","balance_display":"${'$'}12.40",
             "keep_going_on_credits":false,"charge_presets":["10"],"charge_presets_display":["${'$'}10"],
             "plan_usage":{"kind":"usage_window","plan":"Plus","credits_pay":false,"gauges":[
               {"label":"day","left_fraction":0.72,"style":"green","resets_at_ms":${soon + 5 * 3_600_000L},"scope":"all"},
               {"label":"week","left_fraction":0.38,"style":"yellow","resets_at_ms":${soon + 3 * 86_400_000L},"scope":"all"},
               {"label":"top_tier","left_fraction":0.12,"style":"red","resets_at_ms":${soon + 40 * 60_000L},"scope":"top_tier"}
             ]}}
            """.trimIndent(),
        )
    }

    @Test
    fun allowancesOnThePortalPage() {
        admin5Shoot("portal-allowances", widthDp = 360, heightDp = 1100) {
            PortalView(
                GatewayAccountLoad.Ready(billing, null), CloudLoad.SignedOut, gatewaySignIn = null, busy = false, chargeNote = null,
                onBack = {}, onRefresh = {}, onGatewaySignIn = {}, onOpen = {}, onTopUp = {}, onAutoRefill = {}, onConnectors = {},
                onSwitchAccount = {}, onDelete = { _, _ -> }, onCloudSignIn = {}, onCloudSignOut = {}, onPickOrg = {}, onConnectAgent = {},
            )
        }
        // The cover screen: the allowances block alone, as it scrolls into view there.
        admin5Shoot("portal-allowances-cover", widthDp = 340, heightDp = 350) {
            dev.hermeskotlin.ui.admin.LunaHermesLook {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(12.dp)) {
                    dev.hermeskotlin.ui.settings.Section("Nous account") { PortalAllowances5Rows(billing, busy = false, onKeepGoing = {}) }
                }
            }
        }
    }
}
