package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.chat.Attachment
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.chat.TodoItem
import dev.hermeskotlin.core.chat.TodoList
import dev.hermeskotlin.core.chat.TodoStatus
import dev.hermeskotlin.ui.resources.*
import kotlin.test.Test
import kotlin.test.assertEquals

/** The status line's choice of words; the words themselves are the catalogue's. */
class ChatStatusTest {

    private fun plan(vararg statuses: TodoStatus) =
        TodoList(statuses.mapIndexed { i, s -> TodoItem("$i", "Step $i", s) }, revision = 1)

    private fun status(state: ChatState, connected: Boolean = true, place: String? = "homelab") =
        chatStatusPick(state, connected, connectionLabel = "Reconnecting…", place = place)

    private val working = ChatStatusPick(Words.Of(Res.string.chat_status_working), StatusTone.Busy)

    @Test
    fun beingOfflineOutranksEverything() {
        val state = ChatState(running = true, inputRequests = listOf(InputRequest.Clarify("r1", emptyList())))

        assertEquals(ChatStatusPick(Words.Said("Reconnecting…"), StatusTone.Trouble), status(state, connected = false))
    }

    @Test
    fun openingThenAnAnswerThenWork() {
        val asking = ChatState(running = true, inputRequests = listOf(InputRequest.Clarify("r1", emptyList())))

        assertEquals(ChatStatusPick(Words.Of(Res.string.chat_screen_opening), StatusTone.Busy), status(asking.copy(attachment = Attachment.Attaching)))
        assertEquals(ChatStatusPick(Words.Of(Res.string.moon_chat_waiting), StatusTone.Waiting), status(asking))
        assertEquals(working, status(ChatState(running = true)))
    }

    @Test
    fun aLivePlanNamesTheStepInHand() {
        val state = ChatState(
            running = true,
            todos = plan(TodoStatus.Completed, TodoStatus.InProgress, TodoStatus.Pending, TodoStatus.Cancelled),
            todosLive = true,
        )

        // The cancelled step counts on neither side.
        assertEquals(ChatStatusPick(Words.Of(Res.string.moon_chat_working_step, listOf(2, 3)), StatusTone.Busy), status(state))
    }

    @Test
    fun aPlanWithNothingLeftIsJustWork() {
        val allDone = ChatState(running = true, todos = plan(TodoStatus.Completed, TodoStatus.Completed), todosLive = true)
        val allCancelled = ChatState(running = true, todos = plan(TodoStatus.Cancelled), todosLive = true)
        val empty = ChatState(running = true, todos = TodoList(emptyList(), revision = 2), todosLive = true)

        listOf(allDone, allCancelled, empty).forEach { assertEquals(working, status(it)) }
    }

    @Test
    fun aPlanFromAnEarlierTurnIsNotCounted() {
        val state = ChatState(running = true, todos = plan(TodoStatus.Completed, TodoStatus.InProgress), todosLive = false)

        assertEquals(working, status(state))
    }

    @Test
    fun idleSaysWhereHermesRuns() {
        assertEquals(ChatStatusPick(onHomelab, StatusTone.Ok), status(ChatState()))
        assertEquals(ChatStatusPick(Words.Said("Hermes"), StatusTone.Ok), status(ChatState(), place = null))
    }

    @Test
    fun theGreetingNamesThePlaceTheProfileAndTheProject() {
        val work = Words.Of(Res.string.moon_chat_profile, listOf("work"))
        val project = Words.Of(Res.string.moon_chat_in_project, listOf("Website"))
        assertEquals(listOf(onHomelab, work, project), greetingPlace("homelab", "work", project))
        // The usual profile isn't worth a word, nor a project where there are none to be in.
        assertEquals(listOf<Words>(onHomelab), greetingPlace("homelab", null, null))
        assertEquals(listOf(Words.Said("Hermes"), work), greetingPlace(null, "work", null))
    }

    @Test
    fun theHeadSaysTheModelUntilThereIsSomethingToSayInstead() {
        val model = BarStatus("Opus 5.5", StatusTone.Neutral)
        val waiting = BarStatus("Waiting for you", StatusTone.Waiting)
        assertEquals(model, barSubtitle(BarStatus("On homelab", StatusTone.Ok), "Opus 5.5"))
        assertEquals(model, barSubtitle(null, "Opus 5.5"))
        assertEquals(waiting, barSubtitle(waiting, "Opus 5.5"))
        // A status with nothing in it leaves the line to the model, and with no model there is no line.
        assertEquals(model, barSubtitle(BarStatus(" ", StatusTone.Trouble), "Opus 5.5"))
        assertEquals(null, barSubtitle(null, null))
    }

    private val onHomelab = Words.Of(Res.string.moon_chat_place, listOf("homelab"))
}
