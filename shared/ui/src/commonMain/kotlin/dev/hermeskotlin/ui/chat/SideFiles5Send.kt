package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.chat.SideFiles5Outcome
import dev.hermeskotlin.core.slash.SlashCommand
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.getString

/** The question of a `/btw` draft (typed with files staged), or null when the draft is anything else. */
internal fun sideFiles5Question(text: String): String? {
    val command = SlashCommand.parse(text.trim()) ?: return null
    return command.arg.trim().takeIf { command.name.equals("btw", ignoreCase = true) && it.isNotEmpty() }
}

/** What to tell the user when a side question with files didn't go, or null when it went. */
internal suspend fun sideFiles5Failure(outcome: SideFiles5Outcome): String? = when (outcome) {
    SideFiles5Outcome.Sent -> null
    SideFiles5Outcome.Refused -> getString(Res.string.chat5_side_files_refused)
    is SideFiles5Outcome.Failed -> getString(Res.string.chat5_side_files_failed, outcome.message)
}
