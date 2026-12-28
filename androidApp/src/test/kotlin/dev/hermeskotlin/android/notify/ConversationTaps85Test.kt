package dev.hermeskotlin.android.notify

import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import dev.hermeskotlin.android.approvals3.Approvals3Notices
import dev.hermeskotlin.core.approvals3.AgentCallsLog
import dev.hermeskotlin.core.approvals3.Approvals3DeadlineClock
import dev.hermeskotlin.core.approvals3.Approvals3Requests
import dev.hermeskotlin.core.approvals3.Approvals3TimeoutsSource
import dev.hermeskotlin.core.approvals3.Approvals3Waiting
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.chat.ApprovalChoice
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.chat.WatchedChat
import dev.hermeskotlin.core.config.ConfigApi
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.notify3.Notify3Digest
import dev.hermeskotlin.core.phone.CallOutcome
import dev.hermeskotlin.core.phone.CallReason
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class ConversationTaps85Test {
    private val context = RuntimeEnvironment.getApplication()
    private val posted = context.getSystemService(NotificationManager::class.java)
    private val gateway = "https://gateway.test"
    private var selected = gateway
    private val notifications = ChatNotifications(context, currentGateway = { selected })

    private fun approval(id: String) = InputRequest.Approval(id, "command", "Review", null, listOf(ApprovalChoice.Once, ApprovalChoice.Deny))

    private fun assertChat(intent: Intent, profile: String?, owner: String = gateway) {
        assertEquals("same", intent.getStringExtra(ChatNotifications.EXTRA_OPEN_SESSION))
        assertEquals(profile.orEmpty(), intent.getStringExtra(ChatNotifications.EXTRA_OPEN_PROFILE))
        assertTrue(notifications.owns(intent, owner))
        assertFalse(notifications.owns(intent, "https://unrelated.test"))
    }

    private fun assertWatchedTap(intent: Intent, launchScope: Boolean) {
        assertEquals("same", intent.getStringExtra(ChatNotifications.EXTRA_OPEN_SESSION))
        assertEquals(launchScope, intent.hasExtra(ChatNotifications.EXTRA_OPEN_PROFILE))
        if (launchScope) assertEquals("", intent.getStringExtra(ChatNotifications.EXTRA_OPEN_PROFILE))
        assertTrue(notifications.owns(intent, gateway))
    }

    @Test
    fun answeringAWatchedRequestOnlyNamesLaunchWhenKnown() {
        for (launch in listOf(false, true)) {
            val request = approval("answer-$launch")
            val chat = WatchedChat("same", "runtime", "Chat", listOf(request), launchScope = launch)
            assertTrue(notifications.postRequest(chat.storedId, chat.title, request, ring = true, profile = chat.profile, launchScope = chat.launchScope))
            val call = posted.activeNotifications.single { it.tag == request.id }.notification
            val answer = call.actions.map { shadowOf(it.actionIntent).savedIntent }.single { it.hasExtra(ChatNotifications.EXTRA_ANSWERED_CALL) }
            assertWatchedTap(answer, launch)
            assertWatchedTap(assertNotNull(notifications.answer(request.id)), launch)
            notifications.answered(request.id)
        }
    }

    @Test
    fun aWatchedReminderOnlyNamesLaunchWhenKnown() {
        for (launch in listOf(false, true)) {
            val request = approval("reminder-$launch")
            val chat = WatchedChat("same", "runtime", "Chat", listOf(request), launchScope = launch)
            val waiting = Approvals3Waiting(chat.storedId, chat.title, request, chat.profile, gateway)
            withNotices(listOf(waiting), listOf(chat)) {
                advanceUntilIdle()
                val reminder = posted.activeNotifications.single { it.id == Approvals3Notices.REMINDER_ID && it.tag == request.id }
                assertWatchedTap(shadowOf(reminder.notification.contentIntent).savedIntent, launch)
            }
        }
    }

    @Test
    fun answeringFromTheCallScreenKeepsTheRingingRequestsOwner() {
        for (profile in listOf("work", null, "default")) {
            val id = "request-$profile"
            selected = gateway
            assertTrue(notifications.postRequest("same", "Chat", approval(id), ring = true, profile = profile))
            selected = "https://other.test"
            val answer = assertNotNull(notifications.answer(id))
            assertEquals(id, answer.getStringExtra(ChatNotifications.EXTRA_ANSWERED_CALL))
            assertChat(answer, profile)
            notifications.answered(id)
        }
    }

    @Test
    fun collidingRequestIdsCannotRetargetTheFirstAnswerEvenInTheSameChat() {
        fun ring(id: String): PendingIntent {
            assertTrue(notifications.postRequest("same", "Chat", approval(id), ring = true, profile = "work"))
            val call = posted.activeNotifications.single { it.tag == id }.notification
            return call.actions.single { shadowOf(it.actionIntent).savedIntent.hasExtra(ChatNotifications.EXTRA_ANSWERED_CALL) }.actionIntent
        }
        val first = ring("Aa")
        val second = ring("BB")
        assertNotEquals(first, second)
        assertEquals("Aa", shadowOf(first).savedIntent.getStringExtra(ChatNotifications.EXTRA_ANSWERED_CALL))
        assertChat(shadowOf(first).savedIntent, "work")
    }

    @Test
    fun anAnswerWithNoChatDoesNotNameAProfileAndTalkingStillOpensTheCall() {
        notifications.postRequest(null, null, approval("new"), ring = true, profile = "work")
        val answer = assertNotNull(notifications.answer("new"))
        assertFalse(answer.hasExtra(ChatNotifications.EXTRA_OPEN_SESSION))
        assertFalse(answer.hasExtra(ChatNotifications.EXTRA_OPEN_PROFILE))
        notifications.postRequest("same", "Chat", approval("voice"), ring = true, talk = true, profile = "work")
        assertEquals(PhoneCallActivity::class.java.name, notifications.answer("voice")?.component?.className)
    }

    @Test
    fun remindersForTheSameStoredIdKeepEachWaitingChatsProfile() {
        val waiting = listOf("work", null, "default", "Aa", "BB").map { profile ->
            Approvals3Waiting("same", "Chat", approval("request-$profile"), profile, gateway)
        }
        selected = "https://other.test"
        withNotices(waiting) {
            advanceUntilIdle()
            val reminders = posted.activeNotifications.filter { it.id == Approvals3Notices.REMINDER_ID }.associateBy { it.tag }
            for (item in waiting) {
                val tap = reminders.getValue(item.request.id).notification.contentIntent
                assertChat(shadowOf(tap).savedIntent, item.profile)
            }
        }
    }

    @Test
    fun missedCallsKeepTheLoggedProfileAndGatewayEvenIfPostingIsDelayed() = withNotices { notices ->
        fun missed(profile: String?, owner: String): PendingIntent {
            posted.cancelAll()
            notices.agentCallEnded("same", "Chat", CallReason("Question"), profile, owner, CallOutcome.NoAnswer, null)
            runCurrent()
            return posted.activeNotifications.single { it.id == Approvals3Notices.MISSED_ID }.notification.contentIntent
        }
        selected = "https://other.test"
        val launch = missed(null, gateway)
        val named = missed("default", gateway)
        val other = missed("default", selected)
        assertChat(shadowOf(launch).savedIntent, null)
        assertChat(shadowOf(named).savedIntent, "default")
        assertChat(shadowOf(other).savedIntent, "default", selected)
    }

    private fun withNotices(
        waiting: List<Approvals3Waiting> = emptyList(),
        watched: List<WatchedChat> = emptyList(),
        check: TestScope.(Approvals3Notices) -> Unit,
    ) = runTest {
        val store = InMemoryKeyValueStore()
        val cookies = PersistentCookiesStorage(store)
        val client = createHttpClient(MockEngine { error("No gateway calls expected") }, cookies)
        val connection = GatewayConnection(AuthApi(client, cookies), { _, _ -> error("No socket expected") }, backgroundScope)
        val host = ChatHost(connection, SessionsApi(client), backgroundScope)
        val requests = object : Approvals3Requests(null, null) {
            override fun waiting() = waiting
        }
        val clock = Approvals3DeadlineClock()
        val settings = SettingsStore(store, backgroundScope)
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val notices = Approvals3Notices(
                context, settings, notifications, Notify3Gate(context, settings, Notify3Digest(store)), AppVisibility(context),
                requests, clock, Approvals3TimeoutsSource(connection, ConfigApi(client), clock), AgentCallsLog(store),
            )
            notices.start(host, MutableStateFlow(watched.associateBy { it.storedId }))
            runCurrent()
            check(notices)
        } finally {
            Dispatchers.resetMain()
            client.close()
        }
    }
}
