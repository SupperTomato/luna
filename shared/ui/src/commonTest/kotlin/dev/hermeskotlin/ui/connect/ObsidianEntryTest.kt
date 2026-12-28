package dev.hermeskotlin.ui.connect

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.gateway.GatewayStatus
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.ProbeResult
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.components.MoonPhaseName
import dev.hermeskotlin.ui.gateways.GatewayAction
import dev.hermeskotlin.ui.gateways.gatewayActions
import dev.hermeskotlin.ui.signin.SignInMethods
import dev.hermeskotlin.ui.signin.SignInWay
import dev.hermeskotlin.ui.signin.signInPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What the entry pages work out before they draw: how a page fits its window, where the Moon stands, the first run's
 * moons, what the key does next, which way in leads the sign-in, and what a saved gateway's menus offer.
 */
class ObsidianEntryTest {

    @Test
    fun aPhoneStacksThePageAndKeepsItsActionsInView() {
        val fit = entryFit(360.dp, 780.dp, fontScale = 1f)
        assertFalse(fit.sideBySide)
        assertFalse(fit.short)
        assertTrue(fit.pinsActions)
    }

    @Test
    fun theMoonFillsWhatTheWordsAndTheKeysLeave() {
        val place = assertNotNull(moonPlace(412.dp, words = 270.dp, keys = 694.dp, disc = null))
        assertFalse(place.beside)
        // From edge to edge, its ground clear of the words and dark again before the keys, its picture's end out of sight.
        assertEquals(0.dp, place.left)
        assertEquals(412.dp, place.width)
        assertTrue(place.top + place.horizon in 270.dp..400.dp, "Its ground begins ${place.top + place.horizon} down")
        assertTrue(place.top + place.dark in 600.dp..694.dp, "It's dark ${place.top + place.dark} down")
        assertTrue(place.top + place.height > 694.dp, "Its picture ends ${place.top + place.height} down, over the keys")
    }

    @Test
    fun theMoonGivesWayToTheWordsOnAShorterScreen() {
        // A wide window has room under the words, and beside them when there's too little under them.
        assertEquals(false, moonPlace(1100.dp, words = 250.dp, keys = 630.dp, disc = null)?.beside)
        for ((window, words) in listOf((1100.dp to 660.dp) to 396.dp, (780.dp to 246.dp) to 158.dp)) {
            val place = assertNotNull(moonPlace(window.first, words, keys = window.second, disc = null), "$window")
            assertTrue(place.beside && place.left > 0.dp && place.left + place.width <= window.first, "$place in $window")
        }
        // A cover screen has neither.
        assertNull(moonPlace(340.dp, words = 155.dp, keys = 192.dp, disc = null))
    }

    @Test
    fun aCoverScreenSetsTheQuestionSmallerAndKeepsItsKeyInReach() {
        val fit = entryFit(340.dp, 350.dp, fontScale = 1f)
        assertFalse(fit.sideBySide)
        assertTrue(fit.short)
        assertTrue(fit.pinsActions)
    }

    @Test
    fun aPhoneOnItsSideAndAWideWindowSetThePartsSideBySide() {
        assertTrue(entryFit(780.dp, 360.dp, fontScale = 1f).sideBySide)
        assertTrue(entryFit(1100.dp, 760.dp, fontScale = 1f).sideBySide)
        // A tablet or an unfolded phone held upright has the height for one column.
        assertFalse(entryFit(800.dp, 1280.dp, fontScale = 1f).sideBySide)
        assertFalse(entryFit(673.dp, 841.dp, fontScale = 1f).sideBySide)
    }

    @Test
    fun aTabletHeldUprightKeepsItsActionsWithThePage() {
        // Pinned to the foot of a window this tall, they'd be far from what they're about.
        assertFalse(entryFit(800.dp, 1280.dp, fontScale = 1f).pinsActions)
        assertTrue(entryFit(412.dp, 960.dp, fontScale = 1f).pinsActions)
    }

