package dev.hermeskotlin.core.replyviews5

import dev.hermeskotlin.core.chat.ToolActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tool output shapes as the gateway's tools write them (tools/web_tools.py, tools/builtin/files); invented data. */
class ToolBodies5Test {
    private val search = """
        {"success": true, "data": {"web": [
          {"title": "Temple guide", "url": "https://www.fixture.example/temples", "description": "Early mornings are quiet.", "position": 1},
          {"title": "Second", "url": "https://other.example/b", "description": "More", "position": 2},
          {"title": "Dup", "url": "https://www.fixture.example/temples", "description": "again", "position": 3},
          {"title": "Not web", "url": "ftp://x.example/f", "description": "", "position": 4}
        ]}}
    """.trimIndent()

    @Test
    fun webSearchBecomesSourcesWithItsQuery() {
        val body = ToolBodies5.parse("web_search", """{"query": "kyoto temples", "limit": 5}""", search)
        val sources = assertIs<ToolBody5.Sources>(body)
        assertEquals("kyoto temples", sources.query)
        assertEquals(listOf("https://www.fixture.example/temples", "https://other.example/b"), sources.results.map { it.url })
        assertEquals("fixture.example", sources.results[0].host)
        assertEquals("Early mornings are quiet.", sources.results[0].excerpt)
    }

    @Test
    fun aClippedSearchStillShowsWhatCameThrough() {
        val clipped = search.substring(0, search.indexOf("\"Dup\"") + 3) + "\n… (1200 more characters)"
        val sources = assertIs<ToolBody5.Sources>(ToolBodies5.parse("web_search", "kyoto", clipped))
        assertEquals(2, sources.results.size)
        assertEquals("kyoto", sources.query)
    }

    @Test
    fun webExtractBecomesPageCardsWithErrorsKept() {
        val out = """{"results": [
            {"url": "https://fixture.example/a", "title": "A page", "content": "# Heading\n\nSome   text [IMAGE: logo] here."},
            {"url": "https://fixture.example/b", "title": "", "content": "", "error": "Blocked: private"}
        ]}"""
        val pages = assertIs<ToolBody5.Pages>(ToolBodies5.parse("web_extract", null, out)).pages
        assertEquals("Heading \u00b7 Some text here.", pages[0].excerpt)
        assertEquals("Blocked: private", pages[1].error)
    }

    @Test
    fun readFileBecomesNumberedCode() {
        val out = "     5|fun main() {\n     6|    println(\"hi\")\n     7|}"
        val code = assertIs<ToolBody5.Code>(ToolBodies5.parse("read_file", """{"path": "/srv/app/Main.kt", "offset": 5}""", out))
        assertEquals("/srv/app/Main.kt", code.path)
        assertEquals(listOf(5, 6, 7), code.lines.map { it.first })
        assertEquals("    println(\"hi\")", code.lines[1].second)
        assertEquals(false, code.written)
    }

    @Test
    fun plainOutputOfReadFileIsNotCode() {
        assertNull(ToolBodies5.parse("read_file", "/x", "line one\nline two\nline three\nline four\nline five"))
    }

    @Test
    fun writeFileShowsWhatItWroteFromTheArguments() {
        val code = assertIs<ToolBody5.Code>(ToolBodies5.parse("write_file", """{"path": "/srv/a.py", "content": "a = 1\nb = 2"}""", """{"success": true}"""))
        assertTrue(code.written)
        assertEquals(listOf(1 to "a = 1", 2 to "b = 2"), code.lines)
        assertEquals("py", code.language)
    }

    @Test
    fun flatRecordsBecomeATable() {
        val out = """{"items": [{"name": "a", "size": 1, "ok": true}, {"name": "b", "size": 2, "extra": null}]}"""
        val rows = assertIs<ToolBody5.Rows>(ToolBodies5.parse("mcp_db_query", null, out))
        assertEquals(listOf("name", "size", "ok", "extra"), rows.headers)
        assertEquals(listOf("b", "2", "", ""), rows.rows[1])
    }

    @Test
    fun nestedRecordsAndFailuresHaveNoBody() {
        assertNull(ToolBodies5.parse("x", null, """[{"a": {"b": 1}, "c": {"d": 2}}, {"a": {"b": 3}, "c": {"d": 4}}]"""))
        assertNull(ToolBodies5.parse("web_search", "q", search, failed = true))
        assertNull(ToolBodies5.parse("terminal", "ls", "a\nb"))
    }

    @Test
    fun turnSourcesJoinEverySearchOnce() {
        val tools = listOf(
            ToolActivity("1", "web_search", input = "a", output = search, completed = true),
            ToolActivity("2", "web_search", input = "b", output = search, completed = true),
            ToolActivity("3", "web_search", input = "c", output = search, running = true),
        )
        assertEquals(2, ToolBodies5.turnSources(tools).size)
    }

    @Test
    fun garbageNeverThrows() {
        listOf("{", "[[[", "{\"data\":", "}{", "\"str\"", "").forEach { junk ->
            ToolBodies5.of(ToolActivity("j", "web_search", input = junk, output = junk))
            ToolBodies5.of(ToolActivity("j", "read_file", input = junk, output = junk))
        }
    }
}
