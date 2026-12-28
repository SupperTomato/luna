package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.config.ConfigControl
import dev.hermeskotlin.core.config.ConfigEntry
import dev.hermeskotlin.core.config.ConfigField
import dev.hermeskotlin.core.config.ConfigSchema
import dev.hermeskotlin.core.config.configPatch
import dev.hermeskotlin.core.config.with
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConfigChangesTest {
    private fun setting(value: JsonElement?, control: ConfigControl = ConfigControl.Text, key: String = "tts.piper.voice") =
        ConfigEntry(key, "Voice", null, value, control)

    @Test
    fun aSettingIsChangedOnceItReadsOtherwise() {
        assertTrue(setting(JsonPrimitive("b")).readsUnlike(setting(JsonPrimitive("a"))))
        assertTrue(setting(JsonPrimitive("b")).readsUnlike(setting(null)))
        assertTrue(setting(JsonArray(emptyList()), ConfigControl.Lines).readsUnlike(setting(JsonArray(listOf(JsonPrimitive("web"))), ConfigControl.Lines)))
        // "Not set" three times over, and one number written twice.
        assertFalse(setting(JsonPrimitive("")).readsUnlike(setting(null)))
        assertFalse(setting(JsonNull).readsUnlike(setting(JsonPrimitive(""))))
        assertFalse(setting(JsonPrimitive(30), ConfigControl.Number).readsUnlike(setting(JsonPrimitive(30.0), ConfigControl.Number)))
        // A switch nobody has set is off.
        assertFalse(setting(JsonPrimitive(false), ConfigControl.Toggle).readsUnlike(setting(null, ConfigControl.Toggle)))
        assertTrue(setting(JsonPrimitive(true), ConfigControl.Toggle).readsUnlike(setting(null, ConfigControl.Toggle)))
    }

    @Test
    fun itKnowsWhatASettingWasBeforeItsFirstChange() {
        val changes = ConfigChanges()
        val first = setting(JsonPrimitive("a"))
        assertNull(changes.was(first))
        changes.note(first)
        // Noted, but the change was refused or taken back.
        assertNull(changes.was(first))
        val second = setting(JsonPrimitive("b"))
        changes.note(second)
        assertEquals(JsonPrimitive("a"), changes.was(second)?.value)
        assertEquals(JsonPrimitive("a"), changes.was(setting(JsonPrimitive("c")))?.value)
        assertNull(changes.was(setting(JsonPrimitive("z"), key = "tts.edge.voice")))
    }

    @Test
    fun onlyWhatWasChangedHereCounts() {
        val schema = ConfigSchema(mapOf("agent.max_turns" to ConfigField(type = "number"), "timezone" to ConfigField(type = "string")))
        val changes = ConfigChanges()
        changes.note(setting(JsonPrimitive(60), ConfigControl.Number, key = "agent.max_turns"))
        val before = configPatch("agent.max_turns", JsonPrimitive(60))
        assertEquals(setOf("agent.max_turns"), changes.changed(schema, before.with("agent.max_turns", JsonPrimitive(90))))
        assertEquals(emptySet(), changes.changed(schema, before))
        // The gateway settled this one by itself.
        assertEquals(emptySet(), changes.changed(schema, before.with("timezone", JsonPrimitive("Europe/Berlin"))))
    }

    @Test
    fun aLineInAnothersPlaceIsOneChange() {
        val file = "voice:\n  speed: 1.0\n  enabled: true\nstt:\n  enabled: true\n"
        assertEquals(0, changedLines(file, file))
        assertEquals(1, changedLines(file, file.replace("1.0", "1.2")))
        assertEquals(1, changedLines(file, file.replace("  speed: 1.0\n", "")))
        assertEquals(1, changedLines(file, file.replace("stt:\n", "stt:\n  provider: local\n")))
        // One near the top and one near the end, with what stands between them left alone.
        assertEquals(2, changedLines(file, file.replace("1.0", "1.2").replace("stt:\n", "stt:\n  provider: local\n")))
        // Two lines that look like those around them.
        assertEquals(2, changedLines(file, file.replace("stt:\n", "tts:\n  enabled: true\nstt:\n")))
        // Only the ends of the lines.
        assertEquals(1, changedLines(file, file.replace("\n", "\r\n")))
        assertEquals(5, changedLines(file, ""))
    }

    @Test
    fun aCategoryNamesItsPanesByWhatTheirSettingsShare() {
        assertNull(groupName("", "general"))
        assertNull(groupName("auxiliary", "auxiliary"))
        assertEquals("Vision", groupName("auxiliary.vision", "auxiliary"))
        assertEquals("Agent", groupName("agent", "general"))
        assertEquals("Agent, Tool output", groupName("agent.tool_output", "general"))

        fun at(key: String) = setting(JsonPrimitive("x"), key = key)
        val entries = listOf(at("auxiliary.vision.model"), at("auxiliary.enabled"), at("auxiliary.vision.timeout"), at("auxiliary"))
        val groups = namedGroups(entries, "auxiliary")
        // Those the page's own title names already come first, whether they stand at the top of the file or a step in.
        assertEquals(listOf(null, "Vision"), groups.map { it.first })
        assertEquals(listOf("auxiliary.enabled", "auxiliary"), groups.first().second.map { it.key })
        assertEquals(entries, namedGroups(entries, null).single().second)
        assertEquals(emptyList(), namedGroups(emptyList(), null))
    }
}