    @Test
    fun largerTextCountsTheWindowAsSmaller() {
        assertTrue(entryFit(1000.dp, 760.dp, fontScale = 1f).sideBySide)
        assertFalse(entryFit(1000.dp, 760.dp, fontScale = 1.3f).sideBySide)
        assertTrue(entryFit(360.dp, 780.dp, fontScale = 1.5f).short)
        // Smaller text never stretches a page past what the window is.
        assertEquals(entryFit(360.dp, 640.dp, fontScale = 1f), entryFit(360.dp, 640.dp, fontScale = 0.85f))
    }

    @Test
    fun theMoonWaxesThroughTheFirstRun() {
        val moons = (1..3).map { firstRunMoon(it) }
        assertEquals(listOf(MoonPhaseName.WaxingCrescent, MoonPhaseName.FirstQuarter, MoonPhaseName.Full), moons.map { it.name })
        assertTrue(moons.zipWithNext().all { (before, after) -> before.litFraction < after.litFraction })
    }

    private val url = GatewayUrl.parse("http://hermes.example:9119")

    private fun step(result: ProbeResult?, testing: Boolean = false, canPick: Boolean = false, canKeep: Boolean = false) =
        findStep(ConnectUiState(testing = testing, result = result), canPick = canPick, canKeep = canKeep)

    private fun reached(authRequired: Boolean = true, providers: List<String> = listOf("basic")) =
        ProbeResult.Reachable(url, GatewayStatus(version = "0.31.2", authRequired = authRequired, gatewayRunning = true, authProviders = providers))

    @Test
    fun theKeyChecksTheAddressAndThenGoesOnToTheSignIn() {
        assertEquals(FindStep.Check, step(null))
        assertEquals(FindStep.Checking, step(null, testing = true))
        assertEquals(FindStep.SignIn(reached()), step(reached()))
        // Checking the same address again, there's nothing to go on to until it's done.
        assertEquals(FindStep.Checking, step(reached(), testing = true))
        // No sign-in the app can use, or none at all: the app has nowhere to go on to.
        assertEquals(FindStep.CheckAgain, step(reached(providers = emptyList())))
        assertEquals(FindStep.CheckAgain, step(reached(authRequired = false)))
    }

    @Test
    fun theKeyIsWhatPutsAProblemRightWhereItCan() {
        assertEquals(FindStep.AllowNetwork("hermes.example"), step(ProbeResult.LocalNetworkBlocked(url)))

        val certificate = ProbeResult.ClientCertRequired(url, "HTTP 400")
        assertEquals(FindStep.PickCertificate, step(certificate, canPick = true))
        // One is picked already, or this build has nowhere to pick one from.
        assertEquals(FindStep.CheckAgain, step(certificate, canPick = false))

        val proxy = ProbeResult.ProxyLoginRequired(url, "Home lab", loginSent = false)
        assertEquals(FindStep.KeepProxyLogin, step(proxy, canKeep = true))
        assertEquals(FindStep.CheckAgain, step(proxy, canKeep = false))

        // What is typed for a guard that isn't what stands in the way doesn't take the key over.
        assertEquals(FindStep.CheckAgain, step(ProbeResult.Unreachable(url, "Connection refused"), canPick = true, canKeep = true))
    }

    @Test
    fun everyWayInIsOfferedOnceAndOnlyTheFirstLeads() {
        for (mix in 0 until 16) {
            val methods = SignInMethods(
                password = (mix and 1) != 0,
                browser = (mix and 2) != 0,
                sessionToken = (mix and 4) != 0,
                tailnet = (mix and 8) != 0,
            )
            val offered = listOfNotNull(
                SignInWay.Password.takeIf { methods.password },
                SignInWay.Browser.takeIf { methods.browser },
                SignInWay.SessionToken.takeIf { methods.sessionToken },
                SignInWay.Tailnet.takeIf { methods.tailnet },
            )
            val plan = signInPlan(methods, takesToken = true)
            assertEquals(offered.firstOrNull(), plan.lead, "$methods")
            assertEquals(offered.toSet() - setOfNotNull(plan.lead), plan.others.toSet(), "$methods")
            assertEquals(plan.others.size, plan.others.toSet().size, "$methods")
        }
    }

