package dev.hermeskotlin.ui.memorybots

import dev.hermeskotlin.core.memorybots.PendingOrigin
import dev.hermeskotlin.core.memorybots.PendingSubsystem
import dev.hermeskotlin.core.memorybots.PendingWrite
import dev.hermeskotlin.core.memorybots.PendingWriteKind
import dev.hermeskotlin.ui.resources.*
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a write that waits for a yes says it would do. */
class PendingWritesPageTest {
    private fun write(subsystem: PendingSubsystem, kind: PendingWriteKind) =
        PendingWrite(subsystem, id = "a1b2", kind = kind, origin = PendingOrigin.Chat, target = null, summary = "The studio is closed on Mondays")

    @Test
    fun aMemoryIsAddedChangedOrRemoved() {
        assertEquals(Res.string.moon_people_pending_adds, whatItDoes(write(PendingSubsystem.Memory, PendingWriteKind.Add)))
        assertEquals(Res.string.moon_people_pending_changes, whatItDoes(write(PendingSubsystem.Memory, PendingWriteKind.Replace)))
        assertEquals(Res.string.moon_people_pending_removes, whatItDoes(write(PendingSubsystem.Memory, PendingWriteKind.Remove)))
    }

    @Test
    fun aSkillThatGoesIsNotSaidToChange() {
        assertEquals(Res.string.moon_people_pending_skill, whatItDoes(write(PendingSubsystem.Skills, PendingWriteKind.Skill)))
        assertEquals(Res.string.moon_people_pending_skill_gone, whatItDoes(write(PendingSubsystem.Skills, PendingWriteKind.Remove)))
    }
}
