// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.android

import android.Manifest
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.anuragkurumaddali.shutterkit.CameraContext
import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.CameraSession
import io.github.anuragkurumaddali.shutterkit.CameraState
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.PhotoOptions
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.Recording
import io.github.anuragkurumaddali.shutterkit.SaveLocation
import io.github.anuragkurumaddali.shutterkit.VideoOptions
import io.github.anuragkurumaddali.shutterkit.VideoResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** End to end on the emulator's virtual camera: open, frames, photos, videos, lens switch, close. */
@RunWith(AndroidJUnit4::class)
class CameraXSessionTest {
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val owner = TestOwner()
    private val photos = File(context.cacheDir, "photos")
    private lateinit var session: CameraSession

    @Before
    fun open() {
        photos.deleteRecursively()
        instrumentation.runOnMainSync { owner.registry.currentState = Lifecycle.State.RESUMED }
        session = CameraSession(CameraContext(context, owner))
    }

    @After
    fun close() {
        session.close()
        instrumentation.runOnMainSync { owner.registry.currentState = Lifecycle.State.DESTROYED }
        photos.deleteRecursively()
    }

    @Test
    fun opens_andDeliversUprightFramesAtTheLongSide() = runBlocking {
        val ready = awaitReady()
        assertTrue(Lens(Facing.BACK) in ready.capabilities.lenses)

        val frame = CompletableDeferred<IntArray>()
        session.setFrameAnalyzer({ f -> frame.complete(intArrayOf(f.width, f.height, f.rgba.size)) }, longSide = 320)
        val (width, height, bytes) = withTimeout(TIMEOUT_MS) { frame.await() }.toList()
        assertEquals(320, maxOf(width, height))
        assertEquals(width * height * 4, bytes)
        // The emulator runs in portrait, so an upright frame is taller than it is wide.
        assertTrue("${width}x$height should be portrait", height > width)
    }

    @Test
    fun takePhoto_savesToADirectory_withMetadataKeptOrStripped() = runBlocking {
        awaitReady()
        val kept = session.takePhoto(PhotoOptions(saveTo = SaveLocation.Directory(photos.path)))
        assertTrue("$kept", kept is PhotoResult.Saved)
        kept as PhotoResult.Saved
        assertTrue(kept.width > 0 && kept.height > kept.width)
        val keptExif = ExifInterface(File(checkNotNull(Uri.parse(kept.uri).path)).path)
        assertNotNull(keptExif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))

        val stripped = session.takePhoto(PhotoOptions(saveTo = SaveLocation.Directory(photos.path), keepMetadata = false))
        stripped as PhotoResult.Saved
        val strippedExif = ExifInterface(File(checkNotNull(Uri.parse(stripped.uri).path)).path)
        assertNull(strippedExif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertNull(strippedExif.getAttribute(ExifInterface.TAG_MAKE))
        assertNotNull(strippedExif.getAttribute(ExifInterface.TAG_ORIENTATION))
    }

    @Test
    fun takePhoto_savesToTheGallery() = runBlocking {
        awaitReady()
        val saved = session.takePhoto(PhotoOptions(saveTo = SaveLocation.Gallery(album = "ShutterKitTest")))
        assertTrue("$saved", saved is PhotoResult.Saved)
        val uri = Uri.parse((saved as PhotoResult.Saved).uri)
        assertEquals("content", uri.scheme)
        assertEquals(1, context.contentResolver.delete(uri, null, null))

        val stripped = session.takePhoto(PhotoOptions(saveTo = SaveLocation.Gallery(), keepMetadata = false))
        val strippedUri = Uri.parse((stripped as PhotoResult.Saved).uri)
        val exif = checkNotNull(context.contentResolver.openInputStream(strippedUri)).use { ExifInterface(it) }
        assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
        assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertNotNull(exif.getAttribute(ExifInterface.TAG_ORIENTATION))
        assertEquals(1, context.contentResolver.delete(strippedUri, null, null))
    }

