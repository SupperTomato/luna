package dev.hermeskotlin.ui.roomsbots

import dev.hermeskotlin.core.chats3.ProfiledChat
import dev.hermeskotlin.core.roomsbots.FleetCard
import dev.hermeskotlin.core.roomsbots.FleetState
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.components.PhaseTone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the small moon of a chat in the Fleet says of it. */
class FleetPageTest {
    private fun card(state: FleetState, fade: Float = 1f) = FleetCard(ProfiledChat("writer", SessionSummary("draft")), state, fade = fade)

    private fun moon(card: FleetCard) = fleetMark(card)?.let { it.lit to it.tone }

    @Test
    fun aChatThatWaitsIsCopperAndOneAtWorkHalfLit() {
        assertEquals(1f to PhaseTone.NeedsYou, moon(card(FleetState.NeedsYou)))
        assertEquals(0.5f to PhaseTone.Working, moon(card(FleetState.Running)))
    }

    @Test
    fun aFinishedOneWanesAndAnIdleOneHasNone() {
        assertEquals(1f to PhaseTone.Lit, moon(card(FleetState.Completed)))
        assertEquals(0.4f to PhaseTone.Lit, moon(card(FleetState.Completed, fade = 0.4f)))
        assertNull(moon(card(FleetState.Idle)))
    }
}
