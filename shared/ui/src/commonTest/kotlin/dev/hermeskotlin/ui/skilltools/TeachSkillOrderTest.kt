package dev.hermeskotlin.ui.skilltools

import dev.hermeskotlin.core.skilltools.SkillAnswerField
import dev.hermeskotlin.core.skilltools.SkillAnswers
import dev.hermeskotlin.core.skilltools.SkillDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TeachSkillOrderTest {

    @Test
    fun theFirstQuestionIsMendedBeforeTheNameWhichIsAskedForLast() {
        val problems = SkillDraft.problems(SkillAnswers("", "", emptyList(), "", ""))
        assertEquals(SkillAnswerField.Name, problems.first().field)
        assertEquals(SkillAnswerField.WhenToUse, firstToMend(problems))
    }

    @Test
    fun aWrongNameIsWhatIsLeftOnceTheRestIsRight() {
        val answers = SkillAnswers("Weekly Report", "When I ask for it", listOf("Open the tracker"), "", "")
        assertEquals(SkillAnswerField.Name, firstToMend(SkillDraft.problems(answers)))
        assertNull(firstToMend(SkillDraft.problems(answers.copy(name = "weekly-report"))))
    }
}
