package dev.hermeskotlin.core.uicards4

import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.random.Random
import kotlin.test.*

class UiCardProgram5Test {
    private fun parse(json: String) = assertNotNull(UiFenceCards.parseOrNull(json))

    private val live = """{"type":"card","title":"Pancakes","state":{"servings":2,"unit":"g"},
        "code":"function derive(s) { return {flour: s.servings * 60} }",
        "children":[{"type":"stepper","label":"Servings","min":1,"max":12,"value":2,"bind":{"value":"servings"}},
        {"type":"metric","label":"Flour","value":"120 g","bind":{"value":"flour + ' g'"}}]}"""

    @Test
    fun aCardWithoutStateOrCodeHasNoProgram() {
        assertNull(UiCardProgram5.of(parse("""{"type":"card","title":"T","children":[{"type":"text","text":"hi"}]}""")))
    }

    @Test
    fun aLiveCardKeepsItsTreeItsStartAndAStableKey() {
        val a = assertNotNull(UiCardProgram5.of(parse(live)))
        val b = assertNotNull(UiCardProgram5.of(parse(live)))
        assertEquals(a.key, b.key)
        assertEquals("Pancakes", a.title)
        assertEquals(JsonPrimitive(2), a.start["servings"])
        val first = (a.card["children"] as JsonArray)[0].jsonObject
        assertEquals("stepper", first["type"]?.jsonPrimitive?.content)
        assertEquals("servings", first["bind"]?.jsonObject?.get("value")?.jsonPrimitive?.content)
        assertNotEquals(a.key, assertNotNull(UiCardProgram5.of(parse(live.replace("Pancakes", "Waffles")))).key)
    }

    @Test
    fun answersAreCheckedLikeAnyCard() {
        val ok = assertNotNull(UiCardProgram5.answer(
            """{"id":1,"card":{"type":"card","children":[{"type":"metric","label":"Flour","value":"240 g"}]},"state":{"servings":4},"errors":[]}""",
        ))
        assertEquals("240 g", ok.card?.children?.first()?.string("value"))
        assertEquals(JsonPrimitive(4), ok.state?.get("servings"))
        assertFalse(ok.timedOut)
        assertEquals(true, UiCardProgram5.answer("""{"id":2,"timeout":true}""")?.timedOut)
        val bad = assertNotNull(UiCardProgram5.answer("""{"card":{"type":"nothing"},"state":{},"errors":["derive: x"]}"""))
        assertNull(bad.card)
        assertEquals(listOf("derive: x"), bad.errors)
        assertNull(UiCardProgram5.answer("not json"))
        assertNull(UiCardProgram5.answer(null))
        assertNull(UiCardProgram5.answer("{" + "\"a\":1,".repeat(UiCardProgram5.MAX_ANSWER / 6) + "\"b\":2}"))
    }

    @Test
    fun theAgentHearsOnlyWhatChanged() {
        val start = buildJsonObject { put("servings", 2); put("unit", "g") }
        assertNull(UiCardProgram5.changes("Pancakes", start, start))
        val now = buildJsonObject { put("servings", 6); put("unit", "g"); put("extra", 1) }
        assertEquals("Pancakes: servings=6", UiCardProgram5.changes("Pancakes", start, now))
        val list = buildJsonObject { put("servings", 2); put("unit", "oz") }
        assertEquals("unit=oz", UiCardProgram5.changes(null, start, list))
    }

    @Test
    fun changesGoWithTheNextPromptOnce() {
        val chat = "fixture-chat-" + Random.nextInt(1_000_000)
        assertNull(CardState5Notes.note(chat))
        CardState5Notes.changed(chat, "c1", "Pancakes: servings=6")
        val note = assertNotNull(CardState5Notes.note(chat))
        assertEquals("$CARD_STATE5_TAG Pancakes: servings=6", note)
        assertNull(CardState5Notes.note("$chat-other"))
        val sent = cardState5Outgoing(note, "What now?")
        assertEquals("What now?\n\n$note", sent)
        assertEquals("What now?", cardState5Shown(sent))
        assertNull(cardState5Shown("What now?"))
        assertEquals("", cardState5Outgoing(note, ""))
        CardState5Notes.told(chat, note)
        assertNull(CardState5Notes.note(chat))
        CardState5Notes.changed(chat, "c1", "Pancakes: servings=3")
        CardState5Notes.changed(chat, "c1", null)
        assertNull(CardState5Notes.note(chat))
    }

    @Test
    fun valuesAreKeptPerChatAndCard() = runTest {
        val store = CardState5Store(InMemoryKeyValueStore())
        val state = buildJsonObject { put("servings", 5) }
        store.save("chat-a", "c1", state)
        assertEquals(state, store.saved("chat-a", "c1"))
        assertNull(store.saved("chat-b", "c1"))
        assertNull(store.saved("chat-a", "c2"))
    }
}
