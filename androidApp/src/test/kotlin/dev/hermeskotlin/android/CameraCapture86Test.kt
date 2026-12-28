package dev.hermeskotlin.android

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.ui.chat.AttachmentPicker
import dev.hermeskotlin.ui.chat.rememberAttachmentPicker
import dev.hermeskotlin.ui.chatfinish5.LunaCamera5Launcher
import dev.hermeskotlin.ui.chatfinish5.LunaCamera5Mode
import dev.hermeskotlin.ui.chatfinish5.rememberLunaCamera5
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The composer's actual TakePicture contract and the app's manifest FileProvider, without a camera app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraCapture86Test {
    class Host : ComponentActivity() {
        lateinit var picker: AttachmentPicker
        lateinit var ownCamera: LunaCamera5Launcher
        val picked = mutableListOf<OutgoingAttachment>()
        val errors = mutableListOf<String>()

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContent {
                picker = rememberAttachmentPicker({ picked += it }, { errors += it })
                ownCamera = rememberLunaCamera5(applicationContext, { picked += it }, { errors += it }) {
                    error("A permission denial must not open a fallback camera")
                }
            }
        }
    }

    // Robolectric gives each test a new cache root in the same process. Reattach with the manifest's
    // declaration so FileProvider forgets the previous root, also before the next test class runs.
    @Before @After
    fun resetProviderRoot() {
        val app = RuntimeEnvironment.getApplication()
        val info = assertNotNull(app.packageManager.resolveContentProvider("${app.packageName}.attachments", PackageManager.GET_META_DATA))
        FileProvider().attachInfo(app, info)
    }

    private val main get() = shadowOf(Looper.getMainLooper())
    private val controller by lazy { Robolectric.buildActivity(Host::class.java).setup().also { main.idle() } }
    private val host get() = controller.get()
    private data class Capture(val code: Int, val uri: Uri, val file: File)

    private fun launch(): Capture {
        shadowOf(host.application).grantPermissions(Manifest.permission.CAMERA)
        host.picker.takePhoto()
        val launch = assertNotNull(shadowOf(host).nextStartedActivityForResult)
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, launch.intent.action)
        val uri = assertNotNull(IntentCompat.getParcelableExtra(launch.intent, MediaStore.EXTRA_OUTPUT, Uri::class.java))
        assertEquals("content", uri.scheme)
        assertEquals("${host.packageName}.attachments", uri.authority)
        return Capture(launch.requestCode, uri, File(host.cacheDir, "camera/${uri.lastPathSegment}"))
    }

    private fun finish(capture: Capture, result: Int) {
        assertTrue(host.activityResultRegistry.dispatchResult(capture.code, result, null))
        main.idle()
        if (result == Activity.RESULT_OK) runBlocking {
            withTimeout(5_000) {
                while (host.picked.isEmpty() && host.errors.isEmpty()) {
                    delay(10)
                    main.idle()
                }
            }
        }
    }

    @Test fun secondTapCannotReplaceTheOutstandingCaptureAndCancellationReleasesIt() {
        val photo = launch()
        host.picker.takePhoto()
        assertNull(shadowOf(host).nextStartedActivityForResult)
        host.contentResolver.openOutputStream(photo.uri)!!.use { it.write(1) }
        assertTrue(photo.file.exists())
        finish(photo, Activity.RESULT_CANCELED)
        assertFalse(photo.file.exists())
        assertTrue(host.picked.isEmpty() && host.errors.isEmpty())
        finish(launch(), Activity.RESULT_CANCELED)
    }

    @Test fun aDoubleTapWhileAskingPermissionOpensOnePromptAndDenialAllowsRetry() {
        shadowOf(host.application).denyPermissions(Manifest.permission.CAMERA)
        repeat(2) { host.picker.takePhoto() }
        val prompt = assertNotNull(shadowOf(host).nextStartedActivityForResult)
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", prompt.intent.action)
        assertNull(shadowOf(host).nextStartedActivityForResult)
        host.activityResultRegistry.dispatchResult(prompt.requestCode, false)
        main.idle()
        assertTrue(host.errors.single().isNotBlank())
        assertNull(shadowOf(host).nextStartedActivityForResult)
        finish(launch(), Activity.RESULT_CANCELED)
    }

    @Test fun lunaCameraStillHandlesThePermissionDecisionAfterRecreation() {
        shadowOf(host.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, true)
        shadowOf(host.application).denyPermissions(Manifest.permission.CAMERA)
        host.ownCamera.open(LunaCamera5Mode.Photo)
        val prompt = assertNotNull(shadowOf(host).nextStartedActivityForResult)
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", prompt.intent.action)
        controller.recreate()
        main.idle()
        assertTrue(host.activityResultRegistry.dispatchResult(prompt.requestCode, false))
        main.idle()
        assertTrue(host.errors.single().isNotBlank())
        assertTrue(host.picked.isEmpty())
        assertNull(shadowOf(host).nextStartedActivityForResult)
    }

    @Test fun theOutputSurvivesRecreationAndBecomesOneJpegAndThumbnail() {
        val photo = launch()
        controller.recreate()
        main.idle()
        host.contentResolver.openOutputStream(photo.uri)!!.use {
            assertTrue(Bitmap.createBitmap(48, 32, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it))
        }
        assertTrue(photo.file.length() > 0)
        finish(photo, Activity.RESULT_OK)
        assertTrue(host.errors.isEmpty())
        val image = host.picked.single()
        assertEquals("image/jpeg", image.mimeType)
        assertEquals(48, BitmapFactory.decodeByteArray(image.bytes, 0, image.bytes.size).width)
        assertTrue(assertNotNull(image.thumbnail).isNotEmpty())
        assertFalse(photo.file.exists())
    }

    @Test fun aCacheDirectoryThatCannotBeCreatedDoesNotLaunchAnUnwritableCamera() {
        shadowOf(host.application).grantPermissions(Manifest.permission.CAMERA)
        val blocked = File(host.cacheDir, "camera")
        assertTrue(blocked.createNewFile())
        host.picker.takePhoto()
        main.idle()
        assertNull(shadowOf(host).nextStartedActivityForResult)
        assertTrue(host.errors.single().isNotBlank())
        assertTrue(blocked.delete())
        finish(launch(), Activity.RESULT_CANCELED)
    }

    @Test fun aVideoThatReturnsOkWithoutWritingAnythingReportsAnErrorAndAllowsRetry() {
        shadowOf(host.application).grantPermissions(Manifest.permission.CAMERA)
        host.picker.recordVideo()
        val request = assertNotNull(shadowOf(host).nextStartedActivityForResult)
        assertEquals(MediaStore.ACTION_VIDEO_CAPTURE, request.intent.action)
        host.activityResultRegistry.dispatchResult(request.requestCode, Activity.RESULT_OK, null)
        main.idle()
        assertTrue(host.errors.single().isNotBlank())
        assertTrue(host.picked.isEmpty())
        host.picker.recordVideo()
        val retry = assertNotNull(shadowOf(host).nextStartedActivityForResult)
        host.activityResultRegistry.dispatchResult(retry.requestCode, Activity.RESULT_CANCELED, null)
        main.idle()
        assertEquals(1, host.errors.size)
    }

    @Test fun okWithoutAnOutputIsAnErrorNotAPrivateCachePathOrAnAttachment() {
        val photo = launch()
        photo.file.delete() // Evicted from cache while the camera is in front.
        finish(photo, Activity.RESULT_OK)
        assertTrue(host.picked.isEmpty())
        val error = host.errors.single()
        assertTrue(error.isNotBlank())
        assertFalse(error.contains(photo.file.name))
        assertFalse(error.contains(host.cacheDir.path))
        finish(launch(), Activity.RESULT_CANCELED)
    }
}
