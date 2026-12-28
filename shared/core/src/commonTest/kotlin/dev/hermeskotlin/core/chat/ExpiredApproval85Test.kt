package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.sessions.SessionsApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ExpiredApproval85Test {
    private val proposal = """{"kind":"command_patterns","scope":"profile","pattern_keys":["recursive delete"]}"""
    private val fields = """"request_id":"queue-7","choices":["once","session","always","deny"],"allow_permanent":true,"rule_proposal":$proposal"""

    private fun frame(extra: String = fields, id: String = "srq-4") =
        """{"jsonrpc":"2.0","id":"$id","method":"approval","params":{"session_id":"rt","command":"example","description":"Review",$extra}}"""

    private fun cancel(reason: String = "timeout", id: String = "srq-4", session: String = "rt") =
        event("request.cancel", session, """{"id":"$id","method":"approval","reason":"$reason"}""")

    private suspend fun TestScope.open(
        profile: String? = "work",
        resume: String = """{"session_id":"rt","running":true}""",
        authority: Boolean = false,
        save: (FakeGateway.Call) -> String? = { """{"status":"saved","pattern_keys":["recursive delete"]}""" },
    ): Pair<FakeGateway, ChatSession> {
        val gw = FakeGateway(backgroundScope).apply {
            ready = { if (authority) event("gateway.ready", payload = """{"session_authority":true}""") else FakeGateway.QUIET_READY }
            answer = { call ->
                when (call.method) {
                    "session.resume" -> resume
                    "approval.save_rule" -> save(call)
                    else -> "{}"
                }
            }
            http = { json("""{"session_id":"stored","messages":[]}""") }
            start()
        }
        val chat = ChatSession(FakeGateway.URL, "stored", "Example", gw.connection, SessionsApi(gw.client), backgroundScope, profile)
        chat.start()
        chat.state.first { it.runtimeSessionId == "rt" }
        return gw to chat
    }

    @Test
    fun aLateConfirmationCannotAnswerTheExpiredRequest() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open()
        gw.socket.push(frame())
        val live = chat.state.first { it.inputRequests.isNotEmpty() }.inputRequests.single()
        gw.socket.push(cancel())
        chat.state.first { it.inputRequests.isEmpty() }

        assertFalse(chat.answer(live, InputAnswers.approval(ApprovalChoice.Always)))
        assertTrue(gw.sent.none { it["id"] == JsonPrimitive("srq-4") })
        assertTrue(gw.sent("approval.save_rule").isEmpty())
    }

    @Test
    fun onlyConfirmedFutureRuleUsesTheQueueIdAndOriginalRuntimeAndProfile() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open()
        gw.socket.push(frame())
        chat.state.first { it.inputRequests.isNotEmpty() }
        assertTrue(chat.state.value.expiredApprovals.isEmpty())
        gw.socket.push(cancel())
        val card = chat.state.first { it.inputRequests.isEmpty() }.expiredApprovals.single()
        assertEquals(listOf("recursive delete"), card.patternKeys)
        assertEquals("work", card.profile)
        assertTrue(gw.sent("approval.save_rule").isEmpty())
        chat.saveApprovalRule(card, confirmed = false)
        assertTrue(gw.sent("approval.save_rule").isEmpty())
        chat.saveApprovalRule(card, confirmed = true)
        assertEquals(ApprovalRuleStatus.Saved, chat.state.value.expiredApprovals.single().status)
        val params = gw.sent("approval.save_rule").single().getValue("params").jsonObject
        assertEquals(mapOf("session_id" to JsonPrimitive("rt"), "profile" to JsonPrimitive("work"), "request_id" to JsonPrimitive("queue-7")), params.toMap())
        assertTrue(gw.sent("approval.respond").isEmpty())
        assertTrue(gw.sent("prompt.submit").isEmpty())
        assertTrue(gw.sent("config.set").isEmpty())
        assertTrue(gw.sent.none { it["id"] == JsonPrimitive("srq-4") })
    }

    private suspend fun expire(gw: FakeGateway, chat: ChatSession, params: String = fields): ExpiredApproval {
        gw.socket.push(frame(params))
        chat.state.first { it.inputRequests.isNotEmpty() }
        gw.socket.push(cancel())
        return chat.state.first { it.inputRequests.isEmpty() }.expiredApprovals.single()
    }

    @Test
    fun aProposalCannotBeInferredFromTheCommandOrPartialOrContradictoryData() {
        fun parse(params: String): InputRequest.Approval {
            val obj = HermesJson.parseToJsonElement(frame(params)).jsonObject.getValue("params").jsonObject
            return InputRequest.parse("srq-4", "approval", obj) as InputRequest.Approval
        }
        val invalid = listOf(
            """"request_id":"queue-7","pattern_keys":["recursive delete"],"choices":["once","always","deny"]""",
            fields.replace("queue-7", " "), fields.replace("request_id", "prompt_id"),
            fields.replace("command_patterns", "command"), fields.replace("profile", "session"),
            fields.replace("[\"recursive delete\"]", "[]"), fields.replace("recursive delete", " "),
            fields.replace("[\"recursive delete\"]", "[\"recursive delete\",3]"),
            fields.replace("always", "once"), fields.replace("choices", "ignored"),
            fields.replace("allow_permanent", "ignored"), fields.replace("true", "false"),
            fields.replace("true", "null"), fields.replace("true", "\"true\""),
            fields.replace("recursive delete", "first\",\"first"),
            """$fields,"allow_session":false""", """$fields,"smart_denied":true""", """$fields,"kind":"schedule"""",
            """$fields,"kind":"access"""", """$fields,"kind":"network"""", """$fields,"kind":"plugin"""",
        )
        for (params in invalid) assertNull(parse(params).ruleProposal, params)
        assertEquals(listOf("recursive delete"), parse(fields).ruleProposal?.patternKeys)
    }

    @Test
    fun noOfferOnAnotherSessionsCancelAResolutionAnInterruptOrCanonicalSettlement() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open()
        for (reason in listOf("resolved", "interrupted", "shutdown", "session_closed")) {
            val id = "srq-$reason"
            gw.socket.push(frame(id = id))
            chat.state.first { it.inputRequests.isNotEmpty() }
            gw.socket.push(cancel(id = id, session = "other"))
            gw.socket.push(cancel(id = "queue-7"))
            runCurrent()
            assertEquals(id, chat.state.value.inputRequests.single().id)
            gw.socket.push(cancel(reason, id))
            assertTrue(chat.state.first { it.inputRequests.isEmpty() }.expiredApprovals.isEmpty())
        }
        gw.socket.push(event("approval.request", "rt", """{"prompt_id":"p","execution_generation":2,$fields}"""))
        val canonical = chat.state.first { it.inputRequests.isNotEmpty() }.inputRequests.single()
        assertNull((canonical as InputRequest.Approval).ruleProposal)
        gw.socket.push(event("approval.settled", "rt", """{"prompt_id":"p","execution_generation":2}"""))
        assertTrue(chat.state.first { it.inputRequests.isEmpty() }.expiredApprovals.isEmpty())
        assertFalse(chat.answer(canonical, InputAnswers.approval(ApprovalChoice.Once)))
        assertTrue(gw.sent("approval.respond").isEmpty())
        assertTrue(gw.sent("approval.save_rule").isEmpty())
    }

    @Test
    fun aRestoredServerRequestCanExpireAndTheLaunchProfileIsNotInvented() = runTest(timeout = 5.seconds) {
        val resume = """{"session_id":"rt","running":true,"open_requests":[${frame()}]}"""
        val (gw, chat) = open(profile = null, resume = resume)
        gw.socket.push(cancel())
        val card = chat.state.first { it.inputRequests.isEmpty() }.expiredApprovals.single()
        gw.socket.push(event("message.complete", "rt"))
        chat.state.first { !it.running }
        chat.saveApprovalRule(card, true)
        assertEquals(setOf("session_id", "request_id"), gw.sent("approval.save_rule").single().getValue("params").jsonObject.keys)
    }

    @Test
    fun ineligibleAndUnsupportedNeverFallBackToAnAnswerOrAConfigWrite() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open()
        val missing = expire(gw, chat, """"request_id":"q","pattern_key":"recursive delete"""")
        assertEquals(ApprovalRuleStatus.NoRule, missing.status)
        chat.saveApprovalRule(missing, true)
        assertTrue(gw.sent("approval.save_rule").isEmpty())
        val (authority, canonical) = open(authority = true)
        val unsupported = expire(authority, canonical)
        assertEquals(ApprovalRuleStatus.Unsupported, unsupported.status)
        canonical.saveApprovalRule(unsupported, true)
        assertTrue(authority.sent("approval.save_rule").isEmpty())
        val (old, legacy) = open { it.error(-32601) }
        val offered = expire(old, legacy)
        val before = old.sent.size
        legacy.saveApprovalRule(offered, true)
        val refusal = legacy.state.value.expiredApprovals.single()
        assertEquals(ApprovalRuleStatus.Unsupported, refusal.status)
        legacy.saveApprovalRule(refusal, true)
        assertEquals(1, old.sent("approval.save_rule").size)
        assertEquals(before + 1, old.sent.size)
    }

    @Test
    fun onlyAnExplicitNotSavedIsRetryableAfterFreshConfirmation() = runTest(timeout = 5.seconds) {
        val cases = mapOf(
            "saved" to ApprovalRuleStatus.Saved, "already_covered" to ApprovalRuleStatus.AlreadyCovered,
            "already_saved" to ApprovalRuleStatus.AlreadySaved, "pending" to ApprovalRuleStatus.Pending,
            "unknown" to ApprovalRuleStatus.Unknown, "not_allowed" to ApprovalRuleStatus.NotAllowed,
            "profile_gone" to ApprovalRuleStatus.ProfileGone, "not_saved" to ApprovalRuleStatus.NotSaved,
            "other" to ApprovalRuleStatus.Unconfirmed,
        )
        for ((status, expected) in cases) {
            val (gw, chat) = open { """{"status":"$status"}""" }
            val first = expire(gw, chat)
            chat.saveApprovalRule(first, true)
            val next = chat.state.value.expiredApprovals.single()
            assertEquals(expected, next.status)
            chat.saveApprovalRule(first, true)
            chat.saveApprovalRule(next, false)
            assertEquals(1, gw.sent("approval.save_rule").size)
            chat.saveApprovalRule(next, true)
            assertEquals(if (status == "not_saved") 2 else 1, gw.sent("approval.save_rule").size)
        }
    }

    @Test
    fun aLostOrInconsistentReceiptIsNotSuccessAndDoesNotRetry() = runTest(timeout = 5.seconds) {
        for (reply in listOf(null, "{}", """{"status":"saved","pattern_keys":["other"]}""")) {
            val (gw, chat) = open { reply }
            chat.saveApprovalRule(expire(gw, chat), true)
            val ended = chat.state.value.expiredApprovals.single()
            assertEquals(ApprovalRuleStatus.Unconfirmed, ended.status)
            chat.saveApprovalRule(ended, true)
            assertEquals(1, gw.sent("approval.save_rule").size)
        }
    }

    @Test
    fun staleForeignDismissedAndDoubleClicksAreInertEvenWhenTheReceiptArrivesLate() = runTest(timeout = 5.seconds) {
        lateinit var call: FakeGateway.Call
        val (gw, chat) = open { call = it; null }
        val card = expire(gw, chat)
        val (other, second) = open(profile = "personal")
        val own = expire(other, second)
        second.saveApprovalRule(card, true)
        second.dismissExpiredApproval(own)
        second.saveApprovalRule(own, true)
        assertTrue(other.sent("approval.save_rule").isEmpty())
        val first = async { chat.saveApprovalRule(card, true) }
        runCurrent()
        val sending = chat.state.value.expiredApprovals.single()
        assertEquals(ApprovalRuleStatus.Saving, sending.status)
        chat.saveApprovalRule(card, true)
        chat.saveApprovalRule(sending, true)
        assertEquals(1, gw.sent("approval.save_rule").size)
        chat.dismissExpiredApproval(sending)
        call.socket.push(call.reply("""{"status":"saved"}"""))
        first.await()
        assertTrue(chat.state.value.expiredApprovals.isEmpty())
        gw.socket.push(frame())
        gw.socket.push(cancel())
        runCurrent()
        assertTrue(chat.state.value.expiredApprovals.isEmpty())
        assertTrue(chat.state.value.inputRequests.isEmpty())
    }

    @Test
    fun aSecondFrameCannotBringBackASpentRuleEvenIfItsCancellationArrivesFirst() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open()
        chat.saveApprovalRule(expire(gw, chat), true)
        chat.dismissExpiredApproval(chat.state.value.expiredApprovals.single())
        gw.socket.push(cancel(id = "srq-late"))
        runCurrent()
        gw.socket.push(frame(id = "srq-late"))
        runCurrent()
        assertTrue(chat.state.value.inputRequests.isEmpty())
        assertTrue(chat.state.value.expiredApprovals.isEmpty())
        assertEquals(1, gw.sent("approval.save_rule").size)
    }

    @Test
    fun aDifferentProfileOrRuntimeOrAStoppedChatCannotSave() = runTest(timeout = 5.seconds) {
        for (foreign in listOf(frame("""$fields,"profile":"personal""""), frame().replace("\"rt\"", "\"other\""))) {
            val (gw, chat) = open(resume = """{"session_id":"rt","running":true,"open_requests":[$foreign]}""")
            gw.socket.push(cancel())
            runCurrent()
            assertTrue(chat.state.value.expiredApprovals.none { it.canSave })
            assertTrue(gw.sent("approval.save_rule").isEmpty())
        }
        val (gw, chat) = open()
        val card = expire(gw, chat)
        val (second, sameProfile) = open()
        expire(second, sameProfile)
        sameProfile.saveApprovalRule(card, true)
        assertTrue(second.sent("approval.save_rule").isEmpty())
        chat.stop()
        chat.saveApprovalRule(card, true)
        assertTrue(gw.sent("approval.save_rule").isEmpty())
    }

    @Test
    fun aLiveApprovalStillWorksBesideAnExpiredOneAndServerRejectionHasNoFallback() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open { it.error(4001) }
        gw.socket.push(frame())
        gw.socket.push(frame(fields.replace("queue-7", "queue-8"), "srq-5"))
        chat.state.first { it.inputRequests.size == 2 }
        gw.socket.push(cancel())
        val state = chat.state.first { it.expiredApprovals.isNotEmpty() }
        val live = state.inputRequests.single()
        assertEquals("srq-5", live.id)
        assertTrue(chat.answer(live, InputAnswers.approval(ApprovalChoice.Deny)))
        assertTrue(gw.sent.any { it["id"] == JsonPrimitive("srq-5") })
        assertTrue(gw.sent.none { it["id"] == JsonPrimitive("srq-4") })
        val before = gw.sent.size
        chat.saveApprovalRule(state.expiredApprovals.single(), true)
        val ended = chat.state.value.expiredApprovals.single()
        assertEquals(ApprovalRuleStatus.Rejected, ended.status)
        assertFalse(ended.canSave)
        assertEquals(before + 1, gw.sent.size)
    }

    private fun snapshot(open: String, runtime: String = "rt") =
        """{"session_id":"$runtime","running":true,"open_requests":[$open]}"""

    private suspend fun reconnect(gw: FakeGateway, chat: ChatSession, snapshot: String) {
        val old = gw.socket
        gw.answer = { if (it.method == "session.resume") snapshot else "{}" }
        old.serverClose(1006)
        chat.state.first { it.runtimeSessionId == null }
        chat.state.first { it.runtimeSessionId != null && gw.socket !== old }
    }

    @Test
    fun anExplicitTapDuringOrAfterResumeOnlyAnswersTheSameOpenApprovalOnce() = runTest(timeout = 5.seconds) {
        for (during in listOf(true, false)) {
            val (gw, chat) = open()
            val old = gw.socket
            old.push(frame())
            val shown = chat.state.first { it.inputRequests.isNotEmpty() }.inputRequests.single()
            val resume = CompletableDeferred<FakeGateway.Call>()
            gw.answer = { if (it.method == "session.resume") { resume.complete(it); null } else "{}" }
            old.serverClose(1006)
            val call = resume.await()
            val answer = InputAnswers.approval(if (during) ApprovalChoice.Once else ApprovalChoice.Deny)
            val tap = if (during) async { chat.answer(shown, answer) } else null
            runCurrent()
            assertFalse(tap?.isCompleted == true)
            assertTrue(gw.sent.none { it["id"] == JsonPrimitive("srq-4") })
            call.socket.push(call.reply(snapshot(frame())))
            chat.state.first { it.runtimeSessionId == "rt" }
            if (!during) assertTrue(gw.sent.none { it["id"] == JsonPrimitive("srq-4") })
            assertTrue(tap?.await() ?: chat.answer(shown, answer))
            assertFalse(chat.answer(shown, answer))
            assertEquals(answer, call.socket.sent.value.single { it["id"] == JsonPrimitive("srq-4") }["result"])
            assertTrue(gw.sent("approval.save_rule").isEmpty())
        }
    }

    @Test
    fun missingChangedForeignOrReusedApprovalsCannotInheritATap() = runTest(timeout = 5.seconds) {
        val original = frame(""""request_id":"queue-7"""") // No rule proposal: the queue id still matters.
        for (reply in listOf(
            snapshot(""), snapshot(original.replace("example", "different")),
            snapshot("$original,${original.replace("example", "different")}"),
            snapshot(original.replace("queue-7", "queue-8")), snapshot(original.replace("rt", "other"), "other"),
            snapshot(frame(""""request_id":"queue-7","profile":"personal"""")),
        )) {
            val (gw, chat) = open()
            gw.socket.push(original)
            val shown = chat.state.first { it.inputRequests.isNotEmpty() }.inputRequests.single()
            reconnect(gw, chat, reply)
            assertFalse(chat.answer(shown, InputAnswers.approval(ApprovalChoice.Once)))
            reconnect(gw, chat, snapshot(original))
            assertFalse(chat.answer(shown, InputAnswers.approval(ApprovalChoice.Once)))
            assertTrue(gw.sent.none { it["id"] == JsonPrimitive("srq-4") })
            assertTrue(gw.sent("approval.save_rule").isEmpty())
        }
    }

    @Test
    fun aWithdrawalDuringResumeWinsOverTheSnapshotAndTheWaitingTap() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open()
        gw.socket.push(frame())
        val shown = chat.state.first { it.inputRequests.isNotEmpty() }.inputRequests.single()
        val resume = CompletableDeferred<FakeGateway.Call>()
        gw.answer = { if (it.method == "session.resume") { resume.complete(it); null } else "{}" }
        gw.socket.serverClose(1006)
        val call = resume.await()
        val tap = async { chat.answer(shown, InputAnswers.approval(ApprovalChoice.Once)) }
        runCurrent()
        call.socket.push(cancel())
        call.socket.push(call.reply(snapshot(frame())))
        assertFalse(tap.await())
        assertTrue(gw.sent.none { it["id"] == JsonPrimitive("srq-4") })
        assertTrue(gw.sent("approval.save_rule").isEmpty())
    }

    @Test
    fun aTimeoutCannotBeUndoneByResumeOrByAnIdenticalLateFrame() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open()
        gw.socket.push(frame())
        val shown = chat.state.first { it.inputRequests.isNotEmpty() }.inputRequests.single()
        gw.socket.push(cancel())
        chat.state.first { it.inputRequests.isEmpty() }
        reconnect(gw, chat, snapshot(frame()))
        gw.socket.push(frame())
        runCurrent()
        assertTrue(chat.state.value.inputRequests.isEmpty())
        assertFalse(chat.answer(shown, InputAnswers.approval(ApprovalChoice.Once)))
        assertTrue(chat.state.value.expiredApprovals.isEmpty())
        assertTrue(gw.sent.none { it["id"] == JsonPrimitive("srq-4") })
    }

    @Test
    fun aLinkLostDuringSaveLeavesOneDismissibleUnconfirmedResultAndNeverRetries() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open { null }
        val offered = expire(gw, chat)
        val saving = async { chat.saveApprovalRule(offered, true) }
        runCurrent()
        assertEquals(ApprovalRuleStatus.Saving, chat.state.value.expiredApprovals.single().status)
        reconnect(gw, chat, snapshot(""))
        saving.await()
        val card = chat.state.value.expiredApprovals.single()
        assertEquals(ApprovalRuleStatus.Unconfirmed, card.status)
        assertFalse(card.canSave)
        chat.saveApprovalRule(offered, true)
        chat.saveApprovalRule(card, true)
        reconnect(gw, chat, snapshot(frame(id = "srq-new")))
        assertTrue(chat.state.value.inputRequests.isEmpty())
        assertEquals(card, chat.state.value.expiredApprovals.single())
        assertEquals(1, gw.sent("approval.save_rule").size)
        chat.dismissExpiredApproval(card)
        assertTrue(chat.state.value.expiredApprovals.isEmpty())
    }

    @Test
    fun aFastWithdrawalCannotLeaveALiveCardAndAReconnectCannotReuseItsOffer() = runTest(timeout = 5.seconds) {
        val (gw, chat) = open()
        gw.socket.push(frame())
        gw.socket.push(cancel())
        runCurrent()
        assertTrue(chat.state.value.inputRequests.isEmpty())
        val card = chat.state.value.expiredApprovals.single()
        val socket = gw.socket
        socket.serverClose(1006)
        chat.state.first { it.runtimeSessionId == null }
        chat.state.first { it.runtimeSessionId == "rt" && gw.socket !== socket }
        assertTrue(chat.state.value.expiredApprovals.isEmpty())
        chat.saveApprovalRule(card, true)
        assertTrue(gw.sent("approval.save_rule").isEmpty())
    }
}
