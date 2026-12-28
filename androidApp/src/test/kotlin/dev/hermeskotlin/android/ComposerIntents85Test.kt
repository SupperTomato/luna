package dev.hermeskotlin.android

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.IntentCompat
import androidx.core.content.pm.ShortcutManagerCompat
import dev.hermeskotlin.android.notify.BotShortcuts
import dev.hermeskotlin.ui.chat.AttachmentPicker
import dev.hermeskotlin.ui.chat.rememberAttachmentPicker
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ComposerIntents85Test {
    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun cameraScanGivesTheCameraAWritablePageThroughTheAppProvider() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        lateinit var picker: AttachmentPicker
        val errors = mutableListOf<String>()
        activity.setContent { picker = rememberAttachmentPicker({}, { errors += it }) }
        shadowOf(Looper.getMainLooper()).idle()

        // No Google scanner installed, as in FOSS.
        picker.scanDocument()
        shadowOf(Looper.getMainLooper()).idle()
        val request = assertNotNull(shadowOf(activity).nextStartedActivityForResult, errors.toString())
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, request.intent.action)
        val uri = assertNotNull(IntentCompat.getParcelableExtra(request.intent, MediaStore.EXTRA_OUTPUT, Uri::class.java))
        assertEquals("content", uri.scheme)
        assertEquals("${app.packageName}.attachments", uri.authority)
        val page = byteArrayOf(1, 2, 3)
        app.contentResolver.openOutputStream(uri)!!.use { it.write(page) }
        assertContentEquals(page, app.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
    }

    @Test
    fun recentsDoesNotReplayTextSharedToABot() {
        val share = Intent(Intent.ACTION_SEND)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ShortcutManagerCompat.EXTRA_SHORTCUT_ID, BotShortcuts.ID_PREFIX + "sample")
            .putExtra(Intent.EXTRA_TEXT, "A note")
        assertEquals("A note", sharedContent(app, share)?.draftText)
        assertNull(sharedContent(app, share.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
    }

    @Test
    fun recentsDoesNotReopenSharedFiles() {
        val files = arrayListOf(Uri.parse("content://example.test/first"), Uri.parse("content://example.test/second"))
        val share = Intent(Intent.ACTION_SEND_MULTIPLE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, files)
        assertEquals(files.map(Uri::toString), sharedContent(app, share)?.filesToAttach)
        assertNull(sharedContent(app, share.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
    }
}
