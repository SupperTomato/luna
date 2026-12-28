package dev.hermeskotlin.ui.backup

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.backup.GatewayBackupEntry
import dev.hermeskotlin.core.backup.GatewaysSection
import dev.hermeskotlin.core.backup.SettingsSection
import dev.hermeskotlin.designsystem.HermesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The backup pages on a small 320 dp phone: what a page can do is in plain sight, a failure shows beside the button
 * that caused it, and the buttons keep a thumb's size.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ObsidianBackupTest {

    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    // The library ships no manifest declaring an activity, so register one before createComposeRule.
    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterHostActivity()).around(composeRule)

    private val sections = listOf(SettingsSection.ID, GatewaysSection.ID)

    private fun show(step: BackupStep, actions: BackupPageActions = BackupPageActions(), fontScale: Float = 1f) {
        composeRule.setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    BackupPageView(step, BackupFields(), actions)
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun everyBackupShowsItsDeleteButtonWhichAsksFirst() {
        val backup = entry()
        val deleted = mutableListOf<GatewayBackupEntry>()
        val opened = mutableListOf<GatewayBackupEntry>()
        show(BackupStep.Gateway(listOf(backup)), BackupPageActions(onOpenEntry = { opened += it }, onDelete = { deleted += it }))

        composeRule.onNodeWithContentDescription("Delete backup").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Delete this backup?").assertExists()
        assertTrue(deleted.isEmpty(), "Nothing is deleted before the question is answered")

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Delete this backup?").assertDoesNotExist()
        assertTrue(deleted.isEmpty(), "Cancel deletes nothing")

        composeRule.onNodeWithContentDescription("Delete backup").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(backup), deleted)
        // The button is its own: it never opens the backup it sits on.
        assertTrue(opened.isEmpty(), "Delete opened the backup")
    }

    @Test
    fun aBackupBeingDeletedHoldsTheOthersButtons() {
        val first = entry("luna-backup-pixel-8-2026-12-03-1015.json")
        val second = entry("luna-backup-studio-laptop-2026-11-28-2140.json")
        show(BackupStep.Gateway(listOf(first, second), deleting = first.path))
        // The first one's button gave way to its spinner, so only the second's is left, and it waits.
        composeRule.onNodeWithContentDescription("Delete backup").assertIsNotEnabled()
    }

    @Test
    fun aFailedExportSaysWhyBesideItsButtonsWithoutScrolling() {
        show(BackupStep.Export(BackupTarget.File, sections, sections.toSet(), failure = BackupFailure.File(BackupFileProblem.WriteFailed)))
        composeRule.onNodeWithText("Couldn’t save the backup there.").assertIsDisplayed()
        composeRule.onNodeWithText("Save…").assertIsDisplayed()
    }

    @Test
    fun theButtonsKeepAThumbsSizeWithLargeText() {
        show(BackupStep.Preview(samplePreview, chosen = samplePreview.sections.keys), fontScale = 1.6f)
        val width = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width
        val thumb = with(composeRule.density) { 44.dp.toPx() }
        for (label in listOf("Cancel", "Restore")) {
            val button = composeRule.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode()
            val left = button.positionInRoot.x
            val right = left + button.size.width
            assertTrue(button.size.height >= thumb - 1, "$label is ${button.size.height}px tall, expected ${thumb}px")
            assertTrue(left >= 0f && right <= width + 1, "$label spans $left to ${right}px on a ${width}px screen")
        }
    }

    @Test
    fun aSectionThatCantBeReadSaysSoInsteadOfOfferingASwitch() {
        val preview = samplePreview.copy(unknownSections = emptyList(), unreadableSections = listOf("stickers"))
        show(BackupStep.Preview(preview, chosen = preview.sections.keys))
        composeRule.onNodeWithText("Can’t be read, so it stays as it is here.").performScrollTo().assertIsDisplayed()
        assertEquals(preview.sections.size, composeRule.onAllNodes(isToggleable()).fetchSemanticsNodes().size)
    }

    /** A cover screen or a phone on its side: the buttons come last in the scroll rather than covering the form. */
    @Test
    @Config(qualifiers = "w640dp-h300dp-land-xxhdpi")
    fun aShortWindowScrollsItsButtonsWithThePage() {
        show(BackupStep.Export(BackupTarget.File, sections, sections.toSet()))
        composeRule.onNodeWithText("Save…").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theOfferKeepsBothItsAnswers() {
        val answers = mutableListOf<String>()
        composeRule.setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(
                    LocalBackupOffer provides BackupOfferCard(entry(), onRestore = { answers += "restore" }, onDismiss = { answers += "not now" }),
                ) { BackupOfferBanner() }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("A backup from pixel-8", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Restore").performClick()
        composeRule.onNodeWithText("Not now").performClick()
        assertEquals(listOf("restore", "not now"), answers)
    }

    /** Registers the Compose host activity Robolectric would otherwise fail to resolve. */
    private class RegisterHostActivity : TestRule {
        override fun apply(base: Statement, description: Description): Statement = object : Statement() {
            override fun evaluate() {
                val app = RuntimeEnvironment.getApplication()
                Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                    ComponentName(app.packageName, ComponentActivity::class.java.name),
                )
                base.evaluate()
            }
        }
    }
}
