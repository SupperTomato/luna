package dev.hermeskotlin.ui.proactive

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.proactive.ProactiveGoalsApi
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The page of goals on a phone, against a gateway that keeps one: what its sheet sends, and what it asks before. */
@OptIn(ExperimentalTestApi::class)
class TodayGoalsPageTest {
    private val gateway = GatewayUrl.parse("https://example.test")
    private val writes = CopyOnWriteArrayList<String>()

    @Volatile
    private var goals =
        """{"goals":[{"id":"tides","title":"Learn the tides","milestones":[{"title":"Read the tables","done":true},{"title":"Row out at slack water"}]}]}"""

    @BeforeTest
    fun startGateway() {
        val client = createHttpClient(MockEngine { request ->
            val read = request.method == HttpMethod.Get
            if (!read) {
                val sent = request.body.toByteArray().decodeToString()
                writes += "${request.method.value} ${request.url.encodedPath} $sent".trimEnd()
                // A changed goal comes whole, a deleted one with nothing: either way it is what is left.
                goals = """{"goals":[$sent]}"""
            }
            respond(if (read) goals else "{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        startKoin { modules(module { single { ProactiveGoalsApi(client) } }) }
    }

    @AfterTest
    fun stopGateway() {
        stopKoin()
    }

    @Test
    fun aGoalIsDeletedOnlyOnceTheQuestionIsAnswered() = onGoals {
        openGoal()
        onNodeWithText("Delete").performClick()
        waitFor("Discuss", there = false)
        onNodeWithText("Delete Learn the tides?").assertIsDisplayed()
        onNodeWithText("Cancel").performClick()
        waitFor("Delete Learn the tides?", there = false)
        assertTrue(writes.isEmpty())

        openGoal()
        onNodeWithText("Delete").performClick()
        waitFor("Discuss", there = false)
        onNodeWithText("Delete").performClick()
        waitFor("Learn the tides", there = false)
        assertEquals(listOf("DELETE /${ProactiveGoalsApi.ROUTE}/tides"), writes.toList())
    }

    @Test
    fun aMilestoneIsTickedOnTheGoalsOwnSheet() = onGoals {
        openGoal()
        onNodeWithText("Row out at slack water").assertIsOff().performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodes(hasText("Row out at slack water") and isOn()).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(writes.single().startsWith("PATCH /${ProactiveGoalsApi.ROUTE}/tides "))
        assertTrue("""{"title":"Row out at slack water","done":true}""" in writes.single())
    }

    private fun onGoals(test: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 360, height = 740) {
        setContent {
            hermesTheme(AccentPalette.Moonlight)(MoonlightNight) {
                CompositionLocalProvider(LocalDesktopLayout provides false, LocalLunaMotion provides false) {
                    GoalsView(gateway, ProactiveOpener(gateway, null, {}, {}), onBack = {})
                }
            }
        }
        test()
    }

    private fun ComposeUiTest.openGoal() {
        waitFor("Learn the tides")
        onNodeWithText("Learn the tides").performClick()
        waitFor("Discuss")
    }

    private fun ComposeUiTest.waitFor(words: String, there: Boolean = true) =
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText(words).fetchSemanticsNodes().isNotEmpty() == there }
}
