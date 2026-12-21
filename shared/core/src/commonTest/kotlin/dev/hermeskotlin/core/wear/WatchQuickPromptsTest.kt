package dev.hermeskotlin.core.wear

import dev.hermeskotlin.core.composer3.Composer3SavedPrompt
import dev.hermeskotlin.core.composer3.Composer3Settings
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.wearlink.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** B1-8: the quick prompts the watch offers, from the composer's saved prompts as picked on the phone. */
class WatchQuickPromptsTest {
    private val saved = listOf(
        Composer3SavedPrompt("weather", "Weather", "What's the weather for my walk this afternoon?"),
        Composer3SavedPrompt("todo", "", "Add milk to the shopping list."),
        Composer3SavedPrompt("blank", "Blank", " "),
        Composer3SavedPrompt("plan", "Plan my evening", "Plan my evening around the fixture.example concert."),
    )
    private val base = AppSettings(composer3 = Composer3Settings(savedPrompts = saved))

    @Test
    fun noneUntilPicked() {
        assertTrue(AppSettings().watchQuickPrompts.isEmpty())
        assertTrue(watchQuickPrompts(base).isEmpty())
    }

    @Test
    fun thePickedPromptsInTheComposersOrderWithALabelEach() {
        val picked = base.copy(watchQuickPrompts = listOf("plan", "gone", "todo", "blank", "plan", "weather"))
        val prompts = watchQuickPrompts(picked)
        assertEquals(listOf("weather", "todo", "plan"), prompts.map { it.id })
        // A prompt without a label is named by its text's start; a deleted or empty one isn't offered.
        assertEquals("Add milk to the shopping list.", prompts[1].label)
        assertEquals("What's the weather for my walk this afternoon?", prompts[0].text)
    }

    @Test
    fun atMostEightAndPickingIsCapped() {
        val many = (1..10).map { Composer3SavedPrompt("p$it", "Prompt $it", "Text $it") }
        var settings = base.copy(composer3 = Composer3Settings(savedPrompts = many))
        for (p in many) settings = settings.withWatchQuickPrompt(p.id, true)
        assertEquals(WatchQuickPrompt.MAX, settings.watchQuickPrompts.size)
        assertEquals(WatchQuickPrompt.MAX, watchQuickPrompts(settings).size)
        settings = settings.withWatchQuickPrompt("p1", false)
        assertEquals("p2", watchQuickPrompts(settings).first().id)
        settings = settings.withWatchQuickPrompt("p9", true)
        assertEquals("p9", watchQuickPrompts(settings).last().id)
    }

    @Test
    fun thePromptsTravelWithTheStatus() {
        val talk = WatchTalk5Settings(prompts = watchQuickPrompts(base.copy(watchQuickPrompts = listOf("weather"))))
        val status = WearJson.decode<PhoneStatus>(WearJson.encode(PhoneStatus(true, true, talk5 = talk)))
        assertEquals(talk, status?.talk5)
        assertTrue(WatchTalk5Settings().prompts.isEmpty())
    }
}
