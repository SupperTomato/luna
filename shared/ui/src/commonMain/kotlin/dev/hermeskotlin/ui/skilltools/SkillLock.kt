package dev.hermeskotlin.ui.skilltools

import androidx.compose.runtime.Composable
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.moon_skills_keep
import dev.hermeskotlin.ui.resources.moon_skills_keep_detail
import dev.hermeskotlin.ui.settings.SwitchRow
import org.jetbrains.compose.resources.stringResource

/** A skill's lock on its page. On, Hermes leaves the skill as it is; otherwise it may improve it while it works. */
@Composable
internal fun SkillLockRow(locked: Boolean, onLocked: (Boolean) -> Unit) =
    SwitchRow(stringResource(Res.string.moon_skills_keep), stringResource(Res.string.moon_skills_keep_detail), locked, onLocked)
