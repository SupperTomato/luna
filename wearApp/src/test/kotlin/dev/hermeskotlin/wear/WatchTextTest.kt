package dev.hermeskotlin.wear

import androidx.compose.ui.graphics.Color
import dev.hermeskotlin.wearlink.ReplyPhase
import dev.hermeskotlin.wearlink.WatchAccent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchTextTest {

    @Test
    fun longChatLabelsClearTheRoundShoulder() {
        for (width in listOf(160f, 192f, 227f, 240f)) {
            val radius = width / 2f
            val half = radius - chatTabInset(width)
            val y = radius - 28f // top of the picker below the clock
            assertTrue(half * half + y * y <= radius * radius + 0.01f, "Past the bezel at $width")
            assertTrue(half - 2f >= 48f, "Tap target too small at $width")
        }
    }

    @Test
    fun theVoicesLightFollowsTheAccentButStatesDoNot() {
        val purple = Color(0xFFA78BFA)
        assertEquals(purple, rimLight(WatchMood.Listening, purple).far)
        assertEquals(purple, rimLight(WatchMood.Speaking, purple).far)
        assertEquals(Earthshine, rimLight(WatchMood.Working, purple).core)
        assertEquals(Eclipse, rimLight(WatchMood.Waiting, purple).core)
        assertEquals(Danger, rimLight(WatchMood.Failed, purple).core)
        assertEquals(InkQuiet, contextInk(0.2f))
        assertEquals(Warning, contextInk(0.8f))
        assertEquals(Danger, contextInk(0.95f))
    }

    @Test
    fun syncedPaletteChangesAccentRolesOnly() {
        val colors = watchColors(WatchAccent("dark:Violet:1", 0xFFA78BFA.toInt(), 0xFFA78BFA.toInt(),
            0xFF0A0A0C.toInt(), 0xFFA78BFA.toInt()))
        assertEquals(Color(0xFFA78BFA), colors.primary)
        assertEquals(Color(0xFFA78BFA), colors.primaryContainer)
        assertEquals(Color(0xFFA78BFA), colors.primaryDim)
        assertEquals(Color(0xFF0A0A0C), colors.onPrimaryContainer)
        // Luna's black ground and moonlit words stay, whatever the accent.
        assertEquals(Color(0xFF000000), colors.background)
        assertEquals(Color(0xFFF7F2E8), colors.onSurface)
    }

    @Test
    fun moonlightRolesMatchAcrossTheWatchAndTile() {
        val colors = watchColors(null)
        assertEquals(Color.Black, colors.background)
        assertEquals(Color(0xFFF7F2E8), colors.onSurface)
        assertEquals(Color(0xFFB8B2A6), colors.onSurfaceVariant)
        assertEquals(colors.primaryContainer, Color(TILE_LIGHT))
        assertEquals(colors.onPrimaryContainer, Color(TILE_ON_LIGHT))
        assertEquals(Color(0xFFF5EAD3), colors.primaryContainer)
        assertEquals(Color(0xFFF8E9CB), colors.primary)
        assertEquals(Color(0xFFD6C39D), colors.primaryDim)
        assertEquals(Color(0xFF17130B), colors.onPrimaryContainer)
        // Panes are moonlight at a few percent on black: warm, and never more than a shade.
        for (pane in listOf(colors.surfaceContainer, colors.surfaceContainerHigh)) {
            assertEquals(1f, pane.alpha)
            assertTrue(pane.red in 0.05f..0.18f && pane.red >= pane.green && pane.green >= pane.blue, "$pane")
        }
        assertTrue(colors.surfaceContainerHigh.red > colors.surfaceContainer.red, "what is pressed stands out from its pane")
    }

    @Test
    fun tileRingIsTheAccentAtAQuarter() {
        assertEquals(0x40F5EAD3, softRing(0xFFF5EAD3.toInt()))
        assertEquals(0x40A78BFA, softRing(0xFFA78BFA.toInt()))
    }

    @Test
    fun agoSaysHowLongAgoTheWayAListDoes() {
        val now = 1_000_000_000_000L
        val seconds = now / 1000.0
        assertNull(ago(null, now))
        assertEquals(WatchLine.Res(R.string.wear_ago_now), ago(seconds - 30, now))
        assertEquals(WatchLine.Res(R.string.wear_ago_minutes, listOf(5L)), ago(seconds - 5 * 60, now))
        assertEquals(WatchLine.Res(R.string.wear_ago_hours, listOf(3L)), ago(seconds - 3 * 3600, now))
        assertEquals(WatchLine.Res(R.string.wear_ago_days, listOf(2L)), ago(seconds - 2 * 86_400, now))
        assertEquals(WatchLine.Res(R.string.wear_ago_weeks, listOf(3L)), ago(seconds - 21 * 86_400, now))
    }

    @Test
    fun theWatchVoiceReadsWordsNotMarkdown() {
        val reply = "**Saturday** looks `sunny`. See [the forecast](https://example.com/f) or https://example.com\n```\ncode\n```"
        assertEquals("Saturday looks sunny. See the forecast or", spokenText(reply))
    }

    @Test
    fun aReplyIsReadWithoutTheMarksThatStyleIt() {
        assertEquals(
            "What I changed\n\nIt keeps the last 14 snapshots, see the notes.",
            readText("## What I changed\n\nIt keeps the **last 14** snapshots, see [the notes](https://example.com/n)."),
        )
        // Code keeps its own characters, in a line and in a block, and names keep their underscores.
        assertEquals("Run ls **/*.kt in my_dir", readText("Run `ls **/*.kt` in my_dir"))
        assertEquals("Then:\nx = a ** b\n# done\n", readText("Then:\n```python\nx = a ** b\n# done\n```"))
        // A block cut between two pieces of a long reply leaves no fence behind.
        assertEquals("x = 1\n", readText("x = 1\n```"))
        assertEquals("2 * 3 ** 2 = 18", readText("2 * 3 ** 2 = 18"))
        assertEquals("", readText(""))
    }

    @Test
    fun theActivityLineFallsBackToThePhase() {
        assertEquals(WatchLine.Raw("Running a command"), activityLine(ReplyPhase.Working, "Running a command"))
        assertEquals(WatchLine.Res(R.string.wear_thinking), activityLine(ReplyPhase.Working, null))
        assertEquals(WatchLine.Res(R.string.wear_transcribing), activityLine(ReplyPhase.Transcribing, null))
        assertEquals(WatchLine.Res(R.string.wear_waiting_on_phone), activityLine(ReplyPhase.WaitingOnPhone, null))
        assertEquals(WatchLine.Res(R.string.wear_sending), activityLine(ReplyPhase.Sending, null))
    }

    @Test
    fun onlyTheEventsThePhoneActsOnAreToldApart() {
        assertEquals("session.delegation.created", eventType("""{"type":"session.delegation.created","delegation":{"id":"d1"}}"""))
        assertNull(eventType("not json"))
        assertNull(eventType("""["type"]"""))
    }

    @Test
    fun muteTellsTheVoiceModel() {
        assertEquals("""{"event_id":"m1","type":"session.input_audio.mute"}""", muteEvent("m1", true))
        assertEquals("""{"event_id":"m2","type":"session.input_audio.unmute"}""", muteEvent("m2", false))
    }

    @Test
    fun aCallSaysWhereItStands() {
        val live = WatchCallState("c1", CallStage.Live)
        assertEquals(WatchLine.Res(R.string.wear_call_live), callCaption(live))
        assertEquals(WatchMood.Listening, callMood(live))
        assertEquals(WatchLine.Res(R.string.wear_call_muted), callCaption(live.copy(muted = true)))
        assertEquals(WatchMood.Muted, callMood(live.copy(muted = true, speaking = true)))
        assertEquals(WatchLine.Res(R.string.wear_call_working, listOf("terminal")), callCaption(live.copy(thinking = true, working = "terminal")))
        assertEquals(WatchLine.Res(R.string.wear_call_thinking), callCaption(live.copy(thinking = true)))
        assertEquals(WatchMood.Working, callMood(live.copy(thinking = true)))
        assertEquals(WatchMood.Speaking, callMood(live.copy(speaking = true)))
        assertEquals(WatchLine.Res(R.string.wear_call_ended), callCaption(live.copy(stage = CallStage.Ended)))
        // How it ended, when it says, is shown as it came.
        assertEquals(WatchLine.Raw("dropped"), callCaption(live.copy(stage = CallStage.Ended, error = "dropped")))
        assertEquals(WatchMood.Failed, callMood(live.copy(stage = CallStage.Ended, error = "dropped")))
        assertEquals(WatchLine.Res(R.string.wear_call_connecting), callCaption(WatchCallState("c2", CallStage.Connecting)))
    }

    @Test
    fun theCallsOwnPageAlsoSaysWhoIsHeard() {
        val live = WatchCallState("c1", CallStage.Live)
        assertEquals(WatchLine.Res(R.string.wear_now_listening), callState(live))
        assertEquals(WatchLine.Res(R.string.wear_now_speaking), callState(live.copy(speaking = true)))
        // What matters more goes first: that nobody hears you, or that Hermes is at work.
        assertEquals(WatchLine.Res(R.string.wear_call_muted), callState(live.copy(muted = true, speaking = true)))
        assertEquals(WatchLine.Res(R.string.wear_call_thinking), callState(live.copy(thinking = true, speaking = true)))
        assertEquals(WatchLine.Res(R.string.wear_call_starting), callState(WatchCallState("c1", CallStage.Starting)))
    }

    @Test
    fun theLastWordsOfALongSpeechStartWithASentenceOrAWord() {
        assertEquals("Take the later one.", lastWords("  Take the later one. ", 40))
        // A sentence that begins in time starts the line, whole.
        assertEquals("The 9:10 gets you there for lunch.", lastWords("There are two trains that fit. The 9:10 gets you there for lunch.", 45))
        // Else a word does, and never half of one.
        assertEquals("…is quieter than the other one by far", lastWords("The first of the two trains is quieter than the other one by far", 40))
        // Without a space to cut at, a character is still never cut in two.
        val moons = "🌕".repeat(20)
        val end = lastWords(moons, 11)
        assertTrue(end.startsWith("…🌕") && !end[1].isLowSurrogate(), end)
        assertEquals(1 + 10, end.length)
    }

    @Test
    fun aRingSaysWhyNeverWhat() {
        assertEquals(R.string.wear_ring_agent, ringReason(approval = true, agent = true))
        assertEquals(R.string.wear_ring_approval, ringReason(approval = true))
        assertEquals(R.string.wear_ring_question, ringReason(approval = false))
    }

    @Test
    fun theTimeOnACallReadsAsOnACallScreen() {
        assertEquals("00:00", callTimer(0))
        assertEquals("00:03", callTimer(3_400))
        assertEquals("04:07", callTimer(247_000))
        assertEquals("1:02:03", callTimer(3_723_000))
    }

    @Test
    fun theClockHasAMoonBesideItOnlyWhileThePhoneIsNotThere() {
        assertNull(phoneMoon(PhoneState.Ready))
        assertNull(phoneMoon(PhoneState.Unknown))
        assertEquals(MoonState.Working, phoneMoon(PhoneState.Reconnecting))
        for (gone in listOf(PhoneState.NotConnected, PhoneState.NoLuna, PhoneState.SignedOut, PhoneState.Unreachable)) {
            assertEquals(MoonState.Gone, phoneMoon(gone))
            // Each has its reason to say, and none reads as connected.
            assertTrue(phoneProblem(gone) != null)
            assertEquals(WatchLine.Res(R.string.wear_phone_not_connected), phoneLabel(gone))
        }
        assertEquals(WatchLine.Res(R.string.wear_phone_connected), phoneLabel(PhoneState.Ready))
    }

    @Test
    fun aNameHasTheWorldItHasOnThePhone() {
        // FNV-1a of "a" is E40C292C; mixed as the phone mixes it, that is the ninth world, in the warmer of the lights.
        assertEquals(WatchWorld(R.drawable.world_io, Color(0xFFFFD2A0)), WatchWorld.of("a"))
        assertEquals(WatchWorld.of("research"), WatchWorld.of("research"))
        assertTrue(listOf("research", "garden", "ledger", "scribe", "ops").map { WatchWorld.of(it) }.distinct().size > 1)
    }
}
