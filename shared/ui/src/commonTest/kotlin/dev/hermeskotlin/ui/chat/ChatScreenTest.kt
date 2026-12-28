package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.network.GatewayFailure
import dev.hermeskotlin.ui.inbox.words
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.DictationState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The small decisions [ChatScreen] makes: what the dictate button says, how the list follows, the link line. */
class ChatScreenTest {

    @Test
    fun theDictateLabelFollowsTheDictation() {
        assertEquals(Res.string.chat_dictate, dictateLabel(DictationState()))
        assertEquals(Res.string.chat_finish_dictating, dictateLabel(DictationState(recording = true)))
        assertEquals(Res.string.chat_transcribing, dictateLabel(DictationState(transcribing = true)))
        // An error leaves it ready to try again.
        assertEquals(Res.string.chat_dictate, dictateLabel(DictationState(error = "Didn't catch anything.")))
    }

    @Test
    fun aPinnedListFollowsTheEndWhenItMovesOutOfView() {
        assertEquals(FollowStep.ScrollToEnd, followStep(pinned = true, hiddenBelow = 69, readerScrolling = false))
        assertEquals(FollowStep.None, followStep(pinned = true, hiddenBelow = 0, readerScrolling = false))
    }

    @Test
    fun aReplyGrowingBelowTheReaderDoesNotMoveThem() {
        assertEquals(FollowStep.None, followStep(pinned = false, hiddenBelow = 4000, readerScrolling = false))
    }

    @Test
    fun scrollingAwayUnpinsAndScrollingBackToTheEndPins() {
        assertEquals(FollowStep.Unpin, followStep(pinned = true, hiddenBelow = 300, readerScrolling = true))
        assertEquals(FollowStep.Pin, followStep(pinned = false, hiddenBelow = 0, readerScrolling = true))
    }

    @Test
    fun theListNeverPullsAgainstTheReaderWhileTheyScroll() {
        assertEquals(FollowStep.None, followStep(pinned = true, hiddenBelow = 0, readerScrolling = true))
        assertEquals(FollowStep.None, followStep(pinned = false, hiddenBelow = 300, readerScrolling = true))
    }

    @Test
    fun theLinkLineSaysWhyTheChatIsOffline() {
        val notFound = GatewayFailure.Unreachable(GatewayFailure.Unreachable.Kind.HostNotFound)
        val lost = ConnectionState.Reconnecting(3, 0, "Can't reach gateway: Unable to resolve host", notFound)
        assertEquals(words(Res.string.app_failure_host_not_found, HOST), linkStatus(lost, HOST))
        // An error with nothing more to say is just reconnecting.
        assertEquals(words(Res.string.chat_link_reconnecting), linkStatus(ConnectionState.Reconnecting(1, 0, "Connection lost"), HOST))
        // A retry under way still says why the one before it failed, else reconnecting.
        assertEquals(words(Res.string.app_failure_host_not_found, HOST), linkStatus(ConnectionState.Connecting(2), HOST, notFound))
        assertEquals(words(Res.string.chat_link_reconnecting), linkStatus(ConnectionState.Connecting(2), HOST))
    }

    @Test
    fun theTitleLineTellsTheWaysTheLinkIsDown() {
        assertEquals(Res.string.chat_link_connecting_again, connectionLabelKey(ConnectionState.Connecting(1)))
        assertEquals(Res.string.chat_link_signed_out, connectionLabelKey(ConnectionState.SessionExpired))
        assertEquals(Res.string.chat_link_none, connectionLabelKey(ConnectionState.Failed("4403")))
    }

    @Test
    fun aTrimNeverLeavesANegativeHeight() {
        assertEquals(40, trimmedHeight(height = 44, top = 4))
        // Something shorter than its trim keeps no height; laid out below nothing it would crash.
        assertEquals(0, trimmedHeight(height = 2, top = 4))
    }

    @Test
    fun theFirstConnectAndAnUpOrFailedLinkSayNothing() {
        assertNull(linkStatus(ConnectionState.Connecting(1), HOST))
        assertNull(linkStatus(ConnectionState.Idle, HOST))
        assertNull(linkStatus(ConnectionState.SessionExpired, HOST))
        assertNull(linkStatus(ConnectionState.Failed("4403", GatewayFailure.Forbidden), HOST))
    }

    private companion object {
        const val HOST = "home.example.ts.net"
    }
}
