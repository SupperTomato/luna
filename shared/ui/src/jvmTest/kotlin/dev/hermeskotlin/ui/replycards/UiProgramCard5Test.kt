package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.uicards4.UiCardProgram5
import dev.hermeskotlin.core.uicards4.UiFenceCards
import dev.hermeskotlin.designsystem.*
import kotlinx.serialization.json.*
import java.util.Collections
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class UiProgramCard5Test {
    /** Stands in for the sandbox: answers as card-program5.js would for [card]'s program. */
    private class FakeRuntime(private val answers: Boolean = true) : CardRuntime5 {
        val events: MutableList<Pair<String, JsonElement?>> = Collections.synchronizedList(mutableListOf())
        @Volatile var servings = 2
        @Volatile var tab = "Metric"

        override suspend fun load(card: JsonObject, saved: JsonObject?): String = answer()

        override suspend fun event(path: String, value: JsonElement?): String? {
            events += path to value
            if (!answers) return null
            val given = value as? JsonPrimitive
            when (path) {
                "root/0" -> given?.doubleOrNull?.let { servings = it.toInt() }
                "root/1" -> given?.contentOrNull?.let { tab = it }
            }
            return answer()
        }

        fun answer(): String = """{"id":1,"card":${card(servings, tab)},"state":{"servings":$servings},"errors":[]}"""
    }

    @Composable
    private fun Card(runtime: CardRuntime5?) {
        val source = assertNotNull(UiFenceCards.parseOrNull(card(2, "Metric")))
        val program = assertNotNull(UiCardProgram5.of(source))
        hermesTheme(AccentPalette.Moonlight)(MoonlightNight) {
            if (runtime == null) UiProgramCard5(source, program)
            else CompositionLocalProvider(LocalCardRuntime5 provides runtime) { UiProgramCard5(source, program) }
        }
    }

    private fun ComposeUiTest.waitForText(text: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun aStepperAndTabsRecomputeTheCardInPlace() = runDesktopComposeUiTest(width = 360, height = 640) {
        val runtime = FakeRuntime()
        setContent { Card(runtime) }
        waitForText("120 g")
        onNodeWithContentDescription("Servings +").performClick()
        waitForText("180 g")
        assertEquals("root/0" to JsonPrimitive(3.0), runtime.events.first())
        onNodeWithText("Imperial").performClick()
        waitForText("6 oz")
        assertEquals("root/1" to JsonPrimitive("Imperial"), runtime.events.last())
    }

    @Test
    fun aProgramThatStopsKeepsTheLastDrawingAndSaysSo() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { Card(FakeRuntime(answers = false)) }
        waitForText("120 g")
        onNodeWithContentDescription("Servings +").performClick()
        waitForText("program stopped")
        onNodeWithText("120 g", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun withoutASandboxTheCardIsDrawnAsWritten() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { Card(null) }
        waitForText("120 g")
        assertTrue(onAllNodesWithContentDescription("Servings +").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun screenshots() {
        for ((mode, dark) in listOf("night" to true, "dawn" to false)) {
            for ((width, height) in listOf(360 to 300, 340 to 350)) {
                val file = dev.hermeskotlin.ui.magpie.magpieLunaSnapshot("chat5-livecard-$mode-$width", widthDp = width, heightDp = height, dark = dark) {
                    val source = assertNotNull(UiFenceCards.parseOrNull(card(4, "Metric")))
                    val program = assertNotNull(UiCardProgram5.of(source))
                    val runtime = FakeRuntime().apply { servings = 4 }
                    CompositionLocalProvider(LocalCardRuntime5 provides runtime) {
                        Box(Modifier.padding(12.dp)) { UiProgramCard5(source, program) }
                    }
                }
                assertTrue(file.length() > 1000, file.path)
            }
        }
    }

    private companion object {
        fun card(servings: Int, tab: String): String {
            val grams = servings * 60
            val ounces = Math.round(grams / 28.35)
            return """{"type":"card","title":"Pancakes","state":{"servings":$servings},
              "code":"function derive(s) { return {flour: s.servings * 60} }",
              "children":[
                {"type":"stepper","label":"Servings","min":1,"max":12,"value":$servings,"bind":{"value":"servings"}},
                {"type":"tabs","value":"$tab","bind":{"value":"unit"},"children":[
                  {"type":"stack","title":"Metric","children":[{"type":"metric","label":"Flour","value":"$grams g"}]},
                  {"type":"stack","title":"Imperial","children":[{"type":"metric","label":"Flour","value":"$ounces oz"}]}
                ]}
              ]}"""
        }
    }
}
