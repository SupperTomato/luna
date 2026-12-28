package dev.hermeskotlin.ui.magpie

import dev.hermeskotlin.core.magpie.LiveFlight
import dev.hermeskotlin.core.magpie.LiveGateway
import dev.hermeskotlin.core.magpie.LiveLimit
import dev.hermeskotlin.core.magpie.LiveLoops
import dev.hermeskotlin.core.magpie.LiveReply
import dev.hermeskotlin.core.magpie.OverviewAccount
import dev.hermeskotlin.core.magpie.OverviewMagpie
import dev.hermeskotlin.core.magpie.OverviewReply
import kotlin.test.Test
import kotlin.test.assertEquals

/** The page's list of tabs, the way back through them, and which sentence the page opens with. */
class MagpiePageTest {

    @Test
    fun everyTabStandsOnceInTheListAndInOrder() {
        assertEquals(MagpieTab.entries.toSet(), MagpiePart.entries.flatMap { it.tabs }.toSet())
        assertEquals(MagpieTab.entries.size, MagpiePart.entries.sumOf { it.tabs.size })
        MagpiePart.entries.forEach { part ->
            assertEquals(part.tabs.sortedBy { it.ordinal }, part.tabs, "the order in $part")
            part.tabs.forEach { assertEquals(part, MagpiePart.of(it)) }
        }
    }

    @Test
    fun backGoesTheWayOneCameWithNoPageTwice() {
        val overview = magpieTrail(emptyList(), MagpieTab.Overview)
        assertEquals(listOf(MagpieTab.Overview), overview)
        // The open tab picked again adds nothing.
        assertEquals(overview, magpieTrail(overview, MagpieTab.Overview))

        val quotas = magpieTrail(overview, MagpieTab.Quotas)
        assertEquals(listOf(MagpieTab.Overview, MagpieTab.Quotas), quotas)
        // Links in a circle don't make Back go round it.
        assertEquals(listOf(MagpieTab.Quotas, MagpieTab.Overview), magpieTrail(quotas, MagpieTab.Overview))
    }

    @Test
    fun theWorstIsSaidFirst() {
        val up = OverviewReply(magpie = OverviewMagpie(online = true), accounts = listOf(OverviewAccount(id = "a", name = "Acme")))
        val broken = up.copy(accounts = up.accounts + OverviewAccount(id = "b", name = "Bravo", error = "401"))
        val busy = LiveReply(hermes = LiveFlight(count = 1), gateway = LiveGateway(inflight = 3))

        assertEquals(MagpieStanding.Quiet, magpieStanding(up, LiveReply()))
        assertEquals(MagpieStanding.Quiet, magpieStanding(up, live = null))
        assertEquals(MagpieStanding.Busy, magpieStanding(up, busy))
        assertEquals(MagpieStanding.Errors, magpieStanding(broken, busy))
        assertEquals(MagpieStanding.Limited, magpieStanding(broken, busy.copy(limit = LiveLimit(known = true, limited = true))))
        assertEquals(MagpieStanding.Looping, magpieStanding(broken, busy.copy(limit = LiveLimit(limited = true), loops = LiveLoops(now = true))))
        assertEquals(MagpieStanding.Offline, magpieStanding(broken.copy(magpie = OverviewMagpie(online = false)), busy))
    }

    @Test
    fun whatIsUnderWayIsNeverLessThanHermesHas() {
        assertEquals(3, magpieUnderWay(LiveReply(hermes = LiveFlight(count = 1), gateway = LiveGateway(inflight = 3))))
        // A gateway that doesn't count, and one that is behind.
        assertEquals(2, magpieUnderWay(LiveReply(hermes = LiveFlight(count = 2))))
        assertEquals(2, magpieUnderWay(LiveReply(hermes = LiveFlight(count = 2), gateway = LiveGateway(inflight = 1))))
    }
}
