package dev.hermeskotlin.designsystem.components

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import dev.hermeskotlin.designsystem.R
import java.lang.ref.SoftReference
import java.util.concurrent.ConcurrentHashMap

private val decoded = ConcurrentHashMap<String, SoftReference<ImageBitmap>>()

@Composable
internal actual fun rememberLunaPicture(name: String): ImageBitmap? {
    val resources = LocalContext.current.resources
    return remember(name) { decoded[name]?.get() ?: decode(resources, name)?.also { decoded[name] = SoftReference(it) } }
}

private fun decode(resources: Resources, name: String): ImageBitmap? = runCatching {
    BitmapFactory.decodeResource(resources, lunaPictureId(name), BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap()
}.getOrNull()

/** Named outright, so that a shrunk build keeps each picture. */
private fun lunaPictureId(name: String): Int = when (name) {
    "moon_00" -> R.drawable.moon_00
    "moon_01" -> R.drawable.moon_01
    "moon_02" -> R.drawable.moon_02
    "moon_03" -> R.drawable.moon_03
    "moon_04" -> R.drawable.moon_04
    "moon_05" -> R.drawable.moon_05
    "moon_06" -> R.drawable.moon_06
    "moon_07" -> R.drawable.moon_07
    "moon_08" -> R.drawable.moon_08
    "moon_09" -> R.drawable.moon_09
    "moon_10" -> R.drawable.moon_10
    "moon_11" -> R.drawable.moon_11
    "moon_12" -> R.drawable.moon_12
    "moon_13" -> R.drawable.moon_13
    "moon_14" -> R.drawable.moon_14
    "moon_15" -> R.drawable.moon_15
    "moon_s_00" -> R.drawable.moon_s_00
    "moon_s_01" -> R.drawable.moon_s_01
    "moon_s_02" -> R.drawable.moon_s_02
    "moon_s_03" -> R.drawable.moon_s_03
    "moon_s_04" -> R.drawable.moon_s_04
    "moon_s_05" -> R.drawable.moon_s_05
    "moon_s_06" -> R.drawable.moon_s_06
    "moon_s_07" -> R.drawable.moon_s_07
    "moon_s_08" -> R.drawable.moon_s_08
    "moon_s_09" -> R.drawable.moon_s_09
    "moon_s_10" -> R.drawable.moon_s_10
    "moon_s_11" -> R.drawable.moon_s_11
    "moon_s_12" -> R.drawable.moon_s_12
    "moon_s_13" -> R.drawable.moon_s_13
    "moon_s_14" -> R.drawable.moon_s_14
    "moon_s_15" -> R.drawable.moon_s_15
    "moon_d_00" -> R.drawable.moon_d_00
    "moon_d_01" -> R.drawable.moon_d_01
    "moon_d_02" -> R.drawable.moon_d_02
    "moon_d_03" -> R.drawable.moon_d_03
    "moon_d_04" -> R.drawable.moon_d_04
    "moon_d_05" -> R.drawable.moon_d_05
    "moon_d_06" -> R.drawable.moon_d_06
    "moon_d_07" -> R.drawable.moon_d_07
    "moon_d_08" -> R.drawable.moon_d_08
    "moon_d_09" -> R.drawable.moon_d_09
    "moon_d_10" -> R.drawable.moon_d_10
    "moon_d_11" -> R.drawable.moon_d_11
    "moon_d_12" -> R.drawable.moon_d_12
    "moon_d_13" -> R.drawable.moon_d_13
    "moon_d_14" -> R.drawable.moon_d_14
    "moon_d_15" -> R.drawable.moon_d_15
    "moon_ds_00" -> R.drawable.moon_ds_00
    "moon_ds_01" -> R.drawable.moon_ds_01
    "moon_ds_02" -> R.drawable.moon_ds_02
    "moon_ds_03" -> R.drawable.moon_ds_03
    "moon_ds_04" -> R.drawable.moon_ds_04
    "moon_ds_05" -> R.drawable.moon_ds_05
    "moon_ds_06" -> R.drawable.moon_ds_06
    "moon_ds_07" -> R.drawable.moon_ds_07
    "moon_ds_08" -> R.drawable.moon_ds_08
    "moon_ds_09" -> R.drawable.moon_ds_09
    "moon_ds_10" -> R.drawable.moon_ds_10
    "moon_ds_11" -> R.drawable.moon_ds_11
    "moon_ds_12" -> R.drawable.moon_ds_12
    "moon_ds_13" -> R.drawable.moon_ds_13
    "moon_ds_14" -> R.drawable.moon_ds_14
    "moon_ds_15" -> R.drawable.moon_ds_15
    "moon_eclipse" -> R.drawable.moon_eclipse
    "limb" -> R.drawable.limb
    "world_ariel" -> R.drawable.world_ariel
    "world_callisto" -> R.drawable.world_callisto
    "world_charon" -> R.drawable.world_charon
    "world_dione" -> R.drawable.world_dione
    "world_enceladus" -> R.drawable.world_enceladus
    "world_europa" -> R.drawable.world_europa
    "world_ganymede" -> R.drawable.world_ganymede
    "world_iapetus" -> R.drawable.world_iapetus
    "world_io" -> R.drawable.world_io
    "world_oberon" -> R.drawable.world_oberon
    "world_titan" -> R.drawable.world_titan
    "world_triton" -> R.drawable.world_triton
    else -> 0
}
