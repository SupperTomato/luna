package dev.hermeskotlin.ui.approvals3

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.components.MoonPhaseName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AskPaneTest {

    @Test
    fun aShortRoomIsTakenWholeAndWithoutTheMoon() {
        assertEquals(AskFit(moon = false, most = 350.dp), askFit(350.dp, share = 0.76f))
        // From the first height that has the Moon on, the pane is what is left under the strip it rises in.
        assertEquals(AskFit(moon = true, most = 426.dp), askFit(460.dp, share = 0.76f))
        assertEquals(AskFit(moon = true, most = 426.dp), askFit(500.dp, share = 0.76f))
    }

    @Test
    fun aTallRoomKeepsWhatIsAskedAboutInView() {
        val fit = askFit(800.dp, share = 0.76f)
        assertTrue(fit.moon)
        assertEquals(574f, fit.most.value, 0.01f)
        // Over a dimmed screen there is nothing behind it to keep in view, but the Moon still has its strip.
        assertEquals(AskFit(moon = true, most = 766.dp), askFit(800.dp, share = 1f))
    }

    @Test
    fun aLongQuestionIsSetSmaller() {
        assertEquals(listOf(0, 1, 1, 2), listOf(60, 61, 140, 141).map { askTitleStep(it, beside = false, tight = false) })
        assertEquals(listOf(0, 1), listOf(28, 29).map { askTitleStep(it, beside = true, tight = false) })
        assertEquals(listOf(1, 1, 2), listOf(10, 60, 61).map { askTitleStep(it, beside = true, tight = true) })
    }

    @Test
    fun aReasonIsClosedAsItsScriptClosesASentence() {
        assertEquals("Deletes files.", askStopped(" Deletes files "))
        assertEquals("Deletes files.", askStopped("Deletes files."))
        assertEquals("Really delete them?", askStopped("Really delete them?"))
        assertEquals("删除文件。", askStopped("删除文件"))
        assertEquals("", askStopped("  "))
    }

    @Test
    fun answersShareTheRowEvenlyWhileTheyFit() {
        assertEquals(listOf(100, 100, 100), askWordWidths(whole = listOf(80, 60, 50), least = listOf(40, 30, 30), room = 300))
        assertEquals(emptyList(), askWordWidths(emptyList(), emptyList(), room = 300))
    }

    @Test
    fun aLongAnswerTakesItsRoomFromTheOthers() {
        // It fits on one line, but not in an equal share.
        assertEquals(listOf(163, 73, 64), askWordWidths(whole = listOf(150, 60, 50), least = listOf(70, 30, 30), room = 300))
        // It only fits on two lines: every answer keeps its longest word whole.
        assertEquals(listOf(148, 91, 61), askWordWidths(whole = listOf(200, 120, 60), least = listOf(90, 60, 60), room = 300))
    }

    @Test
    fun answersThatDoNotFitBesideEachOtherStandOneUnderAnother() {
        assertNull(askWordWidths(whole = listOf(200, 120, 60), least = listOf(200, 120, 60), room = 300))
    }

    @Test
    fun theMoonOfAVerdictIsAsFullAsItIsTold() {
        for (lit in listOf(0f, 0.25f, 0.5f, 0.8f, 1f)) assertEquals(lit.toDouble(), moonLit(lit).litFraction, 0.001)
        assertEquals(listOf(MoonPhaseName.New, MoonPhaseName.FirstQuarter, MoonPhaseName.Full), listOf(0f, 0.5f, 1f).map { moonLit(it).name })
        assertEquals(MoonPhaseName.Full, moonLit(1.4f).name)
    }
}
