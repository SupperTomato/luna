package dev.hermeskotlin.ui.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MediaByteCacheTest {
    @Test
    fun budgetIncludesSourceStringsAndOversizeImagesBypassIt() {
        val cache = MediaByteCache<String>(budget = 20) { it }
        val small = ByteArray(6)
        cache.put("a", small)
        cache.put("b", ByteArray(10))
        assertSame(small, cache["a"])
        cache.put("c", ByteArray(21))
        cache.put("data:123456789", ByteArray(1))
        assertEquals(setOf("a", "b"), cache.keys)
        cache.put("b", ByteArray(11))
        assertNull(cache["a"])
        assertEquals(11, cache["b"]?.size)
        cache.clear()
        assertTrue(cache.keys.isEmpty())
    }

    @Test
    fun versionMarkersOutliveEvictedBytesButNotTheirOwner() {
        val cache = MediaByteCache<String>(budget = 34, keepRevision = { it.startsWith("v") }) { it }
        cache.put("v1", ByteArray(18))
        cache.put("v2", ByteArray(22))
        assertTrue("v1" in cache.keys)
        assertNull(cache["v1"])
        assertEquals(22, cache["v2"]?.size)
        cache.put("v3", ByteArray(33))
        assertTrue("v3" in cache.keys)
        assertNull(cache["v3"])
        assertEquals(22, cache["v2"]?.size)
        val next = cache.retaining { false }
        assertTrue(next.keys.isEmpty())
        assertTrue("v3" in cache.keys)
    }
}
