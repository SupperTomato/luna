package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import dev.hermeskotlin.core.chat.ApprovalRuleProposal
import dev.hermeskotlin.core.chat.ApprovalRuleStatus
import dev.hermeskotlin.core.chat.ExpiredApproval
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Approvals3Confirm
import dev.hermeskotlin.core.settings.Approvals3PhoneSettings
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.ProvideAppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

@OptIn(ExperimentalTestApi::class)
class ExpiredApprovalUi85Test {
    private fun card(status: ApprovalRuleStatus = ApprovalRuleStatus.Offered) = ExpiredApproval(
        gatewayHost = "gateway.example", profile = "work", command = "example command",
        rule = ApprovalRuleProposal("rt", "queue-7", listOf("recursive delete", "second pattern")), status = status,
    )

    @Test
    fun reviewShowsTheWholeScopeAndCancelDoesNotSave() {
        for (theme in listOf(MoonlightNight, MoonlightDawn)) {
            runSkikoComposeUiTest(size = Size(360f, 540f), density = Density(1f)) {
                val expired = card()
                val saves = mutableListOf<ExpiredApproval>()
                setContent {
                    ProvideAppLanguage("en") {
                        hermesTheme(AccentPalette.Moonlight)(theme) {
                            ExpiredApprovalBanner(expired, connected = true, onDismiss = {}, onConfirm = { saves += it })
                        }
                    }
                }
                onNodeWithText("Allow once").assertDoesNotExist()
                onNodeWithText("Always allow").assertDoesNotExist()
                onNodeWithText("Save rule").assertDoesNotExist()
                onNodeWithText("Review rule").assertIsDisplayed().performClick()
                onNodeWithText("work", substring = true).performScrollTo().assertIsDisplayed()
                onNodeWithText("gateway.example", substring = true).assertExists()
                onNodeWithText("recursive delete", substring = true).performScrollTo().assertIsDisplayed()
                onNodeWithText("second pattern", substring = true).performScrollTo().assertIsDisplayed()
                onNodeWithText("without asking", substring = true).assertExists()
                onNodeWithText("will not run", substring = true).assertExists()
                onNodeWithText("example command").performScrollTo().assertIsDisplayed()
                onNodeWithText("Cancel").assertIsDisplayed().performClick()
                runOnIdle { assertEquals(0, saves.size) }
                onNodeWithText("Review rule").performClick()
                onNodeWithText("Save rule").assertIsDisplayed().performClick()
                runOnIdle { assertSame(expired, saves.single()) }
            }
        }
    }

    @Test
    fun replacingACardDisarmsItsDialogAndUnsupportedHasNoSaveAction() = runSkikoComposeUiTest(size = Size(360f, 360f)) {
        val current = mutableStateOf(card())
        var dismissed = false
        setContent {
            ProvideAppLanguage("en") {
                hermesTheme(AccentPalette.Moonlight)(MoonlightNight) {
                    ExpiredApprovalBanner(current.value, true, onDismiss = { dismissed = true }, onConfirm = { error("not confirmed") })
                }
            }
        }
        onNodeWithText("Review rule").performClick()
        onNodeWithText("Save rule").assertIsDisplayed()
        runOnIdle { current.value = card() }
        onNodeWithText("Save rule").assertDoesNotExist()
        runOnIdle { current.value = card(ApprovalRuleStatus.Unsupported) }
        onNodeWithText("does not support", substring = true).assertIsDisplayed()
        onNodeWithText("Review rule").assertDoesNotExist()
        onNodeWithContentDescription("Dismiss").performClick()
        runOnIdle { assertEquals(true, dismissed) }
    }

    @Test
    fun aRequiredPhoneCheckCannotBeBypassedWhenTheConfirmerIsMissing() = runSkikoComposeUiTest(size = Size(360f, 540f)) {
        val expired = card()
        val settings = AppSettings(approvals3Phone = Approvals3PhoneSettings(confirmAllow = Approvals3Confirm.EveryAllow))
        setContent {
            ProvideAppLanguage("en") {
                CompositionLocalProvider(LocalAppSettings provides settings) {
                    hermesTheme(AccentPalette.Moonlight)(MoonlightDawn) {
                        ExpiredApprovalBanner(expired, true, onDismiss = {}, onConfirm = { error("not authenticated") })
                    }
                }
            }
        }
        onNodeWithText("Review rule").performClick()
        onNodeWithText("Save rule").performClick()
        onNodeWithText("No rule was sent", substring = true).assertIsDisplayed()
        onNodeWithText("Cancel").performClick()
    }
}
