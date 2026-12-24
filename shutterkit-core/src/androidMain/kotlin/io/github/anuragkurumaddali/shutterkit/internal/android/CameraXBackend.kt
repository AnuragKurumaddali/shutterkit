// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import io.github.anuragkurumaddali.shutterkit.CameraCapabilities
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.FlashMode
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.LogLevel
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.ShutterKitLogger
import io.github.anuragkurumaddali.shutterkit.VideoResult
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendEvent
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendException
import io.github.anuragkurumaddali.shutterkit.internal.backend.CameraBackend
import io.github.anuragkurumaddali.shutterkit.internal.backend.CameraDescriptor
import io.github.anuragkurumaddali.shutterkit.internal.backend.FailureReason
import io.github.anuragkurumaddali.shutterkit.internal.backend.FrameRequest
import io.github.anuragkurumaddali.shutterkit.internal.backend.PhotoRequest
import io.github.anuragkurumaddali.shutterkit.internal.backend.PreviewSurface
import io.github.anuragkurumaddali.shutterkit.internal.backend.RecordingEvent
import io.github.anuragkurumaddali.shutterkit.internal.backend.VideoRequest
import io.github.anuragkurumaddali.shutterkit.internal.policy.displayRotationFor
import io.github.anuragkurumaddali.shutterkit.internal.policy.uprightToSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt
import androidx.camera.core.CameraState as XCameraState

/**
 * CameraX translation of [CameraBackend]. CameraX wants binding and LiveData on the main thread, so those calls
 * hop there; frames are converted on a dedicated analysis thread and saved photos are finished on an I/O thread.
 * The video stream is bound only while a recording runs, in place of frame analysis, so it costs photos and frames
 * nothing the rest of the time.
 */
