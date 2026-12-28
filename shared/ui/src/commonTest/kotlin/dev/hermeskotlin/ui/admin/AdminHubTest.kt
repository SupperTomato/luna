package dev.hermeskotlin.ui.admin

import dev.hermeskotlin.core.admin.DelegationPresets
import dev.hermeskotlin.core.admin.DelegationPresetsApi
import dev.hermeskotlin.core.admin.EnvKey
import dev.hermeskotlin.core.admin.GatewayHealth
import dev.hermeskotlin.core.admin.HousekeepingApi
import dev.hermeskotlin.core.admin.MaintenanceApi
import dev.hermeskotlin.core.admin.McpAdminApi
import dev.hermeskotlin.core.admin.McpServerInfo
import dev.hermeskotlin.core.admin.MemoryAdminApi
import dev.hermeskotlin.core.admin.MemoryProvider
import dev.hermeskotlin.core.admin.MemoryStatus
import dev.hermeskotlin.core.admin.MessagingAdminApi
import dev.hermeskotlin.core.admin.MessagingPlatform
import dev.hermeskotlin.core.admin.Pairing
import dev.hermeskotlin.core.admin.PairingRequest
import dev.hermeskotlin.core.admin.ProvidersApi
import dev.hermeskotlin.core.admin.SessionStats
import dev.hermeskotlin.core.admin.ShellHook
import dev.hermeskotlin.core.admin.ShellHooks
import dev.hermeskotlin.core.admin.ShellHooksApi
import dev.hermeskotlin.core.admin.SystemStats
import dev.hermeskotlin.core.admin.UpdateCheck
import dev.hermeskotlin.core.admin.WebhookList
import dev.hermeskotlin.core.admin.WebhookSubscription
import dev.hermeskotlin.core.admin.WebhooksApi
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.ui.resources.*
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the first admin page says of a gateway, and how often it asks for it. */
@OptIn(ExperimentalCoroutinesApi::class)
class AdminHubTest {
    private val url = GatewayUrl.parse("https://hermes.fixture.example")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val dispatcher = UnconfinedTestDispatcher()

    /** The paths the gateway was asked for, in order. */
    private val asked = mutableListOf<String>()

    /** What the gateway answers by path; for one it doesn't have, what Hermes says then. */
    private val gateway = mapOf(
        "/api/health" to """{"ok":true,"displayVersion":"0.23.4"}""",
        "/api/system/stats" to """{"system":"Linux","uptime_seconds":1036800}""",
        "/api/hermes/update/check" to """{"behind":0}""",
        "/api/providers/oauth" to """{"providers":[{"id":"sample","name":"Sample","status":{"logged_in":true}}]}""",
        "/api/pairing" to """{"pending":[]}""",
        "/api/messaging/platforms" to """{"platforms":[]}""",
        "/api/env" to """{"SAMPLE_KEY":{"is_set":true},"OTHER_KEY":{"is_set":false}}""",
        "/api/mcp/servers" to """{"servers":[{"name":"sample-files","enabled":true}]}""",
        "/api/webhooks" to """{"enabled":false}""",
        "/api/ops/hooks" to """{"hooks":[]}""",
        "/api/memory" to """{"active":""}""",
        "/api/sessions/stats" to """{"total":3,"archived":1}""",
    )

    /** What the gateway answers everything with instead, while it isn't well. */
    private var refusal: HttpStatusCode? = null

    private val report = run {
        val config = MockEngineConfig()
        // Answers on the test's dispatcher, so no request is still finishing on another thread when a test ends.
        config.dispatcher = dispatcher
        config.addHandler { request ->
            val path = request.url.encodedPath
            asked += path
            val refused = refusal
            val answer = gateway[path]
            when {
                refused != null -> respond("""{"detail":"sample refusal"}""", refused, json)
                answer != null -> respond(answer, HttpStatusCode.OK, json)
                else -> respond("""{"detail":"No such API endpoint"}""", HttpStatusCode.NotFound, json)
            }
        }
        val client = createHttpClient(MockEngine(config))
        AdminReport(
            HubRoutes(
                MaintenanceApi(client), ProvidersApi(client), McpAdminApi(client), MessagingAdminApi(client), WebhooksApi(client),
                ShellHooksApi(client), MemoryAdminApi(client), HousekeepingApi(client), DelegationPresetsApi(client),
            ),
        )
    }

