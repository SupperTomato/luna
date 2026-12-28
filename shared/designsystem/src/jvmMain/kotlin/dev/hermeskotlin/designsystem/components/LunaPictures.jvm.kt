package dev.hermeskotlin.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.lang.ref.SoftReference
import java.util.concurrent.ConcurrentHashMap
import org.jetbrains.skia.Image

private val decoded = ConcurrentHashMap<String, SoftReference<ImageBitmap>>()

@Composable
internal actual fun rememberLunaPicture(name: String): ImageBitmap? =
    remember(name) { decoded[name]?.get() ?: decode(name)?.also { decoded[name] = SoftReference(it) } }

private fun decode(name: String): ImageBitmap? = runCatching {
    LunaPictures::class.java.getResourceAsStream("/$name.webp")?.use { Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap() }
}.getOrNull()

/** Whose class loader has the pictures. */
private object LunaPictures
