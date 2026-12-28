package dev.hermeskotlin.ui.settings

import androidx.compose.ui.graphics.vector.ImageVector
import dev.hermeskotlin.designsystem.icons.Car
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource

/*
 * Settings › Phone tools › Car data (B3-7): its name, what it shares and its icon by its switch (PhoneTools3Settings.kt
 * calls these with one line each). Off like every phone tool; turning it on asks for Android Auto's car data
 * permissions (Vehicle5Permissions.android.kt).
 */

internal fun vehicle5TitleRes(tool: PhoneTool): StringResource? = if (tool == PhoneTool.Vehicle) Res.string.hf5_vehicle_title else null

internal fun vehicle5DetailRes(tool: PhoneTool): StringResource? = if (tool == PhoneTool.Vehicle) Res.string.hf5_vehicle_detail else null

internal fun vehicle5Icon(tool: PhoneTool): ImageVector? = if (tool == PhoneTool.Vehicle) Glyphs.Car else null

/** What the page says while the tool lacks Android Auto's car data permissions. */
internal fun vehicle5NeedText(tool: PhoneTool): StringResource? = if (tool == PhoneTool.Vehicle) Res.string.hf5_vehicle_need else null
