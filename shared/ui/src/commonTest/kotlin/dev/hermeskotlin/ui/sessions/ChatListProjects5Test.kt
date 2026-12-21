package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects.ProjectIndex
import dev.hermeskotlin.core.sessions.SessionSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

    // ---- readable titles (B4-9)

    private fun chat(title: String?, preview: String?) = SessionSummary("s", title = title, preview = preview)

    @Test
    fun aRawLinkBecomesTheQuestionAskedWithIt() {
        val s = chat(null, "https://docs.fixture.example/guide/getting-started\nhow do I set this up on a phone?")
        assertEquals("How do I set this up on a phone?", readableChatTitle5(s))
    }

    @Test
    fun aRawLinkAloneBecomesItsSiteAndPage() {
        assertEquals("Docs · Guide / Getting started", readableChatTitle5(chat(null, "https://docs.fixture.example/guide/getting-started")))
        assertEquals("GitHub · luna (PR #12)", readableChatTitle5(chat(null, "https://github.com/someone/luna/pull/12")))
        assertEquals("Web · fixture.example", readableChatTitle5(chat(null, "https://www.fixture.example/")))
    }

    @Test
    fun cameraAndMessengerFilesBecomeTheirKindAndDate() {
        assertEquals("Photo · 2026-12-20", readableChatTitle5(chat("IMG-20261220-WA0014.jpg", "IMG-20261220-WA0014.jpg")))
        assertEquals("Voice recording · 2026-11-02", readableChatTitle5(chat(null, "PTT-20261102-WA0003.opus")))
        assertEquals("Screenshot · 2026-12-01", readableChatTitle5(chat(null, "Screenshot_20261201_101500.png")))
    }

    @Test
    fun aPersonsFileNameKeepsItsWords() {
        assertEquals("Lease agreement (PDF)", readableChatTitle5(chat(null, "lease_agreement.pdf")))
    }

    @Test
    fun aPlaceholderTakesThePromptsWords() {
        assertEquals("Plan the orchard layout", readableChatTitle5(chat("New chat", "plan the orchard layout")))
        assertEquals("What changed since yesterday?", readableChatTitle5(chat("v", "v\nWhat changed since yesterday? Also the logs.")))
    }

    @Test
    fun aTitleOfItsOwnIsNeverTouched() {
        // Renamed by the user (or titled by the gateway): not the first prompt, not a placeholder.
        assertNull(readableChatTitle5(chat("IMG-20261220-WA0014.jpg", "look at this photo")))
        assertNull(readableChatTitle5(chat("https://fixture.example/x", "something else")))
        assertNull(readableChatTitle5(chat("Garden plans", "https://fixture.example/garden")))
        // A clear first prompt shown as the name stays as it is.
        assertNull(readableChatTitle5(chat(null, "Why does the build fail on Linux?")))
        assertNull(readableChatTitle5(chat(null, null)))
    }
}
