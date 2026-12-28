package dev.hermeskotlin.ui.settings

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.vault.LoginIdentifier
import dev.hermeskotlin.core.vault.VaultLogin
import dev.hermeskotlin.core.vault.VaultSource
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.sessions.Said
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
import kotlin.test.assertTrue

/**
 * Settings › Saved logins on a small 320 dp phone: a login opens where it stands with its keys under its words, a
 * locked password manager says how to unlock it, and what went wrong shows wherever the page is scrolled to.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ObsidianVaultScreenTest {

    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    // The library ships no manifest declaring an activity, so register one before createComposeRule.
    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterHostActivity()).around(composeRule)

    private fun show(state: VaultUiState) {
        val form = VaultForm()
        composeRule.setContent {
            HermesTheme(ColorScheme.Light) {
                VaultView(state, form, scope = "Test gateway", onBack = {})
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun aNarrowPhonePutsALoginsButtonsUnderItsWords() {
        show(VaultUiState(logins = listOf(VaultLogin("a", "Team wiki", "https://wiki.example.net", "sam.rivera@example.net", LoginIdentifier.Email))))
        composeRule.onNodeWithText("Team wiki").performClick()
        composeRule.onNodeWithContentDescription("Remove Team wiki").performScrollTo()
        composeRule.waitForIdle()
        val width = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width
        val touch = with(composeRule.density) { 48.dp.toPx() }
        val name = composeRule.onNodeWithText("Team wiki").fetchSemanticsNode()
        for (button in listOf("Change Team wiki", "Remove Team wiki")) {
            val node = composeRule.onNodeWithContentDescription(button).fetchSemanticsNode()
            assertTrue(node.positionInRoot.y >= name.positionInRoot.y + name.size.height, "$button is beside the name")
            assertTrue(node.size.width >= touch - 1 && node.size.height >= touch - 1, "$button is ${node.size}, expected ${touch}px")
            assertTrue(node.positionInRoot.x + node.size.width <= width + 1, "$button runs off the ${width}px screen")
        }
    }

    @Test
    fun aLoginOpensInPlaceAndAManagersSaysWhereItIsChanged() {
        show(
            VaultUiState(
                logins = listOf(
                    VaultLogin("a", "Team wiki", "https://wiki.example.net", "sam", LoginIdentifier.Username, hasOtp = true),
                    VaultLogin("bw:b", "Bank", "https://bank.example.net", "sam", LoginIdentifier.Username, backend = "bitwarden"),
                ),
            ),
        )
        composeRule.onNodeWithText("sam, wiki.example.net, 2FA").assertExists()
        composeRule.onNodeWithContentDescription("Remove Team wiki").assertDoesNotExist()

        composeRule.onNodeWithText("Team wiki").performClick()
        composeRule.onNodeWithText("Hermes makes its 2FA codes too").assertExists()
        composeRule.onNodeWithContentDescription("Remove Team wiki").assertExists()

        composeRule.onNodeWithText("Team wiki").performClick()
        composeRule.onNodeWithContentDescription("Remove Team wiki").assertDoesNotExist()

        composeRule.onNodeWithText("Bank").performScrollTo().performClick()
        composeRule.onNodeWithText("In Bitwarden: change or remove it there.").assertExists()
        composeRule.onNodeWithContentDescription("Remove Bank").assertDoesNotExist()
    }

    @Test
    fun aLongVaultHasItsLettersOverItsLogins() {
        val names = List(6) { "Alpha $it" } + List(6) { "beta $it" }
        show(VaultUiState(logins = names.map { VaultLogin(it, it, origin = null) }))
        composeRule.onNodeWithText("A").assertExists()
        composeRule.onNodeWithText("B").assertExists()
    }

    @Test
    fun aRefusalShowsOverAListScrolledToItsEnd() {
        val logins = List(20) { VaultLogin("v$it", "Site $it", "https://site$it.example.net", "sam", LoginIdentifier.Username) }
        show(VaultUiState(logins = logins, message = Said.Verbatim("The vault is locked.")))
        composeRule.onNodeWithText("Site 19").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("The vault is locked.").assertIsDisplayed()
    }

    @Test
    fun aLockedManagerIsUnlockedFromAButtonThatSaysSo() {
        val locked = VaultSource(name = "bitwarden", displayName = "Bitwarden", enabled = true, needsUnlock = true, unlocked = false, installed = true)
        show(VaultUiState(logins = emptyList(), sources = listOf(locked)))
        composeRule.onNodeWithText("Locked").assertExists()
        val unlock = composeRule.onNodeWithContentDescription("Unlock Bitwarden").performScrollTo()
        // Wider than an icon's 48dp: the word is on it.
        val width = unlock.fetchSemanticsNode().size.width
        assertTrue(width > with(composeRule.density) { 64.dp.toPx() }, "Unlock is only ${width}px wide")
        unlock.performClick()
        composeRule.waitForIdle()
        // It asks for the master password first, as it always has.
        composeRule.onNodeWithText("The master password goes to the gateway", substring = true).assertExists()
    }

    @Test
    fun saveAndWhatWentWrongStayInViewUnderTheForm() {
        show(VaultUiState(logins = emptyList(), adding = true, formError = Said.Verbatim("The vault is locked.")))
        composeRule.onNodeWithText("The vault is locked.").assertIsDisplayed()
        composeRule.onNodeWithText("Save login").assertIsDisplayed()
    }

    /** A cover screen or a phone on its side: Save comes last in the scroll rather than covering the form. */
    @Test
    @Config(qualifiers = "w640dp-h300dp-land-xxhdpi")
    fun aShortWindowScrollsSaveWithTheForm() {
        show(VaultUiState(logins = emptyList(), adding = true))
        composeRule.onNodeWithText("Save login").performScrollTo().assertIsDisplayed()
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
