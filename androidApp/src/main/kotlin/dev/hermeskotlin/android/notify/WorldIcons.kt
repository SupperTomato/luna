package dev.hermeskotlin.android.notify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.widget.WidgetPhase
import dev.hermeskotlin.designsystem.components.LunaWorld
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import dev.hermeskotlin.designsystem.R as Pictures

/**
 * The design system's worlds and its Moon as bitmaps, for what is drawn without Compose: notifications, conversation
 * shortcuts and widgets. A bot has the same world here as in the app, in the same light, and the same small moon at its side
 * for how it stands.
 */
internal object WorldIcons {

    /** [seed]'s world, as large as its bitmap of [size] pixels. */
    fun world(context: Context, seed: String, size: Int = SIZE): Bitmap =
        picture(context, pictureOf(LunaWorld.of(seed)), size, lightOf(seed)?.let { PorterDuffColorFilter(it, PorterDuff.Mode.MULTIPLY) })

    /** The full Moon: Hermes itself, and a chat that isn't a bot's. */
    fun moon(context: Context, size: Int = SIZE): Bitmap = picture(context, R.drawable.widget_moon_08, size)

    /** The Moon in eclipse: something waits for the user. */
    fun eclipse(context: Context, size: Int = SIZE): Bitmap = picture(context, Pictures.drawable.moon_eclipse, size)

    /**
     * [face] as a disc, with the small moon of its state ([mark]) at its lower right, in the design system's proportions
     * (World.kt): in a gap cut out of the face, so that it stands clear on any ground.
     */
    fun marked(context: Context, face: Bitmap, mark: WidgetPhase, size: Int = SIZE): Bitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        // The mark hangs over the rim: the face leaves it the room to be on the bitmap whole.
        val across = size / 1.03f
        canvas.drawDisc(face, across / 2, across / 2, across / 2)
        val r = across * 0.18f
        val at = across - r * 0.86f
        canvas.drawCircle(at, at, r + across * 0.055f, cut())
        ContextCompat.getDrawable(context, mark.picture)?.apply {
            setBounds((at - r).roundToInt(), (at - r).roundToInt(), (at + r).roundToInt(), (at + r).roundToInt())
            draw(canvas)
        }
        return bitmap
    }

    /** Up to three [faces] on one orbit, for what is under way in several chats at once: the first, the larger, is the one told of by name. */
    fun orbit(context: Context, faces: List<Bitmap>, size: Int = SIZE): Bitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val middle = size / 2f
        val round = size * 0.32f
        canvas.drawCircle(
            middle, middle, round,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = size * 0.012f
                color = ContextCompat.getColor(context, R.color.widget_working)
                alpha = 110
            },
        )
        val shown = faces.take(3)
        shown.forEachIndexed { i, face ->
            // The first at the upper left, the others as far from it and from each other as the orbit allows.
            val angle = -PI * 3 / 4 + 2 * PI * i / shown.size
            val x = middle + round * cos(angle).toFloat()
            val y = middle + round * sin(angle).toFloat()
            val r = size * if (i == 0) 0.18f else 0.13f
            canvas.drawCircle(x, y, r + size * 0.03f, cut())
            canvas.drawDisc(face, x, y, r)
        }
        return bitmap
    }

    /**
     * [seed]'s world for the status bar, which takes a picture's outline alone: a disc with a small moon of its own, at one
     * of twelve places round it, so that two worlds can still be told apart.
     */
    fun outline(seed: String, size: Int = 96): Bitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val middle = size / 2f
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(middle, middle, size * 0.34f, ink)
        val angle = 2 * PI * LunaWorld.of(seed).ordinal / LunaWorld.entries.size
        val x = middle + size * 0.35f * cos(angle).toFloat()
        val y = middle + size * 0.35f * sin(angle).toFloat()
        canvas.drawCircle(x, y, size * 0.17f, cut())
        canvas.drawCircle(x, y, size * 0.12f, ink)
        return bitmap
    }

    /** Draws [face], cut to the circle of radius [r] round [x] and [y]. */
    private fun Canvas.drawDisc(face: Bitmap, x: Float, y: Float, r: Float) {
        val scale = 2 * r / minOf(face.width, face.height)
        val shader = BitmapShader(face, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(
            Matrix().apply {
                setTranslate(-face.width / 2f, -face.height / 2f)
                postScale(scale, scale)
                postTranslate(x, y)
            },
        )
        drawCircle(x, y, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).also { it.shader = shader })
    }

    private fun cut() = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    /** One of the design system's pictures, [size] pixels across, in [light] or as it is. */
    private fun picture(context: Context, @DrawableRes id: Int, size: Int, light: ColorFilter? = null): Bitmap {
        val bitmap = createBitmap(size, size)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, id, options)
        // Read with few more pixels than it takes: the Moon's pictures are far larger than an icon.
        options.inSampleSize = (options.outWidth / size).coerceAtLeast(1).takeHighestOneBit()
        options.inJustDecodeBounds = false
        val read = BitmapFactory.decodeResource(context.resources, id, options) ?: return bitmap
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = light }
        Canvas(bitmap).drawBitmap(read, null, RectF(0f, 0f, size.toFloat(), size.toFloat()), paint)
        return bitmap
    }

    private fun pictureOf(world: LunaWorld): Int = when (world) {
        LunaWorld.Ariel -> Pictures.drawable.world_ariel
        LunaWorld.Callisto -> Pictures.drawable.world_callisto
        LunaWorld.Charon -> Pictures.drawable.world_charon
        LunaWorld.Dione -> Pictures.drawable.world_dione
        LunaWorld.Enceladus -> Pictures.drawable.world_enceladus
        LunaWorld.Europa -> Pictures.drawable.world_europa
        LunaWorld.Ganymede -> Pictures.drawable.world_ganymede
        LunaWorld.Iapetus -> Pictures.drawable.world_iapetus
        LunaWorld.Io -> Pictures.drawable.world_io
        LunaWorld.Oberon -> Pictures.drawable.world_oberon
        LunaWorld.Titan -> Pictures.drawable.world_titan
        LunaWorld.Triton -> Pictures.drawable.world_triton
    }

    /** The light [seed]'s world stands in, multiplied over its picture as the app does (LunaWorld.lightOf): its own, a warmer or a colder one. */
    private fun lightOf(seed: String): Int? = LIGHTS[(mixed(seed) / LunaWorld.entries.size.toUInt() % LIGHTS.size.toUInt()).toInt()]

    /** The number LunaWorld.of makes of [seed], which the design system keeps to itself. */
    internal fun mixed(seed: String): UInt {
        var hash = 0x811C9DC5u
        for (c in seed) hash = (hash xor c.code.toUInt()) * 0x01000193u
        return hash xor (hash shr 15)
    }

    private val LIGHTS = listOf(null, 0xFFFFD2A0.toInt(), 0xFFB4CCFF.toInt())

    /** Four times a notification's large icon at the usual density, so it is sharp at every other. */
    private const val SIZE = 192
}
