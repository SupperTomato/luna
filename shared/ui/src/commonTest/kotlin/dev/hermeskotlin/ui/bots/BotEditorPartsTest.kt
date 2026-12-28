package dev.hermeskotlin.ui.bots

import dev.hermeskotlin.core.bots.BOT_SWATCHES
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotShape
import dev.hermeskotlin.core.bots.botLook
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The looks a bot's page turns through, and what it says of a persona that is folded away. */
class BotEditorPartsTest {
    private val scribe = Bot("scribe")

    @Test
    fun tapsTurnFromTheWorldThroughEveryShapeAndBackToIt() {
        val turned = generateSequence(nextShape(null, hasWorld = true)) { nextShape(it, hasWorld = true) }.toList()
        assertEquals(BotShape.entries.toList(), turned)
    }

    @Test
    fun withoutAWorldTheShapesFollowOneAnother() {
        assertEquals(BotShape.entries.first(), nextShape(null, hasWorld = false))
        assertEquals(BotShape.entries.first(), nextShape(BotShape.entries.last(), hasWorld = false))
    }

    @Test
    fun aLookIsTheBotsOwnOnceSomethingOfItWasPicked() {
        assertFalse(botWearing(scribe, shape = null, color = null).meta.custom)
        assertTrue(botWearing(scribe, shape = null, color = null, own = true).meta.custom)

        val cloud = botWearing(scribe, BotShape.Cloud, color = null)
        assertTrue(cloud.meta.custom)
        assertEquals(BotShape.Cloud, botLook(cloud).shape)
        assertEquals(botLook(scribe).color, botLook(cloud).color)

        val tinted = botWearing(scribe, shape = null, color = BOT_SWATCHES[4])
        assertTrue(tinted.meta.custom)
        assertEquals(BOT_SWATCHES[4], botLook(tinted).color)
        assertEquals(botLook(scribe).shape, botLook(tinted).shape)
    }

    @Test
    fun aPersonaIsSummedUpWithoutItsHeadingsAndMarks() {
        assertEquals(
            "You are Scribe, who keeps the notes. Short and dated.",
            personaGist("# Scribe\n\nYou are **Scribe**, who keeps the `notes`.\n- Short and dated."),
        )
        assertEquals("Scribe", personaGist("# Scribe"))
        assertEquals("", personaGist(" \n\n"))
    }
}
