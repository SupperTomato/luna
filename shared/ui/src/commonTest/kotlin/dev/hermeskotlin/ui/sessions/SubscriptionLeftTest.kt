package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.models.SubscriptionAccount
import dev.hermeskotlin.core.models.SubscriptionUsage
import dev.hermeskotlin.core.models.SubscriptionWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame

/** Which allowance the subscriptions page makes its figure of, and the Moon it draws beside it. */
class SubscriptionLeftTest {
    private val now = 1_000L
    private val session = SubscriptionWindow("Session", 25.0, resetsAtMillis = now + 60_000)
    private val weekly = SubscriptionWindow("Weekly", 64.0)

    @Test
    fun theFigureIsTheRunningWindowWithTheLeastLeft() {
        assertSame(weekly, tightestWindow(listOf(SubscriptionUsage("one", listOf(session)), SubscriptionUsage("two", listOf(weekly))), now))
        // One past its reset says nothing any more.
        val over = SubscriptionWindow("Daily", 99.0, resetsAtMillis = now)
        assertSame(session, tightestWindow(listOf(SubscriptionUsage("one", listOf(over, session))), now))
        assertNull(tightestWindow(listOf(SubscriptionUsage("one", listOf(over)), SubscriptionUsage("two")), now))
    }

    @Test
    fun onlyWindowsThePageShowsAreLookedAt() {
        val full = SubscriptionWindow("Weekly", 100.0)
        // A provider with accounts shows theirs, and none of an account that is signed out.
        val pooled = SubscriptionUsage(
            "pool",
            windows = listOf(full),
            accounts = listOf(SubscriptionAccount("Work", listOf(session)), SubscriptionAccount("Old", listOf(full), unavailable = true)),
        )
        assertSame(session, tightestWindow(listOf(pooled), now))
        assertSame(full, tightestWindow(listOf(pooled.copy(accounts = emptyList())), now))
    }

    @Test
    fun ofTwoAtTheSameNumberTheFirstIsTheFigure() {
        val other = weekly.copy()
        assertSame(weekly, tightestWindow(listOf(SubscriptionUsage("one", listOf(weekly)), SubscriptionUsage("two", listOf(other))), now))
    }

    @Test
    fun theMoonWanesWithWhatIsLeft() {
        for (left in listOf(0.0, 0.2, 0.5, 0.75, 1.0)) assertEquals(left, moonWithLeft(left).litFraction, 0.001)
        assertFalse(moonWithLeft(0.75).waxing)
        assertFalse(moonWithLeft(0.2).waxing)
        // A report past either end is as far as a moon goes.
        assertEquals(0.0, moonWithLeft(-0.1).litFraction, 0.001)
        assertEquals(1.0, moonWithLeft(1.4).litFraction, 0.001)
    }
}