    @Test
    fun addingAnAnalyzer_afterReady_doesNotRestartTheCamera() = runBlocking {
        awaitReady()
        val states = mutableListOf<CameraState>()
        val watcher = launch(Dispatchers.Default) { session.state.collect { states += it } }
        val frame = CompletableDeferred<Unit>()
        session.setFrameAnalyzer({ frame.complete(Unit) })
        withTimeout(TIMEOUT_MS) { frame.await() }
        val photo = session.takePhoto(PhotoOptions(saveTo = SaveLocation.Directory(photos.path)))
        watcher.cancel()
        assertTrue("$photo", photo is PhotoResult.Saved)
        assertTrue("states: $states", states.all { it is CameraState.Ready })
    }

    @Test
    fun takeBurst_savesEveryPhoto() = runBlocking {
        awaitReady()
        val burst = session.takeBurst(3, PhotoOptions(saveTo = SaveLocation.Directory(photos.path)))
        assertEquals(3, burst.filterIsInstance<PhotoResult.Saved>().map { it.uri }.distinct().size)
    }

    @Test
    fun everyListedMode_streamsFramesAndTakesPhotos() = runBlocking {
        val modes = awaitReady().capabilities.captureModes
        assertTrue("$modes", CaptureMode.AUTO in modes && CaptureMode.NATURAL in modes)
        for (mode in modes.reversed()) {
            assertTrue("$mode", session.setMode(mode))
            withTimeout(TIMEOUT_MS) { session.mode.first { it == mode } }
            // A new mode can restart the camera; a frame shows the new streams are running.
            val frame = CompletableDeferred<Unit>()
            session.setFrameAnalyzer({ frame.complete(Unit) })
            withTimeout(TIMEOUT_MS) { frame.await() }
            awaitReady()
            val photo = session.takePhoto(PhotoOptions(saveTo = SaveLocation.Directory(photos.path)))
            assertTrue("$mode: $photo", photo is PhotoResult.Saved)
        }
    }

    @Test
    fun setLens_switchesToTheFrontCamera_whenThereIsOne() = runBlocking {
        val front = Lens(Facing.FRONT)
        if (front !in awaitReady().capabilities.lenses) return@runBlocking
        session.setLens(front)
        val ready = withTimeout(TIMEOUT_MS) { session.state.first { it is CameraState.Ready && it.lens == front } }
        assertEquals(front, (ready as CameraState.Ready).lens)

        val lens = CompletableDeferred<Lens>()
        session.setFrameAnalyzer({ f -> lens.complete(f.lens) })
        assertEquals(front, withTimeout(TIMEOUT_MS) { lens.await() })
    }

    @Test
    fun reopeningTheSameCamera_isOnlyReadyOnceItReallyIs() = runBlocking {
        // A new session on a camera the previous one just released must not report a leftover OPEN as ready.
        repeat(5) {
            awaitReady()
            session.close()
            session = CameraSession(CameraContext(context, owner))
            val states = mutableListOf<CameraState>()
            val watcher = launch(Dispatchers.Default) { session.state.collect { states += it } }
            awaitReady()
            val photo = session.takePhoto(PhotoOptions(saveTo = SaveLocation.Directory(photos.path)))
            watcher.cancel()
            assertTrue("$photo", photo is PhotoResult.Saved)
            val firstReady = states.indexOfFirst { it is CameraState.Ready }
            assertTrue("states: $states", states.drop(firstReady).all { it is CameraState.Ready })
        }
    }

    @Test
    fun close_movesToClosed_andLaterPhotosFail() = runBlocking {
        awaitReady()
        session.close()
        assertEquals(CameraState.Closed, session.state.value)
        assertTrue(session.takePhoto() is PhotoResult.Failed)
    }

    @Test
    fun recording_toADirectory_savesAPlayableVideo_andPhotosWorkAfterwards() = runBlocking {
        awaitReady()
        val recording = session.startRecording(VideoOptions(saveTo = SaveLocation.Directory(photos.path)))
        awaitRecorded(recording, 1_000)
        assertTrue("${session.state.value}", session.state.value is CameraState.Ready)
        val during = session.takePhoto(PhotoOptions(saveTo = SaveLocation.Directory(photos.path)))
        assertTrue("$during", during is PhotoResult.Saved)
        val saved = withTimeout(TIMEOUT_MS) { recording.stop() }
        assertTrue("$saved", saved is VideoResult.Saved)
        saved as VideoResult.Saved
        assertTrue("${saved.durationMs}", saved.durationMs >= 1_000)
        val file = File(checkNotNull(Uri.parse(saved.uri).path))
        assertTrue(file.length() > 0)
        assertTrue(playableMs(saved.uri) > 0)

        awaitReady()
        val photo = session.takePhoto(PhotoOptions(saveTo = SaveLocation.Directory(photos.path)))
        assertTrue("$photo", photo is PhotoResult.Saved)
    }

