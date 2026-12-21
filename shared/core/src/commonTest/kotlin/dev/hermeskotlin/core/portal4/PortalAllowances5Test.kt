package dev.hermeskotlin.core.portal4

import dev.hermeskotlin.core.network.HermesJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A window plan's allowances and its "Keep going on credits", read from an invented `billing.state`. */
class PortalAllowances5Test {

    private fun state(json: String): BillingState = HermesJson.decodeFromString(BillingState.serializer(), json)

    private val windowPlan = """
        {"ok":true,"logged_in":true,"is_admin":true,"balance_display":"${'$'}12.00","keep_going_on_credits":false,
         "plan_usage":{"kind":"usage_window","plan":"Plus","credits_pay":false,"paused_reason":null,
           "gauges":[
             {"label":"day","left_fraction":0.8,"style":"green","resets_at_ms":1000000,"scope":"all","title":""},
             {"label":"week","left_fraction":0.4,"style":"yellow","resets_at_ms":null,"scope":"all","title":""},
             {"label":"burst","left_fraction":0.05,"style":"red","scope":"all","title":"Burst"}
           ]}}
    """.trimIndent()

    @Test
    fun aWindowPlanShowsItsBarsAndTheSwitch() {
        val billing = state(windowPlan)
        val gauges = PortalAllowances5.gauges(billing)

        assertEquals(listOf("day", "week", "burst"), gauges.map { it.label })
        assertEquals(listOf(20, 60, 95), gauges.map { it.usedPercent })
        assertEquals("Burst", gauges[2].title)
        assertEquals(false, billing.keepGoingOnCredits)
        assertTrue(PortalAllowances5.canSwitch(billing))
    }

    @Test
    fun aPlanWithoutWindowsShowsNothing() {
        val billing = state("""{"ok":true,"logged_in":true,"balance_display":"${'$'}3.00","plan_usage":null}""")

        assertTrue(PortalAllowances5.gauges(billing).isEmpty())
        assertFalse(PortalAllowances5.canSwitch(billing))
        assertTrue(PortalAllowances5.gauges(null).isEmpty())
    }

    @Test
    fun theSwitchNeedsTheGatewayToReportItAndAnAdmin() {
        // An older gateway leaves keep_going_on_credits out: no switch, the bars still show.
        val older = state(windowPlan.replace("\"keep_going_on_credits\":false,", ""))
        assertNull(older.keepGoingOnCredits)
        assertFalse(PortalAllowances5.canSwitch(older))
        assertEquals(3, PortalAllowances5.gauges(older).size)
        assertFalse(PortalAllowances5.canSwitch(state(windowPlan.replace("\"is_admin\":true", "\"is_admin\":false"))))
    }

    @Test
    fun resetTimesInMinutesHoursOrDays() {
        assertNull(PortalAllowances5.resetIn(null, 0))
        assertNull(PortalAllowances5.resetIn(1_000, 2_000))
        assertEquals(5L to PortalAllowances5.ResetUnit.Minutes, PortalAllowances5.resetIn(5 * 60_000L, 0))
        assertEquals(3L to PortalAllowances5.ResetUnit.Hours, PortalAllowances5.resetIn(150 * 60_000L, 0))
        assertEquals(4L to PortalAllowances5.ResetUnit.Days, PortalAllowances5.resetIn(4 * 24 * 3_600_000L, 0))
    }
}
