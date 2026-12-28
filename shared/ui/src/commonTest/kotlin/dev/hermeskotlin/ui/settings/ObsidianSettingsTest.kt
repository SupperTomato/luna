package dev.hermeskotlin.ui.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Finding a setting by its words, the category a page belongs to, and the stop under a finger on a slider. */
class ObsidianSettingsTest {
    private fun entry(page: LunaSettingsPage, vararg texts: String) = LunaSettingsEntry().apply {
        this.page = page
        this.texts = texts.toList()
    }

    private fun titles(entries: List<LunaSettingsEntry>, query: String) = lunaSettingsSearch(entries, query).map { it.title }

    @Test
    fun theClosestTitleComesFirstAndCaptionsLast() {
        val entries = listOf(
            entry(LunaSettingsPage.Appearance, "Stars", "Under a soft glow"),
            entry(LunaSettingsPage.Appearance, "Moonglow"),
            entry(LunaSettingsPage.Appearance, "Moonlight glow"),
            entry(LunaSettingsPage.Appearance, "Glow strength"),
            entry(LunaSettingsPage.Appearance, "Glow"),
        )
        assertEquals(listOf("Glow", "Glow strength", "Moonlight glow", "Moonglow", "Stars"), titles(entries, "glow"))
    }

    @Test
    fun rowsThatAnswerEquallyWellKeepThePagesOrder() {
        val entries = listOf(
            entry(LunaSettingsPage.ChatsReading, "Timestamps", "Show when each message came"),
            entry(LunaSettingsPage.ChatsReading, "Show reasoning"),
            entry(LunaSettingsPage.ChatsList, "Prompt rail", "Shows your prompts beside the chat"),
            entry(LunaSettingsPage.ChatsReading, "Show tool activity"),
            entry(LunaSettingsPage.ChatsModels, "Show usage"),
        )
        assertEquals(listOf("Show reasoning", "Show tool activity", "Show usage", "Timestamps", "Prompt rail"), titles(entries, "show"))
    }

    @Test
    fun oneWordFindsTheRowsItAlwaysDid() {
        val entries = listOf(
            entry(LunaSettingsPage.Privacy, "App lock", "Ask for your fingerprint, face or screen lock"),
            entry(LunaSettingsPage.Privacy, "Don’t ask again"),
            entry(LunaSettingsPage.ChatsReading, "Show reasoning", "The model’s thinking, folded"),
            entry(LunaSettingsPage.Appearance, "Theme", "Light, dark or the system’s"),
        )
        for (query in listOf("lock", " FINGERPRINT ", "don't", "don’t", "ask", "model's", "zzz")) {
            val kept = entries.filter { settingMatches(query, *it.texts.toTypedArray()) }.map { it.texts.first() }
            assertEquals(kept.toSet(), titles(entries, query).toSet(), "\"$query\"")
        }
    }

    @Test
    fun severalWordsMatchApartInAnyOrderAndAcrossTheCaption() {
        val entries = listOf(
            entry(LunaSettingsPage.Appearance, "Theme", "Light, dark or the system’s"),
            entry(LunaSettingsPage.Appearance, "Pure black", "Backgrounds go fully black on an OLED screen"),
            // A name written with a no-break space, as some languages do.
            entry(LunaSettingsPage.ChatsReading, "Wrap\u00A0code lines"),
        )
        assertEquals(listOf("Pure black"), titles(entries, "  black   pure "))
        assertEquals(listOf("Pure black"), titles(entries, "oled pure"))
        assertEquals(listOf("Theme"), titles(entries, "dark theme"))
        assertEquals(listOf("Wrap\u00A0code lines"), titles(entries, "wrap code"))
        // Every word has to be there.
        assertEquals(emptyList(), titles(entries, "pure white"))
    }

