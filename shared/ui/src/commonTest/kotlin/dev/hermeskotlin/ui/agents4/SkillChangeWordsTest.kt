package dev.hermeskotlin.ui.agents4

import dev.hermeskotlin.ui.resources.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** How the ledger's words for a change to a skill are said on "Learned this week". */
class SkillChangeWordsTest {

    @Test
    fun aChangeIsSaidInPlainWords() {
        assertEquals(Res.string.moon_work_skill_created, skillChangeWords("create"))
        assertEquals(Res.string.moon_work_skill_changed, skillChangeWords("patch"))
        assertEquals(Res.string.moon_work_skill_changed, skillChangeWords("edit"))
        assertEquals(Res.string.moon_work_skill_file, skillChangeWords("write_file"))
        assertEquals(Res.string.moon_work_skill_archived, skillChangeWords("archive"))
        assertEquals(Res.string.moon_work_skill_deleted, skillChangeWords("delete"))
        assertEquals(Res.string.moon_work_skill_restored, skillChangeWords("rollback"))
    }

    @Test
    fun aWordLunaDoesNotKnowIsLeftAsItCame() {
        assertNull(skillChangeWords("merge_into"))
        assertNull(skillChangeWords(""))
        assertNull(skillChangeWords(null))
    }
}