@OptIn(ExperimentalCamera2Interop::class)
internal class CameraXBackend(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val logger: ShutterKitLogger,
) : CameraBackend {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val main = Executor { mainHandler.post(it) }.asCoroutineDispatcher()
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "ShutterKit analysis") }
    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "ShutterKit photos") }

    // A recording cut off by close() finalizes after the executor has shut down; CameraX mustn't crash on that.
    private val videoEvents = Executor {
        try {
            ioExecutor.execute(it)
        } catch (_: RejectedExecutionException) {
        }
    }
    private val photos = PhotoWriter(context)
    private val converter = FrameConverter()

    private var events: (BackendEvent) -> Unit = {}
    private var provider: ProcessCameraProvider? = null
    private var extensions: ExtensionsManager? = null
    private var infos: Map<String, CameraInfo> = emptyMap()
    private var camera: Camera? = null
    private var openInfo: CameraInfo? = null
    private var useCases: List<UseCase> = emptyList()
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var video: ActiveVideo? = null
    @Volatile private var analysis: ImageAnalysis? = null

    /** Whether Open has been reported for the current binding. See [analyze]. */
    private val streaming = AtomicBoolean(false)
    private var analysisLongSide = DEFAULT_LONG_SIDE
    private var surface: PreviewSurface? = null
    private var flash = FlashMode.OFF
    private var mode: CaptureMode? = null

    @Volatile private var lens = Lens(Facing.BACK)

    @Volatile private var frameRequest: FrameRequest? = null

    @Volatile override var deviceRotationDegrees: Int = displayRotation()
        private set

    private val stateObserver = Observer<XCameraState> { onCameraState(it) }

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) = events(BackendEvent.Restarted)
    }

    private val orientation = object : OrientationEventListener(context) {
        override fun onOrientationChanged(degrees: Int) {
            if (degrees == ORIENTATION_UNKNOWN) return
            val rotation = displayRotationFor(degrees, deviceRotationDegrees)
            if (rotation == deviceRotationDegrees) return
            deviceRotationDegrees = rotation
            imageCapture?.targetRotation = surfaceRotation(rotation)
            videoCapture?.targetRotation = surfaceRotation(rotation)
            analysis?.targetRotation = surfaceRotation(rotation)
        }
    }

    override fun attach(events: (BackendEvent) -> Unit) {
        this.events = events
        mainHandler.post {
            lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
            if (orientation.canDetectOrientation()) orientation.enable()
        }
    }

    override suspend fun cameras(): List<CameraDescriptor> = withContext(main) {
        val provider = provider()
        val extensions = extensions(provider)
        val found = provider.availableCameraInfos.mapNotNull { info ->
            val facing = when (info.lensFacing) {
                CameraSelector.LENS_FACING_BACK -> Facing.BACK
                CameraSelector.LENS_FACING_FRONT -> Facing.FRONT
                else -> return@mapNotNull null
            }
            val id = Camera2CameraInfo.from(info).cameraId
            CameraDescriptor(id, facing, info.intrinsicZoomRatio, offeredModes(extensions, info.cameraSelector)) to info
        }
        infos = found.associate { (descriptor, info) -> descriptor.id to info }
        found.map { it.first }
    }

    override suspend fun open(id: String, lens: Lens, mode: CaptureMode?): CameraCapabilities = withContext(main) {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            throw BackendException(FailureReason.PERMISSION_DENIED, "The camera permission isn't granted")
        }
        val info = infos[id] ?: throw BackendException(FailureReason.NO_CAMERA, "Camera $id is gone")
        this@CameraXBackend.lens = lens
        openInfo = info
        this@CameraXBackend.mode = mode
        bind(info)
        capabilities(info)
    }

    override suspend fun close() {
        withContext(main) {
            unbind()
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            orientation.disable()
        }
        analysisExecutor.shutdown()
        ioExecutor.shutdown()
    }

    override suspend fun setMode(mode: CaptureMode?) = onMain {
        this.mode = mode
        openInfo?.let(::bind)
    }

    override suspend fun setZoom(ratio: Float) = onMain { camera?.cameraControl?.setZoomRatio(ratio) }

    override suspend fun setFlash(mode: FlashMode) = onMain {
        flash = mode
        imageCapture?.flashMode = flashMode(mode)
    }

    override suspend fun setTorch(on: Boolean) = onMain { camera?.cameraControl?.enableTorch(on) }

    override suspend fun setExposureCompensation(ev: Float) = onMain {
        val camera = camera ?: return@onMain
        val step = camera.cameraInfo.exposureState.exposureCompensationStep.toFloat()
        if (step > 0f) camera.cameraControl.setExposureCompensationIndex((ev / step).roundToInt())
    }

    override suspend fun setFocusPoint(point: NormalizedPoint?) = onMain {
        val camera = camera ?: return@onMain
        val capture = imageCapture ?: return@onMain
        if (point == null) {
            camera.cameraControl.cancelFocusAndMetering()
            return@onMain
        }
        // The factory works in the sensor's own orientation; points arrive upright like frames and photos.
        val rotation = camera.cameraInfo.getSensorRotationDegrees(surfaceRotation(deviceRotationDegrees))
        val sensor = uprightToSource(point, rotation)
        val meteringPoint = SurfaceOrientedMeteringPointFactory(1f, 1f, capture).createPoint(sensor.x, sensor.y)
        // The caller decides when the point moves, so it mustn't drift back to the centre on a timer.
        val action = FocusMeteringAction.Builder(meteringPoint, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .disableAutoCancel()
            .build()
        camera.cameraControl.startFocusAndMetering(action)
    }

    override suspend fun setLocks(exposure: Boolean, whiteBalance: Boolean) = onMain {
        val camera = camera ?: return@onMain
        val options = CaptureRequestOptions.Builder()
            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, exposure)
            .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, whiteBalance)
            .build()
        Camera2CameraControl.from(camera.cameraControl).addCaptureRequestOptions(options)
    }

    override suspend fun setFrameAnalysis(request: FrameRequest?) = onMain {
        frameRequest = request
        // The analysis stream stays bound so attaching an analyzer doesn't restart the camera; only a new size
        // needs the streams rebuilt.
        if (request != null && request.longSide != analysisLongSide) {
            analysisLongSide = request.longSide
            openInfo?.let(::bind)
        }
    }

    override suspend fun setPreview(surface: PreviewSurface?) = onMain {
        this.surface = surface
        useCases.filterIsInstance<Preview>().forEach { it.surfaceProvider = surface?.provider }
    }

    override suspend fun takePhoto(request: PhotoRequest): PhotoResult.Saved {
        val capture = withContext(main) { imageCapture } ?: throw BackendException(FailureReason.PLATFORM, "No camera bound")
        val target = photos.target(request)
        val uri = suspendCancellableCoroutine<android.net.Uri?> { continuation ->
            capture.takePicture(
                target.options,
                ioExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        val saved = output.savedUri ?: target.fileUri
                        // Cancelled before the photo was written: nothing may be left behind.
                        if (!continuation.isActive) saved?.let { deleteMedia(context, it) } else continuation.resume(saved)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        continuation.resumeWithException(captureFailure(exception))
                    }
                },
            )
        }
        uri ?: throw BackendException(FailureReason.STORAGE, "CameraX didn't say where the photo went")
        return withContext(ioExecutor.asCoroutineDispatcher()) { photos.finish(uri, request.keepMetadata) }
    }

    // RECORD_AUDIO is checked before audio is enabled.
    @SuppressLint("MissingPermission")
    override suspend fun startRecording(request: VideoRequest, events: (RecordingEvent) -> Unit) = onMain {
        val info = openInfo ?: throw BackendException(FailureReason.PLATFORM, "No camera bound")
        if (request.withAudio &&
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            throw BackendException(FailureReason.PERMISSION_DENIED, "Recording sound needs the microphone permission")
        }
        // 4:3 like the other streams, so the video shows what the preview showed.
        val recorder = Recorder.Builder().setAspectRatio(AspectRatio.RATIO_4_3).build()
        val capture = VideoCapture.Builder(recorder).setTargetRotation(surfaceRotation(deviceRotationDegrees)).build()
        val pending = pendingVideo(context, recorder, request.saveTo)
        val finished = CompletableDeferred<Unit>()
        val recording = try {
            bind(info, capture)
            (if (request.withAudio) pending.withAudioEnabled() else pending)
                .start(videoEvents) { event -> onVideoEvent(event, capture, finished, recordingEvents = events) }
        } catch (e: Exception) {
            // Without a recording nothing would ever put the photo and frame streams back.
            bind(info)
            throw e
        }
        video = ActiveVideo(recording, finished)
    }

    override suspend fun pauseRecording() = onMain { video?.recording?.pause() }

    override suspend fun resumeRecording() = onMain { video?.recording?.resume() }

    override suspend fun stopRecording() {
        val active = withContext(main) { video?.also { it.recording.stop() } } ?: return
        active.finished.await()
    }

    private fun onVideoEvent(
        event: VideoRecordEvent,
        capture: VideoCapture<Recorder>,
        finished: CompletableDeferred<Unit>,
        recordingEvents: (RecordingEvent) -> Unit,
    ) {
        if (event !is VideoRecordEvent.Finalize) {
            // No frames flow while recording, so video progress is what shows this binding is running. See analyze.
            if (streaming.compareAndSet(false, true)) events(BackendEvent.Open)
            recordingEvents(RecordingEvent.Progress(event.recordingStats.recordedDurationNanos / NANOS_PER_MILLI))
            return
        }
        recordingEvents(videoOutcome(event))
        mainHandler.post {
            if (video?.finished === finished) video = null
            // Back to the photo streams, unless the camera has already been rebound or released.
            if (videoCapture === capture) {
                openInfo?.let { info ->
                    try {
                        bind(info)
                    } catch (e: BackendException) {
                        events(BackendEvent.Failed(e))
                    }
                }
            }
            finished.complete(Unit)
        }
    }

    private fun videoOutcome(event: VideoRecordEvent.Finalize): RecordingEvent {
        val uri = event.outputResults.outputUri
        if (uri != Uri.EMPTY && event.error in KEPT_VIDEO_ERRORS) {
            return RecordingEvent.Finished(VideoResult.Saved(uri.toString(), event.recordingStats.recordedDurationNanos / NANOS_PER_MILLI))
        }
        // Whatever CameraX left behind isn't a playable video.
        if (uri != Uri.EMPTY) deleteMedia(context, uri)
        val storage = event.error == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE ||
            event.error == VideoRecordEvent.Finalize.ERROR_INVALID_OUTPUT_OPTIONS
        return RecordingEvent.Failed(
            BackendException(
                if (storage) FailureReason.STORAGE else FailureReason.PLATFORM,
                "CameraX couldn't record the video (error ${event.error})",
                event.cause,
            ),
        )
    }

    private suspend fun provider(): ProcessCameraProvider = provider ?: suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    continuation.resume(future.get().also { provider = it })
                } catch (e: java.util.concurrent.ExecutionException) {
                    continuation.resumeWithException(BackendException(FailureReason.PLATFORM, "CameraX didn't start", e.cause))
                }
            },
            mainHandler::post,
        )
    }

    private suspend fun extensions(provider: ProcessCameraProvider): ExtensionsManager? =
        extensions ?: suspendCancellableCoroutine { continuation ->
            val future = ExtensionsManager.getInstanceAsync(context, provider)
            future.addListener(
                {
                    val manager = try {
                        future.get()
                    } catch (e: java.util.concurrent.ExecutionException) {
                        log(LogLevel.WARN, "Camera extensions couldn't be loaded; only AUTO and NATURAL are offered", e.cause)
                        null
                    }
                    extensions = manager
                    continuation.resume(manager)
                },
                mainHandler::post,
            )
        }

    /** Frames are always streamed, so an extension that can't run alongside image analysis isn't offered. */
    private fun offeredModes(extensions: ExtensionsManager?, selector: CameraSelector): Set<CaptureMode> {
        extensions ?: return emptySet()
        return EXTENSION_MODES.filterValues {
            extensions.isExtensionAvailable(selector, it) && extensions.isImageAnalysisSupported(selector, it)
        }.keys
    }

    private fun bind(info: CameraInfo, video: VideoCapture<Recorder>? = null) {
        val provider = provider ?: return
        unbind()
        val rotation = surfaceRotation(deviceRotationDegrees)
        // One aspect ratio for everything, so frames, photos and the preview all show the same picture.
        val fourByThree = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
        val preview = Preview.Builder().setResolutionSelector(fourByThree).build()
        preview.surfaceProvider = surface?.provider
        val capture = ImageCapture.Builder()
            .setResolutionSelector(fourByThree)
            .setCaptureMode(
                if (mode == CaptureMode.NATURAL) {
                    ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                } else {
                    ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                },
            )
            .setFlashMode(flashMode(flash))
            .setTargetRotation(rotation)
            .build()
        // CameraX can't run frame analysis next to a video stream on many cameras, the emulator's included, so
        // frames pause while recording rather than recording working only on some phones.
        val analysis = if (video == null) analysisUseCase(analysisLongSide, rotation) else null
        val bound = listOfNotNull(preview, capture, analysis, video)
        streaming.set(false)
        val camera = try {
            // CameraX extensions can't drive a video stream, so a recording uses the plain camera.
            val extension = if (video == null) mode?.let(EXTENSION_MODES::get) else null
            val selector = if (extension == null) {
                info.cameraSelector
            } else {
                checkNotNull(extensions).getExtensionEnabledCameraSelector(info.cameraSelector, extension)
            }
            provider.bindToLifecycle(lifecycleOwner, selector, *bound.toTypedArray())
        } catch (e: IllegalArgumentException) {
            throw BackendException(FailureReason.UNSUPPORTED, e.message ?: "This camera can't run these streams", e)
        } catch (e: IllegalStateException) {
            throw BackendException(FailureReason.PLATFORM, e.message ?: "CameraX refused to bind", e)
        }
        this.camera = camera
        useCases = bound
        imageCapture = capture
        videoCapture = video
        this.analysis = analysis
        camera.cameraInfo.cameraState.observeForever(stateObserver)
    }

    private fun unbind() {
        camera?.cameraInfo?.cameraState?.removeObserver(stateObserver)
        if (useCases.isNotEmpty()) provider?.unbind(*useCases.toTypedArray())
        camera = null
        useCases = emptyList()
        imageCapture = null
        videoCapture = null
        analysis = null
    }

    private fun analysisUseCase(longSide: Int, rotation: Int): ImageAnalysis {
        val size = android.util.Size(longSide, longSide * 3 / 4)
        val selector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
            .build()
        return ImageAnalysis.Builder()
            .setResolutionSelector(selector)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setTargetRotation(rotation)
            .build()
            .also { useCase -> useCase.setAnalyzer(analysisExecutor) { image -> analyze(image, useCase) } }
    }

    private fun analyze(image: ImageProxy, from: ImageAnalysis) {
        image.use {
            // A frame left over from a previous binding says nothing about this one.
            if (from !== analysis) return
            // The camera state replays its last value, which can be a stale OPEN from the session before. A frame
            // from this binding's own stream is the reliable sign that photos will work now.
            if (streaming.compareAndSet(false, true)) events(BackendEvent.Open)
            val request = frameRequest ?: return
            if (!request.throttle.tryAcquire(image.imageInfo.timestamp)) return
            val frame = converter.convert(image, lens, request.longSide)
            try {
                request.analyzer.analyze(frame)
            } catch (e: RuntimeException) {
                log(LogLevel.ERROR, "Frame analyzer threw; the frame was skipped", e)
            }
        }
    }

    private fun onCameraState(state: XCameraState) {
        val error = state.error
        // OPEN is reported by the first frame instead; see analyze.
        if (state.type == XCameraState.Type.OPEN && error == null) return
        streaming.set(false)
        val failed = error != null && error.code != XCameraState.ERROR_OTHER_RECOVERABLE_ERROR
        events(if (failed) BackendEvent.Failed(cameraFailure(checkNotNull(error))) else BackendEvent.Opening)
    }

    private fun capabilities(info: CameraInfo): CameraCapabilities {
        val zoom = info.zoomState.value
        val exposure = info.exposureState
        val step = if (exposure.isExposureCompensationSupported) exposure.exposureCompensationStep.toFloat() else 0f
        val characteristics = Camera2CameraInfo.from(info)
        return CameraCapabilities(
            lenses = emptyList(),
            zoomRange = if (zoom != null) zoom.minZoomRatio..zoom.maxZoomRatio else 1f..1f,
            exposureRangeEv = exposure.exposureCompensationRange.let { it.lower * step..it.upper * step },
            exposureStepEv = step,
            flashModes = if (info.hasFlashUnit()) FlashMode.entries.toSet() else setOf(FlashMode.OFF),
            hasTorch = info.hasFlashUnit(),
            captureModes = emptySet(),
            supportsExposureLock =
                characteristics.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true,
            supportsWhiteBalanceLock =
                characteristics.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE) == true,
        )
    }

    private fun displayRotation(): Int {
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        return when (display?.rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
    }

    private suspend fun onMain(block: () -> Unit) = withContext(main) { block() }

    private fun log(level: LogLevel, message: String, error: Throwable?) {
        // A throwing logger mustn't escape into a CameraX callback.
        try {
            logger.log(level, message, error)
        } catch (_: Exception) {
        }
    }
}

