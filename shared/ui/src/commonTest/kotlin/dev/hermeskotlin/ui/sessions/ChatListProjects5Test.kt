package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects.ProjectIndex
import dev.hermeskotlin.core.sessions.SessionSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class ChatListProjects5Test {
    private val orchard = Project("p-orchard", "Orchard", "/srv/orchard", 2, sessionIds = setOf("a", "c"))
    private val shed = Project("p-shed", "Shed", "/srv/shed", 1, sessionIds = setOf("b"))
    private val home = Project("__no_project__", "Home", null, 1, isNoProject = true, sessionIds = setOf("d"))
    private val index = ProjectIndex(listOf(orchard, shed, home))

    @Test
    fun chatsGroupUnderTheirProjectsBusiestFirstAndNoProjectLast() {
        val chats = listOf("d", "b", "a", "e", "c").map { SessionSummary(it) }
        val sections = chatProjectSections5(chats, index)
        assertEquals(listOf("Shed", "Orchard", null), sections.map { it.project?.label })
        assertEquals(listOf(listOf("b"), listOf("a", "c"), listOf("d", "e")), sections.map { s -> s.chats.map { it.id } })
    }

    @Test
    fun aCompressedChatFindsItsProjectByItsLineage() {
        val chats = listOf(SessionSummary("a2", lineageIds = listOf("a", "a2")))
        assertEquals(listOf("Orchard"), chatProjectSections5(chats, index).map { it.project?.label })
    }

    @Test
    fun noChatsNoSections() {
        assertEquals(emptyList(), chatProjectSections5(emptyList(), index))
    }

}
