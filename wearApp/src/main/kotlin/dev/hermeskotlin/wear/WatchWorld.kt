package dev.hermeskotlin.wear

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The small world that stands for a bot or a gateway: one of twelve pictures, in one of three lights. It is picked from
 * the name exactly as the phone picks it (designsystem `LunaWorld`), so a bot is the same planet on both.
 */
internal data class WatchWorld(@DrawableRes val picture: Int, val light: Color?) {
    companion object {
        /** In the order of the phone's `LunaWorld`, which the choice counts through. */
        private val Pictures = intArrayOf(
            R.drawable.world_ariel, R.drawable.world_callisto, R.drawable.world_charon, R.drawable.world_dione,
            R.drawable.world_enceladus, R.drawable.world_europa, R.drawable.world_ganymede, R.drawable.world_iapetus,
            R.drawable.world_io, R.drawable.world_oberon, R.drawable.world_titan, R.drawable.world_triton,
        )

        /** The lights a world can stand in, laid over its picture; null leaves it as it is. */
        private val Lights = listOf(null, Color(0xFFFFD2A0), Color(0xFFB4CCFF))

        fun of(seed: String): WatchWorld {
            val mixed = mixed(seed)
            val worlds = Pictures.size.toUInt()
            return WatchWorld(Pictures[(mixed % worlds).toInt()], Lights[(mixed / worlds % Lights.size.toUInt()).toInt()])
        }

        private fun mixed(seed: String): UInt {
            var hash = 0x811C9DC5u
            for (c in seed) hash = (hash xor c.code.toUInt()) * 0x01000193u
            // The low bits alone favour short names that differ in one letter.
            return hash xor (hash shr 15)
        }
    }
}

/** The [WatchWorld] of [seed], [size] across. Decorative: the name beside it is what a screen reader says. */
@Composable
internal fun World(seed: String, modifier: Modifier = Modifier, size: Dp = 28.dp.onDial) {
    val world = WatchWorld.of(seed)
    Image(
        painterResource(world.picture),
        contentDescription = null,
        modifier = modifier.size(size),
        colorFilter = world.light?.let { ColorFilter.tint(it, BlendMode.Modulate) },
    )
}
