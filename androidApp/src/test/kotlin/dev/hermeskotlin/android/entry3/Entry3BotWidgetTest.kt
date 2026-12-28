package dev.hermeskotlin.android.entry3

import android.app.Application
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.widget.WidgetRoom
import dev.hermeskotlin.core.entry3.Entry3BotRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The bot status widget: which bots a pane shows, and what each opens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class Entry3BotWidgetTest {
    private val context = RuntimeEnvironment.getApplication()
    private val rows = listOf(
        Entry3BotRow("scout", "Scout", Entry3BotRow.State.NeedsYou),
        Entry3BotRow("atlas", "Atlas", Entry3BotRow.State.Working),
        Entry3BotRow("juno", "Juno", Entry3BotRow.State.Idle),
    )

    private fun drawn(room: WidgetRoom, staleSince: Long = 0): View =
        Entry3BotWidget.views(context, rows, staleSince, room).apply(context, FrameLayout(context))

    private fun View.shows(id: Int) = findViewById<View>(id).visibility == View.VISIBLE

    @Test
    fun theFirstBotIsLargeWhereItsNameFitsBesideIt() {
        // Two cells by one: one bot. By two: the others in line under it.
        assertEquals(BotsFit(lead = 48, inLine = 0, names = false, states = false, foot = false), botsFit(WidgetRoom(180f, 110f), bots = 4, foot = false))
        assertEquals(BotsFit(lead = 48, inLine = 2, names = true, states = false, foot = true), botsFit(WidgetRoom(180f, 200f), bots = 4, foot = true))
        assertEquals(BotsFit(lead = 64, inLine = 3, names = true, states = false, foot = true), botsFit(WidgetRoom(360f, 200f), bots = 4, foot = true))
    }

    @Test
    fun inANarrowOrALowPaneTheyAllStandInLine() {
        assertEquals(BotsFit(lead = 0, inLine = 1, names = true, states = true, foot = false), botsFit(WidgetRoom(110f, 110f), bots = 4, foot = false))
        assertEquals(BotsFit(lead = 0, inLine = 4, names = true, states = false, foot = false), botsFit(WidgetRoom(360f, 90f), bots = 4, foot = false))
        // How old it is comes before the names.
        assertEquals(BotsFit(lead = 0, inLine = 4, names = false, states = false, foot = true), botsFit(WidgetRoom(360f, 90f), bots = 4, foot = true))
        // One bot has the width for its name.
        assertEquals(48, botsFit(WidgetRoom(360f, 90f), bots = 1, foot = false).lead)
    }

    @Test
    fun theBotThatNeedsTheUserSaysSoInItsOwnColour() {
        val view = drawn(WidgetRoom(180f, 200f))
        assertEquals("Scout", view.findViewById<TextView>(R.id.ea3_bot_name).text.toString())
        assertEquals("Needs you", view.findViewById<TextView>(R.id.ea3_bot_needs).text.toString())
        assertFalse(view.shows(R.id.ea3_bot_state))
        assertTrue(view.shows(R.id.ea3_bot_mark))
    }

    @Test
    fun everyWorldSaysWhoseItIsAndOpensItsBot() {
        val view = drawn(WidgetRoom(180f, 200f))
        val atlas = view.findViewById<View>(R.id.ea3_bot_row2)
        assertEquals("Atlas, working", atlas.contentDescription)
        atlas.performClick()
        assertEquals("hermes://bot/atlas", shadowOf(context).nextStartedActivity.dataString)
        view.findViewById<View>(R.id.ea3_bot_row1).performClick()
        assertEquals("hermes://bot/scout", shadowOf(context).nextStartedActivity.dataString)
        // In line with the rest, the first has the first place.
        assertEquals("Scout, needs you", drawn(WidgetRoom(360f, 90f)).findViewById<View>(R.id.ea3_bot_row2).contentDescription)
    }
}
