package dev.hermeskotlin.ui.chat

import android.app.SearchManager
import android.content.Intent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Web search goes out as the system's own search intent, carrying the selection as its query (upstream #737). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SelectionWebSearchTest {

    @Test
    fun theSearchCarriesTheSelectionAsItsQuery() {
        val intent = webSearchIntent("santiago calatrava")

        assertEquals(Intent.ACTION_WEB_SEARCH, intent.action)
        assertEquals("santiago calatrava", intent.getStringExtra(SearchManager.QUERY))
    }

    @Test
    fun theFallbackOpensAWebSearchUrl() {
        val intent = webSearchUrlIntent("a & b")

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://www.google.com/search?q=a%20%26%20b", intent.dataString)
    }
}
