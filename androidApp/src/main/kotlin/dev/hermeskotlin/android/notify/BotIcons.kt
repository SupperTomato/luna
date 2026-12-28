package dev.hermeskotlin.android.notify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotShape
import dev.hermeskotlin.core.bots.botLook
import dev.hermeskotlin.core.bots.showsPicture
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A bot's face as an Android icon, for its notifications and shortcuts, the one it has in the app: its picture
 * when it has one; the coloured shape with eyes, when the user gave it one; else its world. Android crops these
 * to a circle or to the launcher's own shape: a drawn face sits inside one, on a black sky.
 */
object BotIcons {

    /** For a notification, where Android crops it to a circle. */
    fun icon(context: Context, bot: Bot, picture: ByteArray?): IconCompat = IconCompat.createWithBitmap(face(context, bot, picture))

    /** The face itself, right for a round crop. */
    internal fun face(context: Context, bot: Bot, picture: ByteArray?): Bitmap =
        photo(bot, picture) ?: if (bot.meta.custom) onSky(drawn(bot), across = 0.6f) else WorldIcons.world(context, bot.name)

    /** For the bot's shortcut: the launcher shows the middle two thirds, in its own shape. */
    fun shortcut(context: Context, bot: Bot, picture: ByteArray?): IconCompat {
        photo(bot, picture)?.let { return IconCompat.createWithBitmap(it) }
        val face = if (bot.meta.custom) onSky(drawn(bot), across = 0.4f, size = 216) else onSky(WorldIcons.world(context, bot.name), across = 0.62f, size = 216)
        return IconCompat.createWithAdaptiveBitmap(face)
    }

    private fun photo(bot: Bot, picture: ByteArray?): Bitmap? =
        picture?.takeIf { showsPicture(bot, it) }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }

    /**
     * The bot's status-bar icon: Android draws those white from the alpha alone, so it's the outline of the bot's
     * world, or its shape with the eyes cut out, the same whatever its colour or picture.
     */
    fun statusIcon(bot: Bot, size: Int = 96): IconCompat {
        if (!bot.meta.custom) return IconCompat.createWithBitmap(WorldIcons.outline(bot.name, size))
        val look = botLook(bot)
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val w = size.toFloat()
        // A little inset: status-bar icons sit inside a margin of their own.
        canvas.translate(w * 0.06f, w * 0.06f)
        canvas.scale(0.88f, 0.88f)
        canvas.drawPath(shape(look.shape, w), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }
        val cy = when (look.shape) {
            BotShape.Triangle, BotShape.Drop -> w * 0.64f
            BotShape.Cloud -> w * 0.58f
            else -> w * 0.5f
        }
        val ew = w * 0.12f
        val eh = w * 0.2f
        listOf(w / 2 - w * 0.14f, w / 2 + w * 0.14f).forEach { x ->
            canvas.drawRoundRect(RectF(x - ew / 2, cy - eh / 2, x + ew / 2, cy + eh / 2), ew / 2, ew / 2, cut)
        }
        return IconCompat.createWithBitmap(bitmap)
    }

    /** A [face] in the middle of a black sky, taking [across] of it, so that a crop leaves it whole. */
    private fun onSky(face: Bitmap, across: Float, size: Int = 192): Bitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val inset = size * (1 - across) / 2
        canvas.drawBitmap(face, null, RectF(inset, inset, size - inset, size - inset), Paint(Paint.FILTER_BITMAP_FLAG))
        return bitmap
    }

    private fun drawn(bot: Bot, size: Int = 192): Bitmap {
        val look = botLook(bot)
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(look.color shr 16 and 0xFF, look.color shr 8 and 0xFF, look.color and 0xFF) }
        canvas.drawPath(shape(look.shape, size.toFloat()), fill)
        val dark = 0.2126f * Color.red(fill.color) + 0.7152f * Color.green(fill.color) + 0.0722f * Color.blue(fill.color) < 110
        val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) Color.argb(235, 255, 255, 255) else Color.rgb(0x1B, 0x15, 0x30) }
        val w = size.toFloat()
        val cy = when (look.shape) {
            BotShape.Triangle, BotShape.Drop -> w * 0.64f
            BotShape.Cloud -> w * 0.58f
            else -> w * 0.5f
        }
        val ew = w * 0.1f
        val eh = w * 0.15f
        listOf(w / 2 - w * 0.13f, w / 2 + w * 0.13f).forEach { x ->
            canvas.drawRoundRect(RectF(x - ew / 2, cy - eh / 2, x + ew / 2, cy + eh / 2), ew / 2, ew / 2, eye)
        }
        return bitmap
    }

    private fun shape(shape: BotShape, w: Float): Path = Path().apply {
        val h = w
        when (shape) {
            BotShape.Circle -> addOval(RectF(0f, 0f, w, h), Path.Direction.CW)
            BotShape.Squircle -> addRoundRect(RectF(0f, 0f, w, h), w * 0.32f, w * 0.32f, Path.Direction.CW)
            BotShape.Pill -> addRoundRect(RectF(0f, h * 0.14f, w, h * 0.86f), h * 0.36f, h * 0.36f, Path.Direction.CW)
            BotShape.Triangle -> {
                moveTo(w * 0.5f, h * 0.06f)
                lineTo(w * 0.98f, h * 0.9f)
                lineTo(w * 0.02f, h * 0.9f)
                close()
            }
            BotShape.Hexagon -> {
                for (i in 0 until 6) {
                    val angle = PI / 3 * i - PI / 2
                    val x = w / 2 + w / 2 * cos(angle).toFloat()
                    val y = h / 2 + h / 2 * sin(angle).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            BotShape.Cloud -> {
                addOval(RectF(0f, h * 0.36f, w * 0.5f, h * 0.86f), Path.Direction.CW)
                addOval(RectF(w * 0.5f, h * 0.36f, w, h * 0.86f), Path.Direction.CW)
                addOval(RectF(w * 0.18f, h * 0.12f, w * 0.82f, h * 0.76f), Path.Direction.CW)
                addRect(RectF(w * 0.25f, h * 0.5f, w * 0.75f, h * 0.86f), Path.Direction.CW)
            }
            BotShape.Drop -> {
                moveTo(w * 0.5f, 0f)
                cubicTo(w * 0.62f, h * 0.2f, w * 0.95f, h * 0.42f, w * 0.95f, h * 0.62f)
                cubicTo(w * 0.95f, h * 0.86f, w * 0.75f, h, w * 0.5f, h)
                cubicTo(w * 0.25f, h, w * 0.05f, h * 0.86f, w * 0.05f, h * 0.62f)
                cubicTo(w * 0.05f, h * 0.42f, w * 0.38f, h * 0.2f, w * 0.5f, 0f)
                close()
            }
        }
    }
}