    @Test
    fun recording_paused_doesNotCountTime() = runBlocking {
        awaitReady()
        val recording = session.startRecording(VideoOptions(saveTo = SaveLocation.Directory(photos.path)))
        awaitRecorded(recording, 500)
        recording.pause()
        delay(300)
        val before = recording.elapsedMs.value
        delay(1_500)
        assertTrue("${recording.elapsedMs.value} vs $before", recording.elapsedMs.value - before < 300)
        recording.resume()
        awaitRecorded(recording, before + 500)
        val saved = withTimeout(TIMEOUT_MS) { recording.stop() }
        assertTrue("$saved", saved is VideoResult.Saved)
    }

    @Test
    fun recording_toTheGallery_savesAContentUri() = runBlocking {
        awaitReady()
        val recording = session.startRecording(VideoOptions(saveTo = SaveLocation.Gallery(album = "ShutterKitTest")))
        awaitRecorded(recording, 500)
        val saved = withTimeout(TIMEOUT_MS) { recording.stop() }
        assertTrue("$saved", saved is VideoResult.Saved)
        val uri = Uri.parse((saved as VideoResult.Saved).uri)
        assertEquals("content", uri.scheme)
        assertTrue(playableMs(saved.uri) > 0)
        assertEquals(1, context.contentResolver.delete(uri, null, null))
    }

    @Test
    fun recording_maxDuration_stopsOnItsOwn() = runBlocking {
        awaitReady()
        val recording = session.startRecording(VideoOptions(saveTo = SaveLocation.Directory(photos.path), maxDurationMs = 1_000))
        awaitRecorded(recording, 1_000)
        delay(2_000)
        val saved = withTimeout(TIMEOUT_MS) { recording.stop() }
        assertTrue("$saved", saved is VideoResult.Saved)
        assertTrue("${(saved as VideoResult.Saved).durationMs}", saved.durationMs in 1_000L until 2_000L)
    }

    @Test
    fun recording_withSound_needsTheMicrophonePermission() = runBlocking {
        awaitReady()
        val recording = session.startRecording(VideoOptions(saveTo = SaveLocation.Directory(photos.path), withAudio = true))
        assertEquals(VideoResult.Failed(CameraError.PermissionDenied), withTimeout(TIMEOUT_MS) { recording.stop() })
        assertTrue(photos.listFiles().isNullOrEmpty())
    }

    @Test
    fun close_stopsAndSavesTheActiveRecording() = runBlocking {
        awaitReady()
        val recording = session.startRecording(VideoOptions(saveTo = SaveLocation.Directory(photos.path)))
        awaitRecorded(recording, 1_000)
        session.close()
        val saved = withTimeout(TIMEOUT_MS) { recording.stop() }
        assertTrue("$saved", saved is VideoResult.Saved)
        assertTrue(playableMs((saved as VideoResult.Saved).uri) > 0)
    }

    private suspend fun awaitRecorded(recording: Recording, ms: Long) {
        withTimeoutOrNull(TIMEOUT_MS) { recording.elapsedMs.first { it >= ms } }
            ?: throw AssertionError("The recording never reached $ms ms: ${recording.stop()}")
    }

    private fun playableMs(uri: String): Long = MediaMetadataRetriever().run {
        try {
            setDataSource(context, Uri.parse(uri))
            extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0
        } finally {
            release()
        }
    }

    private suspend fun awaitReady(): CameraState.Ready =
        withTimeout(TIMEOUT_MS) { session.state.first { it is CameraState.Ready || it is CameraState.Failed } }
            .let { it as? CameraState.Ready ?: throw AssertionError("Camera failed to open: $it") }

    private class TestOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}