    @Test
    fun eachPartIsAskedForOnceAndThenOnlyTheOneThatWasOpen() = runTest(dispatcher) {
        assertTrue(report.awaits(AdminSection.Keys))
        assertTrue(report.read(url, null))
        assertEquals(asked.distinct(), asked)
        assertEquals("0.23.4", report.health?.displayVersion)
        assertEquals(HubLine(plain(Res.string.moon_admin_state_up_to_date)), report.line(AdminSection.Maintenance))
        assertEquals(HubLine(counted(Res.plurals.moon_admin_state_keys, 1)), report.line(AdminSection.Keys))
        for (part in HubStated) assertFalse(report.awaits(part), "$part")
        assertFalse(report.reading)

        asked.clear()
        assertTrue(report.read(url, null))
        assertEquals(emptyList(), asked)

        report.forget(AdminSection.Webhooks)
        // The console has no state to ask for.
        report.forget(AdminSection.Console)
        assertTrue(report.read(url, null))
        assertEquals(listOf("/api/webhooks"), asked)
    }

    @Test
    fun aPartTheGatewayDoesntHaveSaysNothing() = runTest(dispatcher) {
        report.read(url, null)
        assertTrue(asked.any { it.endsWith("/presets") })
        assertNull(report.line(AdminSection.Presets))
        assertFalse(report.awaits(AdminSection.Presets))
        // Nor does one that has no state at all.
        assertNull(report.line(AdminSection.Files))
        assertFalse(report.awaits(AdminSection.Files))
    }

    @Test
    fun aGatewayThatIsntWellIsAskedNothingMoreUntilTheNextTry() = runTest(dispatcher) {
        refusal = HttpStatusCode.ServiceUnavailable
        assertTrue(report.read(url, null))
        assertIs<ApiResult.Unavailable>(report.trouble)
        assertEquals(listOf("/api/health"), asked)
        // The rows don't wait for what won't come.
        assertFalse(report.awaits(AdminSection.Keys))
        assertFalse(report.reading)

        refusal = null
        assertTrue(report.read(url, null))
        assertNull(report.trouble)
        assertNotNull(report.line(AdminSection.Keys))
    }

    @Test
    fun anEndedSignInIsToldApartFromAGatewayThatIsntWell() = runTest(dispatcher) {
        refusal = HttpStatusCode.Unauthorized
        assertFalse(report.read(url, null))
        assertNull(report.trouble)
    }

    @Test
    fun theSentenceSaysWhatIsShortBeforeHowLongItHasBeenUp() {
        val well = GatewayHealth(ok = true)
        fun stats(memory: Double = 40.0, disk: Double = 40.0, seconds: Long? = 12 * 86_400L + 5) =
            SystemStats(uptimeSeconds = seconds, memory = SystemStats.Usage(percent = memory), disk = SystemStats.Usage(percent = disk))
        assertEquals(plain(Res.string.moon_admin_well), hubSentence(well, null))
        assertEquals(plain(Res.string.moon_admin_well), hubSentence(well, stats(seconds = 30L)))
        assertEquals(counted(Res.plurals.moon_admin_well_minutes, 5), hubSentence(well, stats(seconds = 300L)))
        assertEquals(counted(Res.plurals.moon_admin_well_hours, 23), hubSentence(well, stats(seconds = 86_399L)))
        assertEquals(counted(Res.plurals.moon_admin_well_days, 12), hubSentence(well, stats()))
        assertEquals(plain(Res.string.moon_admin_memory_full), hubSentence(well, stats(memory = 95.0)))
        assertEquals(plain(Res.string.moon_admin_disk_full), hubSentence(well, stats(disk = 95.0)))
        assertEquals(plain(Res.string.moon_admin_both_full), hubSentence(well, stats(memory = 95.0, disk = 95.0)))
        assertEquals(plain(Res.string.moon_admin_unwell), hubSentence(GatewayHealth(ok = false), stats(memory = 95.0)))
    }

    @Test
    fun howFullAThingIsComesFromItsFiguresWhereTheHostGivesNoShare() {
        assertEquals(0.25f, SystemStats.Usage(total = 400, used = 100).share)
        assertEquals(0.5f, SystemStats.Usage(total = 400, used = 100, percent = 50.0).share)
        assertNull(SystemStats.Usage().share)
    }

