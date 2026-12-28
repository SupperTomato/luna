package dev.hermeskotlin.ui.sessions

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.projects.FolderListing
import dev.hermeskotlin.designsystem.HermesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import kotlin.test.assertEquals

/**
 * The sheet a project is made on, put away while the gateway is asked. Nothing holds a phone's sheet open, so Back takes it
 * down all the same; it has to come up again by itself when there is something to put right, and only then.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewProjectPutAwayTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    // The library ships no manifest declaring an activity, so register one before the compose rule starts it.
    @get:Rule
    val rules: TestRule = RuleChain.outerRule(TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val app = RuntimeEnvironment.getApplication()
                Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                    ComponentName(app.packageName, ComponentActivity::class.java.name),
                )
                base.evaluate()
            }
        }
    }).around(compose)

    private var draft by mutableStateOf<ProjectDraft?>(ProjectDraft("Site", "/srv/site"))
    private var busy by mutableStateOf(false)
    private var error by mutableStateOf<Said?>(null)
    private var cancelled = 0

    /** Asks for the project and goes Back before the gateway has answered. */
    private fun askAndPutAway() {
        compose.setContent {
            HermesTheme(ColorScheme.Dark) {
                NewProjectDialog(
                    draft, busy, error, onDismiss = { cancelled++ }, onCreate = { _, _ -> busy = true },
                    listFolders = { _, _ -> FolderListing(emptyList()) },
                )
            }
        }
        compose.onNodeWithText("Create").performClick()
        compose.waitForIdle()
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("New project").assertDoesNotExist()
        assertEquals(0, cancelled, "the project was still being made")
    }

    @Test
    fun itComesBackWithWhatWentWrongAndWhatWasTyped() {
        askAndPutAway()

        compose.runOnIdle {
            busy = false
            error = Said.Verbatim("No such folder")
        }

        compose.onNodeWithText("No such folder").assertExists()
        compose.onNodeWithText("Site").assertExists()
        compose.onNodeWithText("Create").assertIsEnabled()
    }

    @Test
    fun itStaysAwayOnceTheProjectIsMade() {
        askAndPutAway()

        compose.runOnIdle {
            busy = false
            draft = null
        }

        compose.onNodeWithText("New project").assertDoesNotExist()
    }
}
