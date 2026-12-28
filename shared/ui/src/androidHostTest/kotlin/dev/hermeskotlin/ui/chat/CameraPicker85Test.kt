package dev.hermeskotlin.ui.chat

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.IntentCompat
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.android_attach_read_failed
import dev.hermeskotlin.ui.resources.cf5_cam_no_permission
import dev.hermeskotlin.ui.resources.cx4_video_use
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [ShadowAttachmentsProvider::class], instrumentedPackages = ["androidx.core.content"])
class CameraPicker85Test {
    class Host : ComponentActivity() {
        lateinit var picker: AttachmentPicker
        val picked = mutableListOf<OutgoingAttachment>()
        val errors = mutableListOf<String>()

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContent {
                HermesTheme(ColorScheme.Light) {
                    picker = rememberAttachmentPicker({ picked += it }, { errors += it })
                }
            }
        }
    }

    private val compose = createAndroidComposeRule<Host>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, Host::class.java))
        }
    }).around(compose)

    @Test fun photoWaitsForCameraPermissionBeforeLaunching() = requestPhoto(grant = true)
    @Test fun refusingCameraPermissionExplainsWhyAndDoesNotLaunch() = requestPhoto(grant = false)

    private fun requestPhoto(grant: Boolean) {
        val host = compose.activity
        shadowOf(host.application).denyPermissions(Manifest.permission.CAMERA)
        compose.runOnIdle { host.picker.takePhoto() }
        compose.runOnIdle {
            val request = assertNotNull(shadowOf(host).lastRequestedPermission)
            assertEquals(listOf(Manifest.permission.CAMERA), request.requestedPermissions.toList())
            // Robolectric also queues the permission controller as an activity for result.
            // Consume only that request; no image capture may precede the user's answer.
            val permission = assertNotNull(shadowOf(host).nextStartedActivityForResult)
            assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", permission.intent.action)
            assertEquals(request.requestCode, permission.requestCode)
            assertNull(shadowOf(host).nextStartedActivityForResult)
            assertTrue(host.errors.isEmpty())
            if (grant) shadowOf(host.application).grantPermissions(Manifest.permission.CAMERA)
            host.activityResultRegistry.dispatchResult(request.requestCode, grant)
        }
        compose.runOnIdle {
            val camera = shadowOf(host).nextStartedActivityForResult
            if (grant) {
                assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, camera?.intent?.action)
                assertTrue(host.errors.isEmpty())
            } else {
                assertNull(camera)
                assertEquals(runBlocking { getString(Res.string.cf5_cam_no_permission) }, host.errors.single())
            }
            assertTrue(host.picked.isEmpty())
        }
    }

    private val bytes = byteArrayOf(1, 2, 3, 4)
    private val useVideo by lazy { runBlocking { getString(Res.string.cx4_video_use) } }

    private fun recordForReview(): File {
        val host = compose.activity
        shadowOf(host.application).grantPermissions(Manifest.permission.CAMERA)
        val file = compose.runOnIdle {
            host.picker.recordVideo()
            val request = assertNotNull(shadowOf(host).nextStartedActivityForResult)
            assertEquals(MediaStore.ACTION_VIDEO_CAPTURE, request.intent.action)
            val uri = assertNotNull(IntentCompat.getParcelableExtra(request.intent, MediaStore.EXTRA_OUTPUT, Uri::class.java))
            val file = File(requireNotNull(uri.path))
            file.writeBytes(bytes)
            host.activityResultRegistry.dispatchResult(request.requestCode, Activity.RESULT_OK, null)
            file
        }
        compose.waitUntilExactlyOneExists(hasText(useVideo), 5_000)
        assertTrue(host.picked.isEmpty())
        return file
    }

    @Test
    fun recreatedReviewWaitsForUseAndAttachesTheSameVideoOnce() {
        val host = compose.activity
        val file = recordForReview()
        compose.activityRule.scenario.recreate()
        val restored = compose.activity
        assertNotSame(host, restored)
        compose.waitUntilExactlyOneExists(hasText(useVideo), 5_000)
        assertTrue(restored.picked.isEmpty())
        compose.onNodeWithText(useVideo).performClick()
        compose.waitUntil(5_000) { restored.picked.isNotEmpty() }
        assertContentEquals(bytes, restored.picked.single().bytes)
        assertFalse(file.exists())
        compose.onNodeWithText(useVideo).assertDoesNotExist()
    }

    @Test
    fun aRecordingEvictedFromCacheBeforeRestoreReportsAnErrorInsteadOfOfferingAnEmptyVideo() {
        assertTrue(recordForReview().delete())
        compose.activityRule.scenario.recreate()
        val restored = compose.activity
        compose.waitUntil(5_000) { restored.errors.isNotEmpty() }
        assertEquals(runBlocking { getString(Res.string.android_attach_read_failed) }, restored.errors.single())
        compose.onNodeWithText(useVideo).assertDoesNotExist()
        assertTrue(restored.picked.isEmpty())
    }
}