private const val DEFAULT_LONG_SIDE = 640
private const val NANOS_PER_MILLI = 1_000_000L

/** Ways a recording can end early that still leave a finished, playable file. */
private val KEPT_VIDEO_ERRORS = setOf(
    VideoRecordEvent.Finalize.ERROR_NONE,
    VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE,
    VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE,
    VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED,
    VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED,
)

private class ActiveVideo(val recording: androidx.camera.video.Recording, val finished: CompletableDeferred<Unit>)

/** The CameraX extension behind each capture mode that has one. NATURAL and the plain camera use none. */
private val EXTENSION_MODES = mapOf(
    CaptureMode.AUTO to ExtensionMode.AUTO,
    CaptureMode.HDR to ExtensionMode.HDR,
    CaptureMode.NIGHT to ExtensionMode.NIGHT,
    CaptureMode.PORTRAIT to ExtensionMode.BOKEH,
)

private fun surfaceRotation(degrees: Int): Int = when (degrees) {
    90 -> Surface.ROTATION_90
    180 -> Surface.ROTATION_180
    270 -> Surface.ROTATION_270
    else -> Surface.ROTATION_0
}

private fun flashMode(mode: FlashMode): Int = when (mode) {
    FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
    FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
    FlashMode.ON -> ImageCapture.FLASH_MODE_ON
}

private fun cameraFailure(error: XCameraState.StateError): BackendException {
    val reason = when (error.code) {
        XCameraState.ERROR_CAMERA_IN_USE, XCameraState.ERROR_MAX_CAMERAS_IN_USE -> FailureReason.CAMERA_IN_USE
        XCameraState.ERROR_CAMERA_REMOVED -> FailureReason.NO_CAMERA
        else -> FailureReason.PLATFORM
    }
    return BackendException(reason, "CameraX reported camera error ${error.code}", error.cause)
}

private fun captureFailure(e: ImageCaptureException): BackendException {
    val reason = if (e.imageCaptureError == ImageCapture.ERROR_FILE_IO) FailureReason.STORAGE else FailureReason.PLATFORM
    return BackendException(reason, e.message ?: "The photo couldn't be taken", e)
}