    @Test
    fun whoWaitsToBeLetInComesBeforeAPlatformThatCantConnect() {
        val connected = MessagingPlatform(id = "a", name = "Sample chat", enabled = true, state = "connected")
        val failed = MessagingPlatform(id = "b", name = "Sample mail", enabled = true, state = "startup_failed")
        val off = MessagingPlatform(id = "c", name = "Sample wall", errorMessage = "from before it was turned off")
        val waiting = Pairing(pending = listOf(PairingRequest(userId = "u1")))
        assertEquals(HubLine(counted(Res.plurals.moon_admin_state_pairing, 1), HubMood.Waits), messagingLine(listOf(connected, failed), waiting))
        assertEquals(HubLine(plain(Res.string.moon_admin_state_platform_failed, "Sample mail"), HubMood.Failed), messagingLine(listOf(connected, failed), Pairing()))
        assertEquals(HubLine(counted(Res.plurals.moon_admin_state_platforms, 1)), messagingLine(listOf(connected, off), null))
        assertEquals(HubLine(counted(Res.plurals.moon_admin_state_platforms_on, 1)), messagingLine(listOf(connected.copy(state = "starting")), null))
        assertEquals(HubLine(plain(Res.string.moon_admin_state_no_platform)), messagingLine(listOf(off), null))
    }

    @Test
    fun aHookThatWaitsForAnOkComesBeforeOneThatCantRun() {
        val runs = ShellHook(event = "on_session_end", command = "sample.sh", allowed = true, executable = true)
        assertEquals(HubLine(plain(Res.string.moon_admin_state_none)), hooksLine(ShellHooks()))
        assertEquals(HubLine(counted(Res.plurals.moon_admin_state_hooks, 1)), hooksLine(ShellHooks(listOf(runs))))
        assertEquals(HubLine(counted(Res.plurals.moon_admin_state_hooks_broken, 1), HubMood.Failed), hooksLine(ShellHooks(listOf(runs, runs.copy(executable = false)))))
        assertEquals(
            HubLine(counted(Res.plurals.moon_admin_state_hooks_unapproved, 1), HubMood.Waits),
            hooksLine(ShellHooks(listOf(runs.copy(allowed = false), runs.copy(executable = false)))),
        )
    }

    @Test
    fun theOtherPartsSayWhatStateTheyAreIn() {
        assertEquals(HubLine(plain(Res.string.moon_admin_state_update_ready)), updateLine(UpdateCheck(behind = 4, updateAvailable = true)))
        // A check that couldn't tell claims nothing.
        assertEquals(emptyList(), updateLine(UpdateCheck(behind = null)).parts)
        assertEquals(HubLine(plain(Res.string.moon_admin_state_none_signed_in)), providersLine(emptyList()))
        // A messaging platform's key is the platform's to count.
        assertEquals(HubLine(plain(Res.string.moon_admin_state_no_keys)), keysLine(listOf(EnvKey(name = "SAMPLE_BOT_TOKEN", isSet = true, channelManaged = true))))
        assertEquals(
            HubLine(listOf(counted(Res.plurals.moon_admin_state_servers, 2), counted(Res.plurals.moon_admin_state_off, 1))),
            toolServersLine(listOf(McpServerInfo("a"), McpServerInfo("b"), McpServerInfo("c", enabled = false))),
        )
        assertEquals(HubLine(plain(Res.string.gwa3_off)), webhooksLine(WebhookList(subscriptions = listOf(WebhookSubscription("sample")))))
        assertEquals(HubLine(counted(Res.plurals.moon_admin_state_subscriptions, 1)), webhooksLine(WebhookList(enabled = true, subscriptions = listOf(WebhookSubscription("sample")))))
        assertEquals(HubLine(plain(Res.string.gwadmin_memory_builtin)), memoryLine(MemoryStatus()))
        assertEquals(HubLine(plain(Res.string.moon_admin_state_memory, "sample")), memoryLine(MemoryStatus(active = "sample", providers = listOf(MemoryProvider("sample", status = "ready")))))
        assertEquals(
            HubLine(plain(Res.string.moon_admin_state_memory_unready, "sample"), HubMood.Failed),
            memoryLine(MemoryStatus(active = "sample", providers = listOf(MemoryProvider("sample", status = "missing")))),
        )
        assertEquals(HubLine(plain(Res.string.moon_admin_state_preset, "fast")), presetsLine(DelegationPresets(listOf("fast", "thorough"), active = "fast")))
        assertEquals(HubLine(counted(Res.plurals.moon_admin_state_presets, 2)), presetsLine(DelegationPresets(listOf("fast", "thorough"))))
        assertEquals(HubLine(counted(Res.plurals.moon_admin_state_chats, 3)), chatsLine(SessionStats(total = 3)))
        assertEquals(HubLine(listOf(counted(Res.plurals.moon_admin_state_chats, 3), counted(Res.plurals.moon_admin_state_archived, 1))), chatsLine(SessionStats(total = 3, archived = 1)))
    }

    private fun plain(words: StringResource, vararg args: Any) = HubWords(words, args = args.toList())

    private fun counted(words: PluralStringResource, count: Int) = HubWords(many = words, count = count, args = listOf(count))
}
