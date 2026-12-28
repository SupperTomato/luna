package dev.hermeskotlin.core.memorybots

import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MemoryVersions85Test {
    private val store = InMemoryKeyValueStore()
    private val versions = DocumentVersions(store) { 1L }
    private val old = DocRef("https://example.test", "work", DocKind.Memory, "memory:profile:1:aaa", "Tea")
    private val next = old.copy(path = "memory:profile:1:bbb", label = "Green tea")
    private val newest = old.copy(path = "memory:profile:1:ccc", label = "Black tea")

    @Test
    fun historyFollowsTheSavedMemoryThroughFingerprintChangesButNotAReusedSlot() = runTest {
        versions.capture(old, "Tea", replacement = "Green tea")
        val reopened = DocumentVersions(store)
        assertEquals("Tea", reopened.list(next, "Green tea").single().text)
        assertTrue(reopened.list(newest, "Unrelated entry").isEmpty())
        assertTrue(reopened.list(next.copy(gateway = "https://other.test"), "Green tea").isEmpty())
        assertTrue(reopened.list(next.copy(profile = "other"), "Green tea").isEmpty())
        assertTrue(reopened.list(next.copy(path = "memory:memory:1:bbb"), "Green tea").isEmpty())
        assertTrue(reopened.list(next.copy(path = "memory:profile:2:bbb"), "Green tea").isEmpty())
        reopened.capture(next, "Green tea", replacement = "Black tea")
        assertEquals(listOf("Green tea", "Tea"), reopened.list(newest, "Black tea").map { it.text })
        reopened.clear(newest, "Unrelated entry")
        assertEquals(2, reopened.list(newest, "Black tea").size)
        reopened.clear(newest, "Black tea")
        assertTrue(versions.list(newest, "Black tea").isEmpty())
    }

    @Test
    fun partialSkillSnapshotsCannotBeMistakenForCompleteVersions() = runTest {
        val skill = old.copy(kind = DocKind.Skill, path = "notes")
        val text = "a".repeat(DocumentVersions.MAX_CHARS)
        versions.capture(skill, text + "more")
        val partial = versions.list(skill).single()
        assertTrue(partial.truncated)
        assertEquals(text, partial.text)
        versions.capture(skill, text)
        val kept = versions.list(skill)
        assertEquals(2, kept.size)
        assertFalse(kept.first().truncated)
        assertTrue(kept.last().truncated)
    }

    @Test
    fun pinAndOriginBelongToTheSelectedFileEvenWhenEntriesMatch() {
        val status = MemoryGuardStatus(
            pins = listOf(MemoryPin("a", "Tea", "memory"), MemoryPin("b", "Tea", "user")),
            provenance = listOf(MemoryProvenance("Tea", "memory", at = 2.0), MemoryProvenance("Tea", "user", at = 1.0)),
        )
        assertEquals("b", status.pinFor("Tea", "user")?.id)
        assertEquals("user", status.provenanceFor("Tea", "user")?.target)
    }

    @Test
    fun profileFileAndLegacyNamesAreNotConfusedWithMemory() {
        fun node(id: String, source: String?) = dev.hermeskotlin.core.journey.JourneyNode(id, "Tea", "memory", memorySource = source)
        assertEquals("USER.md", node("memory:profile:1:aaa", "profile").memoryFile)
        assertEquals("USER.md", node("memory:profile:1", null).memoryFile)
        assertEquals("USER.md", node("memory:USER.md:0", "memories/USER.md").memoryFile)
        assertEquals("MEMORY.md", node("memory:memory:0", "memory").memoryFile)
    }
}
