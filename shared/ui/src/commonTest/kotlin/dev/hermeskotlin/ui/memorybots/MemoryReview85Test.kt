package dev.hermeskotlin.ui.memorybots

import dev.hermeskotlin.core.memorybots.DocKind
import dev.hermeskotlin.core.memorybots.DocRef
import dev.hermeskotlin.core.memorybots.DocumentVersions
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MemoryReview85Test {
    private val skill = DocRef("https://example.test", "work", DocKind.Skill, "notes")
    private val history = DocumentVersions(InMemoryKeyValueStore()) { 10L }
    private val writes = mutableListOf<String>()

    private fun flow(read: suspend () -> String?) = DocSaveFlow({ skill }, history, read) { writes += it; null }

    @Test
    fun failedReadKeepsTheDraftAndRetryMustStillDetectChanges() = runTest {
        var attempt = 0
        val flow = flow {
            when (++attempt) {
                1 -> null
                2 -> error("unavailable")
                else -> "another edit"
            }
        }
        assertTrue(flow.request("initial", "draft"))
        repeat(2) {
            assertFalse(flow.confirm())
            assertFalse(flow.busy)
            assertEquals("draft", flow.review?.draft)
            assertTrue(writes.isEmpty())
            assertTrue(history.list(skill).isEmpty())
        }
        assertFalse(flow.confirm())
        assertEquals("another edit", flow.review?.base)
        assertTrue(flow.review!!.conflict)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun repeatedConfirmationCannotReplaceTheReviewOrWriteTwice() = runTest {
        val gate = CompletableDeferred<Unit>()
        var reads = 0
        val flow = flow { if (++reads == 1) gate.await(); "initial" }
        flow.request("initial", "draft")
        val saving = async(start = CoroutineStart.UNDISPATCHED) { flow.confirm() }
        try {
            assertFalse(flow.confirm())
            assertFalse(flow.request("initial", "other"))
            flow.cancel()
            assertEquals("draft", flow.review?.draft)
        } finally {
            gate.complete(Unit)
        }
        assertTrue(saving.await())
        assertEquals(1, reads)
        assertEquals(listOf("draft"), writes)
        assertFalse(flow.confirm())
    }

    @Test
    fun scopeChangeDuringCheckNeverSendsOrKeepsTheDraftForAnotherProfile() = runTest {
        var owner = skill
        val flow = DocSaveFlow({ owner }, history, {
            owner = skill.copy(profile = "other")
            "initial"
        }) { writes += it; null }
        flow.request("initial", "mine")
        assertFalse(flow.confirm())
        assertTrue(writes.isEmpty())
        assertTrue(history.list(skill).isEmpty())
        assertTrue(history.list(owner).isEmpty())
    }

    @Test
    fun failedWritesAreNotVersionsAndRetryDoesNotRewriteAnAlreadyAppliedEdit() = runTest {
        val failed = DocSaveFlow({ skill }, history, { "initial" }) { "pinned" }
        failed.request("initial", "mine")
        assertFalse(failed.confirm())
        assertEquals("pinned", failed.error)
        assertTrue(history.list(skill).isEmpty())
        val retry = flow { "mine" }
        retry.request("initial", "mine")
        assertTrue(retry.confirm())
        assertTrue(writes.isEmpty())
        assertTrue(history.list(skill).isEmpty())
    }

    @Test
    fun markdownHardBreaksOnTheGatewayAreChangesNotTrimmableWhitespace() = runTest {
        val flow = flow { "text  " }
        flow.request("text", "mine")
        assertFalse(flow.confirm())
        assertEquals("text  ", flow.review?.base)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun combinesOnlyDisjointChangesForAnotherReviewAndChecksAgain() = runTest {
        var remote = "A\nB\nremote"
        val flow = flow { remote }
        flow.request("A\nB\nC", "local\nB\nC")
        val first = assertNotNull(flow.review)
        assertFalse(flow.confirm(first))
        assertFalse(flow.confirm(first), "a stale tap must not approve the new diff")
        val conflict = assertNotNull(flow.review)
        assertTrue(flow.merge(conflict))
        assertEquals("local\nB\nremote", flow.review?.draft)
        assertEquals(remote, flow.review?.base)
        assertFalse(flow.review!!.conflict)
        assertTrue(writes.isEmpty())
        remote = "A\nB\nnewer"
        assertFalse(flow.confirm())
        assertTrue(flow.merge(flow.review!!))
        assertTrue(flow.confirm())
        assertEquals(listOf("local\nB\nnewer"), writes)
        assertEquals(remote, history.list(skill).single().text)
    }

    @Test
    fun overlapsAreNotSilentlyResolvedAndCommonEditsAreNotDuplicated() {
        assertNull(combineDocEdits("a\nb", "left\nb", "right\nb"))
        assertNull(combineDocEdits("a\nb", "a\nx\nb", "a\ny\nb"))
        assertNull(combineDocEdits("a\nb\nc", "a\nc", "a\nx\nc"))
        assertEquals("a\nx\nb\nnew\nc", combineDocEdits("a\nb\nc", "a\nx\nb\nc", "a\nb\nnew\nc"))
        assertEquals("A\nb\nx\nd\nE\n", combineDocEdits("a\nb\nc\nd\ne\n", "A\nb\nx\nd\ne\n", "a\nb\nx\nd\nE\n"))
        assertEquals("b\r\nc\r\nd", combineDocEdits("a\r\nb\r\nc", "b\r\nc", "a\r\nb\r\nc\r\nd"))
    }
}
