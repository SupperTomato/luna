package dev.hermeskotlin.ui.chat

import android.content.ActivityNotFoundException
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import dev.hermeskotlin.ui.bots.rememberBotPhotoPicker
import dev.hermeskotlin.ui.files.FilesUploadPicker
import dev.hermeskotlin.ui.files.rememberFilesUploadPicker
import dev.hermeskotlin.ui.settings.rememberWallpaperPicker
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MissingPickerTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val app = RuntimeEnvironment.getApplication()
                Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                    ComponentName(app.packageName, ComponentActivity::class.java.name),
                )
                base.evaluate()
            }
        }
    }).around(compose)

    @Test fun missingHandlerReportsAnErrorInsteadOfClosingTheChat() = unavailable(ActivityNotFoundException())
    @Test fun aProfileRestrictionAlsoLeavesTheDraftAlone() = unavailable(SecurityException())

    private fun unavailable(problem: RuntimeException) {
        var attempts = 0
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
                ) {
                    attempts++
                    throw problem
                }
            }
        }
        lateinit var attach: AttachmentPicker
        lateinit var upload: FilesUploadPicker
        lateinit var wallpaper: () -> Unit
        lateinit var avatar: () -> Unit
        val errors = mutableListOf<String>()
        var received = 0
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                attach = rememberAttachmentPicker({ received++ }, { errors.add(it) })
                upload = rememberFilesUploadPicker({ received++ }, { errors.add(it) })
                wallpaper = rememberWallpaperPicker({ received++ }, { errors.add(it) })
                avatar = rememberBotPhotoPicker({ received++ }, { errors.add(it) })
            }
        }
        compose.runOnIdle {
            attach.pickFiles()
            attach.pickPhotos()
            upload.pick()
            wallpaper()
            avatar()
        }
        compose.runOnIdle {
            assertEquals(5, attempts)
            assertEquals(0, received)
            assertEquals(5, errors.size)
            assertTrue(errors.all { it.isNotBlank() })
        }
    }
}
