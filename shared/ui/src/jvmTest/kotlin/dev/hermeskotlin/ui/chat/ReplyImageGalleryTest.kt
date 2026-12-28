package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.key.Key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.lifecycle.ViewModelStore
import com.composeunstyled.Text
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.chat.AttachmentKind
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.core.chat.ShownAttachment
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.models.ModelsApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.pet.PetApi
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.slash.SlashApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.voice.AudioApi
import dev.hermeskotlin.core.voice.NoDeviceDictation
import dev.hermeskotlin.core.voice.NoSpeechPlayer
import dev.hermeskotlin.core.voice.NoVoiceRecorder
import dev.hermeskotlin.core.voice.VoiceKeepAlive
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.preview.LunaPreview
import dev.hermeskotlin.ui.preview.PreviewScene
import dev.hermeskotlin.ui.voice.DictationState
import dev.hermeskotlin.ui.voice.VoiceChatState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.imageio.ImageIO
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReplyImageGalleryTest {
    @Test
    fun galleryCentersAndResizesWithTheConversation() = runDesktopComposeUiTest(width = 900, height = 1250) {
        val width = mutableStateOf(900.dp)
        val height = mutableStateOf(1250.dp)
        val portrait = png(90, 120)
        setContent {
            Box(Modifier.size(width.value, height.value)) {
                CompositionLocalProvider(LocalDesktopLayout provides true) {
                    LunaPreview(PreviewScene.ImageGallery, galleryMediaLoader = { portrait })
                }
            }
        }
        val picture = hasContentDescription("alpine-lake.jpg") and hasClickAction() and !isSelectable()
        waitUntil { onAllNodes(picture).fetchSemanticsNodes().size == 1 }
        fun frame() = onNode(picture).getUnclippedBoundsInRoot()
        assertEquals(560.dp, frame().width)
        assertEquals(170.dp, frame().left)
        assertEquals(480.dp, frame().height)

        runOnIdle { height.value = 740.dp }
        val middle = frame()
        assertEquals(560.dp, middle.width)
        runOnIdle { height.value = 640.dp }
        assertEquals(middle.height - 60.dp, frame().height)

        runOnIdle { height.value = 400.dp }
        assertEquals(160.dp, frame().height)
        // In a narrow window it stands on the page's margin, as the words do.
        runOnIdle { width.value = 360.dp }
        assertEquals(360.dp - PageGutter * 2, frame().width)
        assertEquals(PageGutter, frame().left)
    }

    @Test
    fun selectingAThumbnailChangesThePreviewAndStaysSelectedAsImagesArrive() = runComposeUiTest {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val notes = ReplyMedia("/notes.pdf", "notes.pdf", isImage = false)
        val reply = listOf(coast, hills, notes)
        val generated = mutableStateOf(emptyList<ReplyMedia>())
        var opened: ViewerImage? = null
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { png }, LocalOpenImage provides { opened = it }) {
                    val state = remember { ReplyImageGalleryState() }
                    val gallery = replyGalleryImages(generated.value + reply)
                    Column {
                        if (generated.value.isNotEmpty()) ReplyMediaList(generated.value, gallery, imageState = state)
                        ReplyMediaList(reply, gallery, showGallery = generated.value.isEmpty(), imageState = state)
                    }
                }
            }
        }
        val coastThumbnail = onNode(isSelectable() and hasContentDescription(coast.name))
        val hillsThumbnail = onNode(isSelectable() and hasContentDescription(hills.name))
        coastThumbnail.assertIsSelected()
        hillsThumbnail.assertIsNotSelected()
        onNodeWithText(notes.name).assertExists()
        hillsThumbnail.performClick()
        coastThumbnail.assertIsNotSelected()
        hillsThumbnail.assertIsSelected()
        runOnIdle { generated.value = listOf(ReplyMedia("/dunes.png", "Dunes", isImage = true, generated = true)) }
        hillsThumbnail.assertIsSelected()
        val preview = hasContentDescription(hills.name) and hasClickAction() and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        onNode(preview).performClick()
        runOnIdle { assertEquals(hills.source, opened?.source) }
    }

    @Test
    fun aReplyKeepsItsFirstPreviewWhileImagesArriveOneAtATime() = runComposeUiTest {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val dunes = ReplyMedia("/dunes.png", "Dunes", isImage = true)
        val pictures = mutableStateOf(listOf(coast))
        val pending = CompletableDeferred<ByteArray>()
        var firstLoad = true
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides {
                    if (it == coast.source && firstLoad) {
                        firstLoad = false
                        png
                    } else pending.await()
                }) {
                    ReplyMediaList(pictures.value)
                }
            }
        }
        val preview = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        val frame = onNode(preview).fetchSemanticsNode().boundsInRoot
        for (picture in listOf(hills, dunes)) {
            runOnIdle { pictures.value += picture }
            onNode(isSelectable() and hasContentDescription(picture.name)).assertExists()
            assertEquals(frame, onNode(preview).fetchSemanticsNode().boundsInRoot)
            onNode(isSelectable() and hasContentDescription(coast.name)).assertIsSelected()
        }
        runOnIdle { pending.complete(png) }
    }

    @Test
    fun aGeneratedPictureCanMoveTheGalleryWithoutReloadingItsPreview() = runComposeUiTest {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val dunes = ReplyMedia("/dunes.png", "Dunes", isImage = true, generated = true)
        val generated = mutableStateOf(emptyList<ReplyMedia>())
        val pending = CompletableDeferred<ByteArray>()
        var firstLoad = true
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides {
                    if (it == coast.source && firstLoad) {
                        firstLoad = false
                        png
                    } else pending.await()
                }) {
                    val state = remember { ReplyImageGalleryState() }
                    val gallery = replyGalleryImages(generated.value + coast)
                    Column {
                        if (generated.value.isNotEmpty()) ReplyMediaList(generated.value, gallery, imageState = state)
                        Text("Here are the pictures.")
                        ReplyMediaList(listOf(coast), gallery, showGallery = generated.value.isEmpty(), imageState = state)
                    }
                }
            }
        }
        val preview = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        val height = onNode(preview).fetchSemanticsNode().boundsInRoot.height
        runOnIdle { generated.value = listOf(dunes) }
        onNode(isSelectable() and hasContentDescription(dunes.name)).assertExists()
        onNode(isSelectable() and hasContentDescription(coast.name)).assertIsSelected()
        assertEquals(height, onNode(preview).fetchSemanticsNode().boundsInRoot.height)
        runOnIdle { pending.complete(png) }
    }

    @Test
    fun morePicturesAppearInAnAlreadyOpenFullScreenGallery() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val dunes = ReplyMedia("/dunes.png", "Dunes", isImage = true)
        val pictures = mutableStateOf(listOf(coast))
        setContent {
            HermesTheme {
                var request by remember { mutableStateOf<ViewerImage?>(null) }
                CompositionLocalProvider(LocalMediaLoader provides { png }, LocalOpenImage provides { request = it }) {
                    ReplyMediaList(pictures.value)
                    request?.let { ImageViewer(it) { request = null } }
                }
            }
        }
        val preview = hasContentDescription(coast.name) and hasClickAction() and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        onNode(preview).performClick()
        val inDialog = hasAnyAncestor(isDialog())
        val first = inDialog and isSelectable() and hasContentDescription(coast.name)
        onNode(first).assertDoesNotExist()
        runOnIdle { pictures.value += hills }
        onNode(first).assertIsSelected()
        runOnIdle { pictures.value += dunes }
        val third = onNode(inDialog and isSelectable() and hasContentDescription(dunes.name))
        third.performClick()
        third.assertIsSelected()
        waitUntil {
            onAllNodes(inDialog and !isSelectable() and hasContentDescription(dunes.name)).fetchSemanticsNodes().size == 1
        }
    }

    @Test
    fun aPortraitIsUsableInAGalleryThatStartsWithAPanorama() = runComposeUiTest {
        val panorama = ReplyMedia("/panorama.png", "Panorama", isImage = true)
        val portrait = ReplyMedia("/portrait.png", "Portrait", isImage = true)
        val panoramaBytes = png(1280, 1)
        val portraitBytes = png(8, 20)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { if (it == panorama.source) panoramaBytes else portraitBytes }) {
                    ReplyMediaList(listOf(panorama, portrait))
                }
            }
        }
        val first = hasContentDescription(panorama.name) and !isSelectable()
        val next = hasContentDescription(portrait.name) and !isSelectable()
        waitUntil { onAllNodes(first).fetchSemanticsNodes().size == 1 }
        val frame = onNode(first).fetchSemanticsNode().boundsInRoot
        onNode(isSelectable() and hasContentDescription(portrait.name)).performClick()
        waitUntil { onAllNodes(next).fetchSemanticsNodes().size == 1 }
        val portraitFrame = onNode(next).fetchSemanticsNode().boundsInRoot
        assertEquals(frame, portraitFrame)
        assertTrue(portraitFrame.height >= 144f, "Portrait preview was only ${portraitFrame.height}px high")
    }

    @Test
    fun anImageLoadExceptionDoesNotPreventSelectingTheNextPicture() = runComposeUiTest {
        val missing = ReplyMedia("/missing.png", "Missing", isImage = true)
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides {
                    if (it == missing.source) throw IllegalStateException("Image unavailable")
                    png
                }) {
                    ReplyMediaList(listOf(missing, coast))
                }
            }
        }
        waitUntil { onAllNodes(hasText("Missing", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        onNode(isSelectable() and hasContentDescription(coast.name)).performClick()
        val preview = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
    }

    @Test
    fun retryingThePreviewAlsoRefreshesItsThumbnail() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val green = png(16, 12, 0x00ff00)
        var available = false
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides {
                    delay(100)
                    if (it == coast.source && !available) null else green
                }) {
                    ReplyMediaList(listOf(coast, hills))
                }
            }
        }
        val retry = hasText("Coast", substring = true) and hasClickAction()
        val coastThumbnail = onNode(isSelectable() and hasContentDescription(coast.name))
        waitUntil { onAllNodes(retry).fetchSemanticsNodes().size == 1 }
        runOnIdle { available = true }
        onNode(retry).performClick()
        val preview = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        waitUntil {
            val pixels = coastThumbnail.captureToImage().toPixelMap()
            pixels[pixels.width / 3, pixels.height / 3] == Color.Green
        }
    }

    @Test
    fun openingTheDefaultPictureKeepsItSelectedWhenAnEarlierPictureArrives() = runComposeUiTest {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val dunes = ReplyMedia("/dunes.png", "Dunes", isImage = true, generated = true)
        val added = mutableStateOf(false)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { png }) {
                    val pictures = if (added.value) listOf(dunes, coast, hills) else listOf(coast, hills)
                    ReplyMediaList(pictures)
                }
            }
        }
        val preview = hasContentDescription(coast.name) and hasClickAction() and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        onNode(preview).performClick()
        runOnIdle { added.value = true }
        onNode(isSelectable() and hasContentDescription(coast.name)).assertIsSelected()
    }

    @Test
    fun aWebThumbnailDoesNotLoadUntilThePreviewGetsConsent() = runComposeUiTest {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val web = ReplyMedia("https://example.com/hills.png", "Hills", isImage = true)
        val requests = mutableListOf<String>()
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { source ->
                    requests.add(source)
                    delay(100)
                    png
                }) {
                    ReplyMediaList(listOf(coast, web))
                }
            }
        }
        val webThumbnail = onNode(isSelectable() and hasContentDescription(web.name))
        webThumbnail.performClick()
        runOnIdle { assertTrue(web.source !in requests) }
        onNodeWithText("example.com", substring = true).performClick()
        waitUntil { onAllNodes(hasContentDescription(web.name) and !isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        runOnIdle { assertEquals(1, requests.count { it == web.source }) }
    }

    @Test
    fun fullScreenUsesTheSameSelectionAndTogglesBothOverlaysTogether() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        setContent {
            HermesTheme {
                var request by remember { mutableStateOf<ViewerImage?>(null) }
                CompositionLocalProvider(LocalMediaLoader provides { png }, LocalOpenImage provides { request = it }) {
                    ReplyMediaList(listOf(coast, hills))
                    request?.let { ImageViewer(it) { request = null } }
                }
            }
        }

        val inDialog = hasAnyAncestor(isDialog())
        val coastPreview = hasContentDescription(coast.name) and hasClickAction() and !isSelectable()
        waitUntil { onAllNodes(coastPreview).fetchSemanticsNodes().size == 1 }
        onNode(coastPreview).performClick()
        val thumbnails = inDialog and isSelectable()
        val hillsInViewer = onNode(thumbnails and hasContentDescription(hills.name))
        val save = onNodeWithContentDescription("Save")
        hillsInViewer.performClick()
        hillsInViewer.assertIsSelected()
        val largeHills = inDialog and hasContentDescription(hills.name) and !isSelectable()
        waitUntil { onAllNodes(largeHills).fetchSemanticsNodes().isNotEmpty() }
        val picture = onNode(largeHills)
        picture.performMouseInput { click(center) }
        mainClock.advanceTimeBy(400)
        hillsInViewer.assertDoesNotExist()
        save.assertDoesNotExist()
        picture.performMouseInput { moveTo(center + Offset(30f, 0f)) }
        save.assertDoesNotExist()
        picture.performMouseInput { click(center) }
        mainClock.advanceTimeBy(400)
        hillsInViewer.assertIsSelected()
        save.assertExists()
        picture.performKeyInput { pressKey(Key.DirectionLeft) }
        onNode(thumbnails and hasContentDescription(coast.name)).assertIsSelected()
        hillsInViewer.performClick()
        onNodeWithContentDescription("Close").performClick()
        onNode(isSelectable() and hasContentDescription(hills.name)).assertIsSelected()
    }

    @Test
    fun aWebThumbnailInTheViewerAlsoNeedsConsentBeforeLoading() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val web = ReplyMedia("https://example.com/hills.png", "Hills", isImage = true)
        val requests = mutableListOf<String>()
        setContent {
            HermesTheme {
                var request by remember { mutableStateOf<ViewerImage?>(null) }
                CompositionLocalProvider(
                    LocalMediaLoader provides { source -> requests.add(source); png },
                    LocalOpenImage provides { request = it },
                ) {
                    ReplyMediaList(listOf(coast, web))
                    request?.let { ImageViewer(it) { request = null } }
                }
            }
        }
        val coastPreview = hasContentDescription(coast.name) and hasClickAction() and !isSelectable()
        waitUntil { onAllNodes(coastPreview).fetchSemanticsNodes().size == 1 }
        onNode(coastPreview).performClick()
        val inDialog = hasAnyAncestor(isDialog())
        onNode(inDialog and isSelectable() and hasContentDescription(web.name)).performClick()
        runOnIdle { assertTrue(web.source !in requests) }
        onNodeWithContentDescription("Save").assertIsNotEnabled()
        onNode(inDialog and hasText("example.com", substring = true)).performClick()
        waitUntil { onAllNodes(inDialog and hasContentDescription(web.name) and !isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        runOnIdle { assertTrue(web.source in requests) }
    }

    @Test
    fun chatGalleryKeepsItsPreviewAndBoundsWhileSwitchingAspectRatios() = runComposeUiTest {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val next = CompletableDeferred<ByteArray>()
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { if (it == coast.source) png else next.await() }) {
                    ReplyMediaList(listOf(coast, hills))
                }
            }
        }
        val coastPreview = hasContentDescription(coast.name) and !isSelectable()
        val hillsPreview = hasContentDescription(hills.name) and !isSelectable()
        waitUntil { onAllNodes(coastPreview).fetchSemanticsNodes().size == 1 }
        val before = onNode(coastPreview).fetchSemanticsNode().boundsInRoot
        onNode(isSelectable() and hasContentDescription(hills.name)).performClick()
        onNode(coastPreview).assertExists()
        onNode(hillsPreview).assertDoesNotExist()
        runOnIdle { next.complete(png(8, 20)) }
        waitUntil { onAllNodes(hillsPreview).fetchSemanticsNodes().size == 1 }
        assertEquals(before, onNode(hillsPreview).fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun tallGalleryPreviewDoesNotPaintOverTheReplyAboveIt() = runDesktopComposeUiTest(width = 900, height = 720) {
        val portrait = ReplyMedia("/portrait.png", "Portrait", isImage = true)
        val landscape = ReplyMedia("/landscape.png", "Landscape", isImage = true)
        val portraitBytes = png(8, 20)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { if (it == portrait.source) portraitBytes else png }) {
                    Column {
                        Box(Modifier.size(420.dp, 72.dp).background(Color.Magenta).testTag("reply above gallery")) {
                            Text("Here are the images.")
                        }
                        ReplyMediaList(listOf(portrait, landscape))
                    }
                }
            }
        }
        val preview = hasContentDescription(portrait.name) and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        val reply = onNodeWithTag("reply above gallery").captureToImage().toPixelMap()
        assertEquals(Color.Magenta, reply[reply.width / 2, reply.height - 2])
    }

    @Test
    fun aPanoramaKeepsAUsablePreviewHitTarget() = runComposeUiTest {
        val panorama = ReplyMedia("/panorama.png", "Panorama", isImage = true)
        val landscape = ReplyMedia("/landscape.png", "Landscape", isImage = true)
        val panoramaBytes = png(1280, 1)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { if (it == panorama.source) panoramaBytes else png }) {
                    ReplyMediaList(listOf(panorama, landscape))
                }
            }
        }
        val preview = hasContentDescription(panorama.name) and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        assertTrue(onNode(preview).fetchSemanticsNode().boundsInRoot.height >= 36f)
    }

    @Test
    fun inlineActionsWaitForTheSelectedImageToReplaceThePreviousImage() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val next = CompletableDeferred<ByteArray>()
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { if (it == coast.source) png else next.await() }) {
                    ReplyMediaList(listOf(coast, hills))
                }
            }
        }
        val coastPicture = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(coastPicture).fetchSemanticsNodes().size == 1 }
        onNode(isSelectable() and hasContentDescription(hills.name)).performClick()
        onNode(coastPicture).performMouseInput { moveTo(center) }
        onNodeWithContentDescription("Save Hills").assertIsNotEnabled()
        onNodeWithContentDescription("Open in app: Hills").assertIsNotEnabled()
        runOnIdle { next.complete(png(8, 20)) }
        waitUntil { onAllNodes(hasContentDescription(hills.name) and !isSelectable()).fetchSemanticsNodes().size == 1 }
        onNodeWithContentDescription("Save Hills").assertIsEnabled()
        onNodeWithContentDescription("Open in app: Hills").assertIsEnabled()
    }

    @Test
    fun fullScreenKeepsThePreviousPictureButDisablesSaveUntilTheNextIsReady() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val next = CompletableDeferred<ByteArray>()
        val gallery = ViewerGallery(listOf(coast, hills), ReplyImageGalleryState())
        val request = ViewerImage(coast.name, coast.source, gallery = gallery)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { if (it == coast.source) png else next.await() }) {
                    ImageViewer(request, onDismiss = {})
                }
            }
        }
        val coastPicture = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(coastPicture).fetchSemanticsNodes().size == 1 }
        onNode(isSelectable() and hasContentDescription(hills.name)).performClick()
        onNode(coastPicture).assertExists()
        onNodeWithContentDescription("Save").assertIsNotEnabled()
        runOnIdle { next.complete(png(8, 20)) }
        waitUntil { onAllNodes(hasContentDescription(hills.name) and !isSelectable()).fetchSemanticsNodes().size == 1 }
        onNode(coastPicture).assertDoesNotExist()
    }

    @Test
    fun doubleClickZoomsTheNewPictureAfterWaitingForItToLoad() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val next = CompletableDeferred<ByteArray>()
        val gallery = ViewerGallery(listOf(coast, hills), ReplyImageGalleryState())
        val request = ViewerImage(coast.name, coast.source, gallery = gallery)
        setContent {
            // The ground round a picture is black at night only; by day it is the page's own paper.
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalMediaLoader provides { if (it == coast.source) png else next.await() }) {
                    ImageViewer(request, onDismiss = {})
                }
            }
        }
        val coastPicture = onNode(hasContentDescription(coast.name) and !isSelectable())
        val hillsPicture = onNode(hasContentDescription(hills.name) and !isSelectable())
        waitUntil { onAllNodes(hasContentDescription(coast.name) and !isSelectable()).fetchSemanticsNodes().size == 1 }
        onNode(isSelectable() and hasContentDescription(hills.name)).performClick()
        coastPicture.performMouseInput { click(center) }
        runOnIdle { next.complete(png(8, 20, 0x00ff00)) }
        waitUntil { onAllNodes(hasContentDescription(hills.name) and !isSelectable()).fetchSemanticsNodes().size == 1 }
        val dialog = onNode(isDialog())
        fun picturePixel(): Color {
            val pixels = dialog.captureToImage().toPixelMap()
            return pixels[pixels.width / 4, pixels.height / 2]
        }
        assertEquals(Color.Black, picturePixel())
        hillsPicture.performMouseInput { doubleClick(center) }
        assertEquals(Color.Green, picturePixel())
    }

    @Test
    fun shrinkingToOneImageRestoresHiddenViewerToolbar() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val pictures = mutableStateOf(listOf(coast, hills))
        setContent {
            HermesTheme {
                var request by remember { mutableStateOf<ViewerImage?>(null) }
                CompositionLocalProvider(LocalMediaLoader provides { png }, LocalOpenImage provides { request = it }) {
                    ReplyMediaList(pictures.value)
                    request?.let { ImageViewer(it) { request = null } }
                }
            }
        }
        val inDialog = hasAnyAncestor(isDialog())
        val preview = hasContentDescription(coast.name) and hasClickAction() and !isSelectable()
        waitUntil { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        onNode(preview).performClick()
        val largeCoast = inDialog and hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(largeCoast).fetchSemanticsNodes().size == 1 }
        onNode(largeCoast).performMouseInput { click(center) }
        mainClock.advanceTimeBy(400)
        onNodeWithContentDescription("Close").assertDoesNotExist()
        runOnIdle { pictures.value = listOf(coast) }
        onNodeWithContentDescription("Close").assertExists()
        onNodeWithContentDescription("Save").assertExists()
    }

    @Test
    fun keyboardFocusRevealsActionsForAnUndecodableInlineImage() = runDesktopComposeUiTest(width = 900, height = 600) {
        // Not an SVG: a gateway SVG is drawn as a drawing (ReplySvg), not decoded as a picture.
        val diagram = ReplyMedia("/diagram.heic", "diagram.heic", isImage = true)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { "not a picture".encodeToByteArray() }) {
                    ReplyMediaList(listOf(diagram))
                }
            }
        }
        waitUntil { onAllNodes(hasText("Couldn’t load diagram.heic")).fetchSemanticsNodes().size == 1 }
        val save = onNodeWithContentDescription("Save diagram.heic")
        save.assertDoesNotExist()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        save.assertIsEnabled()
    }

    @Test
    fun failedSamePathRefreshShowsRetryInsteadOfThePreviousPicture() = runDesktopComposeUiTest(width = 900, height = 600) {
        val item = ReplyMedia("/output.png", "Output", isImage = true)
        var revision by mutableStateOf("first")
        var available = true
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaScope provides revision, LocalMediaLoader provides { if (available) png else null }) {
                    ReplyImage(item, webImageAllowed = true, onAllowWebImage = {})
                }
            }
        }
        val picture = hasContentDescription(item.name)
        waitUntil { onAllNodes(picture).fetchSemanticsNodes().size == 1 }
        runOnIdle {
            available = false
            revision = "second"
        }
        val retry = hasText(item.name, substring = true) and hasClickAction()
        waitUntil { onAllNodes(retry).fetchSemanticsNodes().size == 1 }
        onNode(picture).assertDoesNotExist()
        runOnIdle { available = true }
        onNode(retry).performClick()
        waitUntil { onAllNodes(picture).fetchSemanticsNodes().size == 1 }
    }

    @Test
    fun corruptSamePathRefreshDoesNotShowAnOlderPictureBesideSave() = runDesktopComposeUiTest(width = 900, height = 600) {
        val item = ReplyMedia("/output.png", "Output", isImage = true)
        val gallery = ViewerGallery(listOf(item), ReplyImageGalleryState()).apply { updateMediaScope("first") }
        val request = ViewerImage(item.name, item.source, gallery = gallery)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides {
                    if (gallery.mediaScope == "first") png else "corrupt".encodeToByteArray()
                }) {
                    ImageViewer(request, onDismiss = {})
                }
            }
        }
        val picture = hasContentDescription(item.name) and !isSelectable()
        waitUntil { onAllNodes(picture).fetchSemanticsNodes().size == 1 }
        runOnIdle { gallery.updateMediaScope("second") }
        waitUntil { onAllNodes(hasText("show this picture", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        onNode(picture).assertDoesNotExist()
        onNodeWithContentDescription("Save").assertIsEnabled()
    }

    @Test
    fun undecodableGalleryImageStillAllowsSaving() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val diagram = ReplyMedia("/diagram.svg", "diagram.svg", isImage = true)
        val gallery = ViewerGallery(listOf(coast, diagram), ReplyImageGalleryState())
        val request = ViewerImage(coast.name, coast.source, gallery = gallery)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides {
                    if (it == coast.source) png else "not a picture".encodeToByteArray()
                }) {
                    ImageViewer(request, onDismiss = {})
                }
            }
        }
        val coastPicture = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(coastPicture).fetchSemanticsNodes().size == 1 }
        onNode(isSelectable() and hasContentDescription(diagram.name)).performClick()
        waitUntil { onAllNodes(hasText("show this picture", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Save").assertIsEnabled()
    }

    @Test
    fun hoveringViewerToolbarKeepsControlsVisible() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val gallery = ViewerGallery(listOf(coast, hills), ReplyImageGalleryState())
        val request = ViewerImage(coast.name, coast.source, gallery = gallery)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { png }) {
                    ImageViewer(request, onDismiss = {})
                }
            }
        }
        val coastPicture = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(coastPicture).fetchSemanticsNodes().size == 1 }
        val save = onNodeWithContentDescription("Save")
        val saveCenter = save.fetchSemanticsNode().boundsInRoot.center
        // Hovering the toolbar keeps controls visible without flickering, while resting on the picture hides them.
        onNode(coastPicture).performMouseInput { enter(center) }
        mainClock.advanceTimeBy(2_500)
        waitForIdle()
        save.assertDoesNotExist()
        onNode(coastPicture).performMouseInput { moveTo(center + Offset(10f, 0f)) }
        waitForIdle()
        save.assertExists()
        onNode(coastPicture).performMouseInput { moveTo(saveCenter) }
        waitForIdle()
        mainClock.autoAdvance = false
        repeat(160) {
            mainClock.advanceTimeByFrame()
            save.assertExists()
        }
        mainClock.autoAdvance = true
        onNode(coastPicture).performMouseInput { moveTo(center + Offset(20f, 0f)) }
        mainClock.advanceTimeBy(2_500)
        waitForIdle()
        save.assertDoesNotExist()
    }

    @Test
    fun autoHideStaysHiddenAfterScrollWithoutPriorHover() = runDesktopComposeUiTest(width = 900, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
        val gallery = ViewerGallery(listOf(coast, hills), ReplyImageGalleryState())
        val request = ViewerImage(coast.name, coast.source, gallery = gallery)
        setContent {
            HermesTheme {
                CompositionLocalProvider(LocalMediaLoader provides { png }) {
                    ImageViewer(request, onDismiss = {})
                }
            }
        }
        val coastPicture = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(coastPicture).fetchSemanticsNodes().size == 1 }
        val save = onNodeWithContentDescription("Save")
        // Scroll without any preceding Enter/Move: Compose 1.13 records the pointer position and later
        // dispatches a synthetic Move when auto-hide removes the toolbar.
        onNode(coastPicture).performMouseInput {
            updatePointerTo(center)
            scroll(1f)
        }
        mainClock.advanceTimeBy(2_500)
        waitForIdle()
        save.assertDoesNotExist()
        onNode(coastPicture).performMouseInput { moveTo(center + Offset(10f, 0f)) }
        waitForIdle()
        save.assertExists()
    }

    @Test
    fun webImageConsentUsesFullInlineFrameAndMarginsInFullScreen() = runDesktopComposeUiTest(width = 360, height = 600) {
        val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
        val web = ReplyMedia("https://example.com/hills.png", "Hills", isImage = true)
        val requests = mutableListOf<String>()
        setContent {
            HermesTheme {
                var request by remember { mutableStateOf<ViewerImage?>(null) }
                CompositionLocalProvider(
                    LocalMediaLoader provides { source -> requests.add(source); png },
                    LocalOpenImage provides { request = it },
                ) {
                    ReplyMediaList(listOf(coast, web))
                    request?.let { ImageViewer(it) { request = null } }
                }
            }
        }
        val coastPreview = hasContentDescription(coast.name) and hasClickAction() and !isSelectable()
        waitUntil { onAllNodes(coastPreview).fetchSemanticsNodes().size == 1 }
        val frame = onNode(coastPreview).fetchSemanticsNode().boundsInRoot
        // Check full-screen viewer consent card has horizontal margins on a 360 dp viewport.
        onNode(coastPreview).performClick()
        val inDialog = hasAnyAncestor(isDialog())
        onNode(inDialog and isSelectable() and hasContentDescription(web.name)).performClick()
        val viewerConsent = onNode(inDialog and hasClickAction() and hasText("example.com", substring = true))
        val viewerBounds = viewerConsent.fetchSemanticsNode().boundsInRoot
        assertTrue(viewerBounds.left >= 16f, "Viewer consent touched left edge: ${viewerBounds.left}")
        assertTrue(viewerBounds.right <= 344f, "Viewer consent touched right edge: ${viewerBounds.right}")
        onNodeWithContentDescription("Close").performClick()

        // Inline consent fills the locked preview frame cleanly so tapping near the top of the frame also loads it.
        val inlineConsent = onNode(hasClickAction() and hasText("example.com", substring = true))
        val inlineBounds = inlineConsent.fetchSemanticsNode().boundsInRoot
        assertEquals(frame, inlineBounds)
        inlineConsent.performMouseInput { click(Offset(inlineBounds.width / 2f, 8f)) }
        waitUntil { onAllNodes(hasContentDescription(web.name) and !isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        runOnIdle { assertTrue(web.source in requests) }
    }

    @Test
    fun reusedPathKeepsReplyThumbnailsSeparate() = withReusedImage(::galleryReply) {
        assertEquals(Color.Red, imagePixel(thumbnail, 0), "Earlier reply thumbnail")
        assertEquals(Color.Blue, imagePixel(thumbnail, 1), "Later reply thumbnail")
        assertEquals(Color.Red, imagePixel(inlineImage, 0), "Earlier reply preview")
        assertEquals(Color.Blue, imagePixel(inlineImage, 1), "Later reply preview")
    }

    @Test
    fun reusedPathOpensTheTappedReplyFullScreen() = withReusedImage(::galleryReply) {
        assertViewerImages()
    }

    @Test
    fun reusedPathKeepsSentThumbnailsSeparate() = withReusedImage(::storedPrompt) {
        assertEquals(Color.Red, imagePixel(inlineImage, 0), "Earlier sent image")
        assertEquals(Color.Blue, imagePixel(inlineImage, 1), "Later sent image")
    }

    @Test
    fun reusedPathOpensTheTappedSentImageFullScreen() = withReusedImage(::storedPrompt) {
        assertViewerImages()
    }

    @Test
    fun sameNamedDraftUsesItsOwnThumbnailAndOriginal() = withImageChat { chat ->
        val draft = OutgoingAttachment("att-a", imageName, "image/png", png(64, 64, 0x0000ff), thumbnail = png(16, 16, 0x00ff00))
        // The compact composer shows names. Open its gallery to check the strip drawn from the local originals.
        val other = OutgoingAttachment("att-b", "hills.png", "image/png", png)
        runOnIdle { chat.draft = listOf(other, draft) }
        onNode(hasText(imageName) and hasClickAction()).performClick()
        onNodeWithContentDescription("Mark up").assertExists()
        val draftThumbnail = hasAnyAncestor(isDialog()) and isSelectable() and hasContentDescription(imageName)
        assertEquals(Color.Blue, imagePixel(draftThumbnail), "Draft viewer thumbnail")
        assertEquals(Color.Blue, viewerPixel(), "Draft original")

        // Once sent, a local photo can have both its own bytes and the same gateway path as the old reply.
        runOnIdle {
            chat.draft = emptyList()
            chat.messages += ChatMessage.User("row-2", "", attachments = listOf(
                ShownAttachment(draft.id, draft.name, draft.kind, draft.thumbnail, gatewayPath = imagePath, original = draft.bytes),
            ))
        }
        assertEquals(Color.Green, imagePixel(inlineImage, 1), "Sent thumbnail")
        onAllNodes(inlineImage)[1].performClick()
        assertEquals(Color.Blue, viewerPixel(), "Sent original")
        assertEquals(Color.Red, imagePixel(inlineImage, 0), "Earlier reply")
        assertEquals(1, chat.downloads.get())
    }

    private val imagePath = "/out/chart.png"
    private val imageName = imagePath.substringAfterLast('/')
    private val inlineImage = hasContentDescription(imageName) and hasClickAction() and !isSelectable() and !hasAnyAncestor(isDialog())
    private val thumbnail = hasContentDescription(imageName) and isSelectable() and !hasAnyAncestor(isDialog())

    // A second picture makes the selected image appear both in the preview and in the thumbnail strip.
    private fun galleryReply(key: String) = ChatMessage.Assistant(key, "MEDIA:$imagePath\nMEDIA:/hills.png")

    private fun storedPrompt(key: String) = ChatMessage.User(key, "", attachments = listOf(
        ShownAttachment("$key-r0", imageName, AttachmentKind.Image, gatewayPath = imagePath),
    ))

    private fun ComposeUiTest.imagePixel(matcher: SemanticsMatcher, index: Int = 0): Color {
        var color = Color.Transparent
        // The selectable node exists before its bitmap decodes. Accept either version here so stale pixels
        // fail the caller's colour assertion, not a timeout waiting for the expected version.
        waitUntil(timeoutMillis = 5_000) {
            val nodes = onAllNodes(matcher)
            val node = nodes.fetchSemanticsNodes().getOrNull(index) ?: return@waitUntil false
            if (node.boundsInRoot.isEmpty) return@waitUntil false
            val pixels = nodes[index].captureToImage().toPixelMap()
            color = pixels[pixels.width / 2, pixels.height / 2]
            color == Color.Red || color == Color.Blue || color == Color.Green
        }
        return color
    }

    private fun ComposeUiTest.viewerPixel(): Color {
        val color = imagePixel(hasAnyAncestor(isDialog()) and hasContentDescription(imageName) and !isSelectable())
        onNode(hasAnyAncestor(isDialog()) and hasContentDescription("Close")).performClick()
        waitUntil { onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        return color
    }

    private fun ComposeUiTest.assertViewerImages() {
        onAllNodes(inlineImage)[1].performClick()
        val later = viewerPixel()
        onAllNodes(inlineImage)[0].performClick()
        val earlier = viewerPixel()
        assertEquals(Color.Blue, later, "Later message full screen")
        assertEquals(Color.Red, earlier, "Earlier message full screen")
    }

    private fun withReusedImage(message: (String) -> ChatMessage, verify: ComposeUiTest.() -> Unit) =
        withImageChat(message("row-1")) { chat ->
            val blue = png(64, 64, 0x0000ff)
            runOnIdle {
                chat.current.set(blue)
                chat.messages += message("row-2")
            }
            waitUntil(timeoutMillis = 5_000) { onAllNodes(inlineImage).fetchSemanticsNodes().size == 2 }
            verify()
            assertEquals(2, chat.downloads.get(), "One download per message, including opening the viewer")

            // Drop the rows, not the session. Neither picture should need the file again on remount.
            val rows = chat.messages
            runOnIdle { chat.messages = emptyList() }
            onNode(inlineImage).assertDoesNotExist()
            runOnIdle { chat.messages = rows }
            waitUntil(timeoutMillis = 5_000) { onAllNodes(inlineImage).fetchSemanticsNodes().size == 2 }
            assertEquals(Color.Red, imagePixel(inlineImage, 0))
            assertEquals(Color.Blue, imagePixel(inlineImage, 1))
            assertEquals(2, chat.downloads.get(), "Remount")
        }

    private inner class ImageChat(first: ChatMessage) {
        var messages by mutableStateOf(listOf(first))
        var draft by mutableStateOf(emptyList<OutgoingAttachment>())
        val current = AtomicReference(png(64, 64, 0xff0000))
        val downloads = AtomicInteger()
        val release = CompletableDeferred<Unit>()
    }

    /** Mock only the file behind the path. Both the transcript and the dialog use the open chat's real cache. */
    private fun withImageChat(first: ChatMessage = galleryReply("row-1"), test: ComposeUiTest.(ImageChat) -> Unit) {
        val chat = ImageChat(first)
        val store = InMemoryKeyValueStore()
        val cookies = PersistentCookiesStorage(store)
        val client = createHttpClient(MockEngine { request ->
            if (request.url.encodedPath == "/api/files/download") {
                when (val path = request.url.parameters["path"]) {
                    imagePath -> {
                        val bytes = chat.current.get()
                        chat.downloads.incrementAndGet()
                        chat.release.await()
                        respond(bytes, HttpStatusCode.OK)
                    }
                    "/hills.png" -> respond(png, HttpStatusCode.OK)
                    else -> error("Unexpected image: $path")
                }
            } else respond("{}", headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }, cookies)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val models = ViewModelStore()
        try {
            val connection = GatewayConnection(AuthApi(client, cookies), { _, _ -> error("No socket") }, scope)
            val sessions = SessionsApi(client)
            runDesktopComposeUiTest(width = 400, height = 1500) {
                val vm = runOnUiThread {
                    ChatViewModel(
                        connection, ChatHost(connection, sessions, scope), LastChatStore(store), DraftStore(store),
                        ModelsApi(connection), MediaApi(client), SlashApi(connection), sessions, ProfilesApi(client),
                        SettingsStore(store, scope), PetApi(connection), JourneyApi(client), AudioApi(client),
                        NoVoiceRecorder, NoSpeechPlayer, scope, BotsApi(connection), { null },
                        object : VoiceKeepAlive {
                            override fun hold(onEnd: () -> Unit, onLost: () -> Unit) = false
                            override fun release() = Unit
                        }, NoDeviceDictation, { _, _ -> null },
                    ).also {
                        models.put("chat", it)
                        it.open(ChatTarget(SavedGateway("https://fixture.example"), "s1", "Chat"))
                    }
                }
                setContent {
                    HermesTheme {
                        var viewing by remember { mutableStateOf<ViewerImage?>(null) }
                        ChatView(
                            title = "Chat", state = ChatState(storedSessionId = "s1", historyLoaded = true, messages = chat.messages),
                            conversationKey = "s1", picker = ModelPickerState(), connected = true,
                            attachments = chat.draft, attachmentError = null, voiceChat = VoiceChatState(),
                            dictation = DictationState(), suggestions = emptyList(), sprite = null,
                            placeholder = "Message", notice = null, actions = vm,
                            onOpenSidebar = {}, onNewChat = null, onOpenMenu = null, onOpenModels = {},
                            onAttach = {}, onDictate = {}, onVoiceChat = {}, onOpenPets = {}, onViewImage = { viewing = it }, onNotice = {},
                        )
                        viewing?.let { image ->
                            ChatImageViewer(vm, image) { viewing = null }
                        }
                    }
                }
                // Hold the first response until the gallery preview and strip can share the in-flight load.
                waitUntil(timeoutMillis = 5_000) {
                    chat.downloads.get() > 0 && (first !is ChatMessage.Assistant || onAllNodes(thumbnail).fetchSemanticsNodes().size == 1)
                }
                runOnIdle { chat.release.complete(Unit) }
                assertEquals(Color.Red, imagePixel(inlineImage))
                if (first is ChatMessage.Assistant) assertEquals(Color.Red, imagePixel(thumbnail))
                assertEquals(1, chat.downloads.get(), "Initial image load")
                test(chat)
            }
        } finally {
            chat.release.complete(Unit)
            models.clear()
            scope.cancel()
            client.close()
        }
    }

    private val png = png(16, 12)

    private fun png(width: Int, height: Int, rgb: Int = 0) = ByteArrayOutputStream().use { output ->
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        image.setRGB(0, 0, width, height, IntArray(width * height) { rgb }, 0, width)
        ImageIO.write(image, "png", output)
        output.toByteArray()
    }
}