    @Test
    fun wordsTogetherBeatWordsApartAndTheTitleBeatsTheCaption() {
        val entries = listOf(
            entry(LunaSettingsPage.VoiceChat, "Pauses", "Volume while a voice chat waits"),
            entry(LunaSettingsPage.VoiceChat, "Sounds", "Follow the voice volume"),
            entry(LunaSettingsPage.VoiceChat, "Volume", "How loud the voice is"),
            entry(LunaSettingsPage.VoiceChat, "Volume of the voice"),
            entry(LunaSettingsPage.VoiceChat, "Reply voice volume"),
            entry(LunaSettingsPage.VoiceChat, "Voice volume keys"),
            entry(LunaSettingsPage.VoiceChat, "Voice volume"),
        )
        val hits = lunaSettingsSearch(entries, "voice volume")
        assertEquals(
            listOf("Voice volume", "Voice volume keys", "Reply voice volume", "Volume of the voice", "Volume", "Sounds", "Pauses"),
            hits.map { it.title },
        )
        // Only a title with every word in it counts as found by its title.
        assertEquals(listOf(true, true, true, true, false, false, false), hits.map { it.inTitle })
    }

    @Test
    fun aRowSaidTwiceOnAPageIsListedOnceAtItsBestAndOnEachOfItsPages() {
        val entries = listOf(
            entry(LunaSettingsPage.ChatsReading, "Links", "A page from the web"),
            entry(LunaSettingsPage.ChatsComposer, "Paste", "Fetches a web page"),
            entry(LunaSettingsPage.ChatsReading, "Links", "Opens a web page"),
            entry(LunaSettingsPage.ChatsList, "Links", "A web page in the list"),
        )
        assertEquals(
            listOf("Links" to LunaSettingsPage.ChatsReading, "Paste" to LunaSettingsPage.ChatsComposer, "Links" to LunaSettingsPage.ChatsList),
            lunaSettingsSearch(entries, "web page").map { it.title to it.page },
        )
    }

    @Test
    fun nothingTypedAndARowNotSaidYetFindNothing() {
        val entries = listOf(entry(LunaSettingsPage.Appearance, "Theme"), LunaSettingsEntry())
        for (query in listOf("", "   ", "\u00A0")) {
            assertEquals(emptyList(), lunaSettingsSearch(entries, query))
            assertEquals(emptyList(), lunaSettingsPageSearch(mapOf(LunaSettingsPage.Voice to "Voice"), query))
        }
        assertEquals(listOf("Theme"), titles(entries, "e"))
    }

    @Test
    fun aPageIsFoundByItsNameAloneOrWithItsCategorys() {
        val names = linkedMapOf(
            LunaSettingsPage.Chats to "Chats & replies",
            LunaSettingsPage.Voice to "Voice",
            LunaSettingsPage.ChatsReplies to "Reply cards & Markdown",
            LunaSettingsPage.VoiceChat to "Voice chat & calls",
            LunaSettingsPage.VoiceDictation to "Dictation",
        )
        // The category's name on its own doesn't list every page under it.
        assertEquals(listOf(LunaSettingsPage.Voice, LunaSettingsPage.VoiceChat), lunaSettingsPageSearch(names, "voice"))
        assertEquals(listOf(LunaSettingsPage.VoiceDictation), lunaSettingsPageSearch(names, "voice dictation"))
        assertEquals(listOf(LunaSettingsPage.ChatsReplies), lunaSettingsPageSearch(names, "markdown cards"))
        assertEquals(emptyList(), lunaSettingsPageSearch(names, "zzz"))
    }

    @Test
    fun onlyASubPageNamesACategoryOverItsTitle() {
        assertEquals(LunaSettingsPage.Chats, LunaSettingsPage.ChatsReading.category)
        assertEquals(LunaSettingsPage.Notifications, LunaSettingsPage.NotifyMore.category)
        for (page in LunaSettingsPage.categories + LunaSettingsPage.Root + LunaSettingsPage.Search) assertNull(page.category, page.name)
    }

    @Test
    fun aFingerOnASliderPicksTheStopUnderItInBothDirections() {
        fun stop(x: Float, rtl: Boolean) = sliderStopAt(x, width = 100f, inset = 11f, last = 3, rtl = rtl)
        assertEquals(listOf(0, 1, 3), listOf(0f, 40f, 100f).map { stop(it, rtl = false) })
        // Right to left, the first stop is at the right.
        assertEquals(listOf(3, 2, 0), listOf(0f, 40f, 100f).map { stop(it, rtl = true) })
        // Not laid out yet: a stop there is, whatever the finger says.
        assertEquals(0, sliderStopAt(0f, width = 0f, inset = 11f, last = 3, rtl = false))
    }
}
