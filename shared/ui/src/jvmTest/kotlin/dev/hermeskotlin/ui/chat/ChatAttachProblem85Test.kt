package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.ui.resources.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChatAttachProblem85Test {
    @Test
    fun handlesBareAuthorityRefusalsWithoutSwallowingGatewayDetails() {
        assertEquals(Res.string.attach85_missing, attachmentProblemLabel("not_found"))
        assertEquals(Res.string.attach85_profile, attachmentProblemLabel("profile_mismatch"))
        assertEquals(Res.string.attach85_denied, attachmentProblemLabel("permission_denied"))
        assertNull(attachmentProblemLabel("It was not_found in the copied folder."))
        assertNull(attachmentProblemLabel("Connection timed out"))
    }
}