    @Test
    fun aBrowserAndATailnetSignInDoNotBothLead() {
        val plan = signInPlan(SignInMethods(password = false, browser = true, tailnet = true), takesToken = true)
        assertEquals(SignInWay.Browser, plan.lead)
        assertEquals(listOf(SignInWay.Tailnet), plan.others)
    }

    @Test
    fun theSessionTokenWaitsLastBehindTheOtherWays() {
        val plan = signInPlan(SignInMethods(password = true, browser = true, sessionToken = true, tailnet = true), takesToken = true)
        assertEquals(listOf(SignInWay.Browser, SignInWay.Tailnet, SignInWay.SessionToken), plan.others)
        // A page that has no field for a token doesn't offer one.
        assertEquals(emptyList(), signInPlan(SignInMethods(password = true, sessionToken = true), takesToken = false).others)
    }

    @Test
    fun aSessionTokenFromASetupLinkLeads() {
        val every = SignInMethods(password = true, browser = true, sessionToken = true, tailnet = true)
        val plan = signInPlan(every, takesToken = true, tokenGiven = true)
        assertEquals(SignInWay.SessionToken, plan.lead)
        assertEquals(listOf(SignInWay.Browser, SignInWay.Tailnet, SignInWay.Password), plan.others)
        // A gateway that takes none, or a page with no field for it, keeps its own order.
        assertEquals(SignInWay.Password, signInPlan(SignInMethods(password = true, browser = true), takesToken = true, tokenGiven = true).lead)
        assertEquals(SignInWay.Password, signInPlan(every, takesToken = false, tokenGiven = true).lead)
    }

    @Test
    fun whatWentWrongIsOnTheFieldOnlyWhenThereIsOneWayIn() {
        assertTrue(signInPlan(SignInMethods(password = true), takesToken = true).errorOnField)
        assertTrue(signInPlan(SignInMethods(password = false, sessionToken = true), takesToken = true).errorOnField)
        // Either could have failed, so neither field takes the blame.
        assertFalse(signInPlan(SignInMethods(password = true, browser = true), takesToken = true).errorOnField)
        // No field of its own to say it on.
        assertFalse(signInPlan(SignInMethods(password = false, browser = true), takesToken = true).errorOnField)
        assertNull(signInPlan(SignInMethods(password = false), takesToken = true).lead)
    }

    @Test
    fun aGatewaysMenuHasItsAddressAtHomeOnAPhoneToo() {
        val office = SavedGateway("https://office.example", name = "Office")
        assertEquals(
            listOf(
                GatewayAction.MakePrimary, GatewayAction.Rename, GatewayAction.SameMachine,
                GatewayAction.HomeAddress, GatewayAction.ClientCertificate, GatewayAction.Remove,
            ),
            gatewayActions(office, primary = false, others = true, certificates = true, desktop = false),
        )
    }

    @Test
    fun aGatewaysMenuLeavesOutWhatWouldDoNothing() {
        // The primary already, and nothing else saved to be the same machine as.
        val only = SavedGateway("http://workshop.example:9119")
        assertEquals(
            listOf(GatewayAction.Rename, GatewayAction.HomeAddress, GatewayAction.Remove),
            gatewayActions(only, primary = true, others = false, certificates = false, desktop = false),
        )
        // A desktop presents a certificate over https alone.
        assertFalse(GatewayAction.ClientCertificate in gatewayActions(only, primary = true, others = false, certificates = true, desktop = true))
        assertTrue(GatewayAction.ClientCertificate in gatewayActions(only, primary = true, others = false, certificates = true, desktop = false))
    }
}
