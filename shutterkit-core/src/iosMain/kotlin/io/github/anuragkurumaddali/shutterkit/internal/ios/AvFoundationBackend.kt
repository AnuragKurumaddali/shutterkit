// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class, BetaInteropApi::class)

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.CameraCapabilities
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.FlashMode
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.LogLevel
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.SaveLocation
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
import io.github.anuragkurumaddali.shutterkit.internal.policy.uprightToSource
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cValue
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ptr
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceDiscoverySession
import platform.AVFoundation.AVCaptureDeviceFormat
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureDevicePositionBack
import platform.AVFoundation.AVCaptureDevicePositionFront
import platform.AVFoundation.AVCaptureDevicePositionUnspecified
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInDualCamera
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInDualWideCamera
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInTelephotoCamera
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInTripleCamera
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInUltraWideCamera
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInWideAngleCamera
import platform.AVFoundation.AVCaptureExposureModeContinuousAutoExposure
import platform.AVFoundation.AVCaptureExposureModeLocked
import platform.AVFoundation.AVCaptureFlashModeAuto
import platform.AVFoundation.AVCaptureFlashModeOff
import platform.AVFoundation.AVCaptureFileOutput
import platform.AVFoundation.AVCaptureFileOutputRecordingDelegateProtocol
import platform.AVFoundation.AVCaptureFlashModeOn
import platform.AVFoundation.AVCaptureFocusModeContinuousAutoFocus
import platform.AVFoundation.AVCaptureMovieFileOutput
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCapturePhoto
import platform.AVFoundation.AVCapturePhotoCaptureDelegateProtocol
import platform.AVFoundation.AVCapturePhotoFileDataRepresentationCustomizerProtocol
import platform.AVFoundation.AVCapturePhotoOutput
import platform.AVFoundation.AVCapturePhotoQualityPrioritizationQuality
import platform.AVFoundation.AVCapturePhotoSettings
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureSessionErrorKey
import platform.AVFoundation.AVCaptureSessionInterruptionReasonKey
import platform.AVFoundation.AVCaptureSessionInterruptionReasonVideoDeviceInUseByAnotherClient
import platform.AVFoundation.AVCaptureSessionPresetHigh
import platform.AVFoundation.AVCaptureSessionPresetPhoto
import platform.AVFoundation.AVCaptureSessionRuntimeErrorNotification
import platform.AVFoundation.AVCaptureSessionWasInterruptedNotification
import platform.AVFoundation.AVCaptureTorchModeOff
import platform.AVFoundation.AVCaptureTorchModeOn
import platform.AVFoundation.AVCaptureVideoDataOutput
import platform.AVFoundation.AVCaptureVideoDataOutputSampleBufferDelegateProtocol
import platform.AVFoundation.AVCaptureVideoOrientationLandscapeRight
import platform.AVFoundation.AVCaptureWhiteBalanceModeContinuousAutoWhiteBalance
import platform.AVFoundation.AVCaptureWhiteBalanceModeLocked
import platform.AVFoundation.AVErrorApplicationIsNotAuthorizedToUseDevice
import platform.AVFoundation.AVErrorDeviceNotConnected
import platform.AVFoundation.AVErrorDeviceWasDisconnected
import platform.AVFoundation.AVErrorRecordingSuccessfullyFinishedKey
import platform.AVFoundation.AVErrorUnknown
import platform.AVFoundation.AVFrameRateRange
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVVideoCodecKey
import platform.AVFoundation.AVVideoCodecTypeJPEG
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.automaticallyAdjustsVideoHDREnabled
import platform.AVFoundation.automaticallyEnablesLowLightBoostWhenAvailable
import platform.AVFoundation.constituentDevices
import platform.AVFoundation.deviceType
import platform.AVFoundation.exposureMode
import platform.AVFoundation.exposurePointOfInterest
import platform.AVFoundation.exposurePointOfInterestSupported
import platform.AVFoundation.fileDataRepresentation
import platform.AVFoundation.fileDataRepresentationWithCustomizer
import platform.AVFoundation.focusMode
import platform.AVFoundation.focusPointOfInterest
import platform.AVFoundation.focusPointOfInterestSupported
import platform.AVFoundation.hasFlash
import platform.AVFoundation.hasTorch
import platform.AVFoundation.isDepthDataDeliveryEnabled
import platform.AVFoundation.isDepthDataDeliverySupported
import platform.AVFoundation.isExposureModeSupported
import platform.AVFoundation.isFocusModeSupported
import platform.AVFoundation.isTorchModeSupported
import platform.AVFoundation.isWhiteBalanceModeSupported
import platform.AVFoundation.lowLightBoostSupported
import platform.AVFoundation.maxAvailableVideoZoomFactor
import platform.AVFoundation.maxExposureTargetBias
import platform.AVFoundation.minAvailableVideoZoomFactor
import platform.AVFoundation.minExposureTargetBias
import platform.AVFoundation.position
import platform.AVFoundation.setDepthDataDeliveryEnabled
import platform.AVFoundation.setExposureTargetBias
import platform.AVFoundation.torchMode
import platform.AVFoundation.videoHDREnabled
import platform.AVFoundation.videoZoomFactor
import platform.AVFoundation.virtualDevice
import platform.AVFoundation.virtualDeviceSwitchOverVideoZoomFactors
import platform.AVFoundation.whiteBalanceMode
import platform.CoreFoundation.CFRetain
import platform.CoreGraphics.CGPointMake
import platform.CoreMedia.CMSampleBufferGetImageBuffer
import platform.CoreMedia.CMTime
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMVideoFormatDescriptionGetDimensions
import platform.CoreMedia.CMSampleBufferGetPresentationTimeStamp
import platform.CoreMedia.CMSampleBufferRef
import platform.CoreMedia.CMTimeConvertScale
import platform.CoreMedia.kCMTimeRoundingMethod_Default
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.CFBridgingRelease
import platform.Foundation.NSError
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSOperatingSystemVersion
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL
import platform.ImageIO.kCGImagePropertyOrientation
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceOrientationDidChangeNotification
import platform.darwin.NSObject
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_queue_create
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.PI
import kotlin.math.tan

/**
 * AVFoundation translation of [CameraBackend]. One capture session lives as long as the backend; opening a lens
 * swaps its input. Starting and stopping the session block, so they run off the caller's thread. Frames arrive on
 * their own serial queue and are converted there. While a recording runs, a movie output takes the frame output's
 * place (ADR 0010).
 */
internal class AvFoundationBackend(private val logger: ShutterKitLogger) : CameraBackend {
    private val session = AVCaptureSession()
    private val photoOutput = AVCapturePhotoOutput()
    private val videoOutput = AVCaptureVideoDataOutput()
    private val movieOutput = AVCaptureMovieFileOutput()
    private val converter = FrameConverter()
    private val media = MediaWriter(logger)

    /** Finishes recordings and reports their progress; recording callbacks arrive on AVFoundation's threads. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Held while the session is reconfigured. A recording the platform ends on its own puts the photo streams back
     * from [scope], outside the engine's one-call-at-a-time order, so it could otherwise overlap an engine call.
     */
    private val configuring = Mutex()

    // AVFoundation holds its delegates weakly; these references keep them alive.
    private val frameDelegate = FrameDelegate(::onFrame)
    private var photoDelegate: PhotoDelegate? = null

    private var events: (BackendEvent) -> Unit = {}
    private var observers: List<NSObjectProtocol> = emptyList()
    private var input: AVCaptureDeviceInput? = null
    private var device: AVCaptureDevice? = null
    private var surface: PreviewSurface? = null
    private var flash = FlashMode.OFF
    private var exposureLocked = false
    private var modeSetup = modeSetup(null)
    private var microphone: AVCaptureDeviceInput? = null

    @Volatile private var video: ActiveVideo? = null

    /** Device zoom factor at which a virtual device is using its wide lens; the API's 1x. */
    private var wideFactor = 1.0

    /** Whether Open has been reported since the camera last (re)started. See [onFrame]. */
    private val streaming = AtomicBoolean(false)

    /** Whether the open camera has delivered any frame at all. See [runtimeFailure]. */
    private val delivered = AtomicBoolean(false)

    @Volatile private var lens = Lens(Facing.BACK)

    @Volatile private var frameRequest: FrameRequest? = null

    @Volatile override var deviceRotationDegrees: Int = 0
        private set

    init {
        videoOutput.videoSettings = mapOf(cfKey(kCVPixelBufferPixelFormatTypeKey) to NSNumber(unsignedInt = kCVPixelFormatType_32BGRA))
        videoOutput.alwaysDiscardsLateVideoFrames = true
        videoOutput.setSampleBufferDelegate(frameDelegate, dispatch_queue_create("ShutterKit analysis", null))
    }

    override fun attach(events: (BackendEvent) -> Unit) {
        this.events = events
        val center = NSNotificationCenter.defaultCenter
        val main = NSOperationQueue.mainQueue
        observers = listOf(
            center.addObserverForName(UIDeviceOrientationDidChangeNotification, null, main) { _ -> updateRotation() },
            center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, main) { _ ->
                events(BackendEvent.Restarted)
            },
            center.addObserverForName(AVCaptureSessionWasInterruptedNotification, session, null) { note ->
                streaming.store(false)
                val reason = (note?.userInfo?.get(AVCaptureSessionInterruptionReasonKey) as? NSNumber)?.longValue
                // Interruptions end on their own and frames resume, which reports Open again.
                events(
                    if (reason == AVCaptureSessionInterruptionReasonVideoDeviceInUseByAnotherClient) {
                        BackendEvent.Failed(BackendException(FailureReason.CAMERA_IN_USE, "Another app is using the camera"))
                    } else {
                        BackendEvent.Opening
                    },
                )
            },
            center.addObserverForName(AVCaptureSessionRuntimeErrorNotification, session, null) { note ->
                streaming.store(false)
                val error = note?.userInfo?.get(AVCaptureSessionErrorKey) as? NSError
                events(BackendEvent.Failed(runtimeFailure(error?.code, error?.localizedDescription, delivered.load())))
            },
        )
        main.addOperationWithBlock {
            UIDevice.currentDevice.beginGeneratingDeviceOrientationNotifications()
            updateRotation()
        }
    }

    override suspend fun cameras(): List<CameraDescriptor> {
        val found = AVCaptureDeviceDiscoverySession.discoverySessionWithDeviceTypes(
            DEVICE_TYPES,
            AVMediaTypeVideo,
            AVCaptureDevicePositionUnspecified,
        ).devices.filterIsInstance<AVCaptureDevice>()
        return found.mapNotNull { device -> facing(device)?.let { device to it } }
            .groupBy({ it.second }, { it.first })
            .flatMap { (facing, devices) ->
                val wide = devices.firstOrNull { it.deviceType == AVCaptureDeviceTypeBuiltInWideAngleCamera }
                // Virtual devices first: they win the wide lens and switch to the other lenses by zoom on their own.
                devices.sortedBy { DEVICE_TYPES.indexOf(it.deviceType) }
                    .map { CameraDescriptor(it.uniqueID, facing, intrinsicZoom(it, wide), modes(it)) }
            }
    }

    override suspend fun open(id: String, lens: Lens, mode: CaptureMode?): CameraCapabilities = reconfigure {
        if (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) != AVAuthorizationStatusAuthorized) {
            throw BackendException(FailureReason.PERMISSION_DENIED, "Camera access isn't granted")
        }
        val device = AVCaptureDevice.deviceWithUniqueID(id) ?: throw BackendException(FailureReason.NO_CAMERA, "Camera $id is gone")
        val newInput = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            AVCaptureDeviceInput.deviceInputWithDevice(device, error.ptr) ?: throw inputFailure(error.value?.code, error.value?.localizedDescription)
        }
        val setup = modeSetup(mode)
        this@AvFoundationBackend.lens = lens
        streaming.store(false)
        delivered.store(false)
        session.beginConfiguration()
        try {
            input?.let(session::removeInput)
            input = null
            if (session.canSetSessionPreset(AVCaptureSessionPresetPhoto)) session.sessionPreset = AVCaptureSessionPresetPhoto
            if (!session.canAddInput(newInput)) throw BackendException(FailureReason.UNSUPPORTED, "Camera $id can't be used here")
            session.addInput(newInput)
            input = newInput
            for (output in listOf(photoOutput, videoOutput)) {
                if (output !in session.outputs && session.canAddOutput(output)) session.addOutput(output)
            }
            // Photo settings asking for more than this raise an exception, so allow every prioritisation up front.
            if (photoOutput.maxPhotoQualityPrioritization != AVCapturePhotoQualityPrioritizationQuality) {
                photoOutput.maxPhotoQualityPrioritization = AVCapturePhotoQualityPrioritizationQuality
            }
            enableDepth(setup.depth)
            orientFrames()
        } finally {
            session.commitConfiguration()
        }
        this@AvFoundationBackend.device = device
        wideFactor = wideFactor(device)
        // A virtual device starts on its widest lens; start it on the wide one, where 1x is.
        configure {
            it.videoZoomFactor = wideFactor.coerceIn(it.minAvailableVideoZoomFactor, it.maxAvailableVideoZoomFactor)
            applyMode(it, setup)
        }
        modeSetup = setup
        if (!session.running) session.startRunning()
        capabilities(device)
    }

    override suspend fun close() {
        scope.cancel()
        reconfigure {
            session.stopRunning()
            input?.let(session::removeInput)
            input = null
            device = null
        }
        videoOutput.setSampleBufferDelegate(null, null)
        val observers = observers
        withContext(Dispatchers.Main) {
            observers.forEach(NSNotificationCenter.defaultCenter::removeObserver)
            UIDevice.currentDevice.endGeneratingDeviceOrientationNotifications()
            surface?.layer?.session = null
        }
    }

    // Switching depth delivery reconfigures the running session, which blocks until it's done.
    override suspend fun setMode(mode: CaptureMode?) = reconfigure {
        val setup = modeSetup(mode)
        session.beginConfiguration()
        try {
            enableDepth(setup.depth)
        } finally {
            session.commitConfiguration()
        }
        configure { applyMode(it, setup) }
        modeSetup = setup
    }

    override suspend fun setZoom(ratio: Float) = configure {
        it.videoZoomFactor = (ratio * wideFactor).coerceIn(it.minAvailableVideoZoomFactor, it.maxAvailableVideoZoomFactor)
    }

    override suspend fun setFlash(mode: FlashMode) {
        flash = mode
    }

    override suspend fun setTorch(on: Boolean) = configure {
        val mode = if (on) AVCaptureTorchModeOn else AVCaptureTorchModeOff
        if (it.hasTorch && it.isTorchModeSupported(mode)) it.torchMode = mode
    }

    override suspend fun setExposureCompensation(ev: Float) = configure {
        it.setExposureTargetBias(ev.coerceIn(it.minExposureTargetBias, it.maxExposureTargetBias), null)
    }

    override suspend fun setFocusPoint(point: NormalizedPoint?) {
        // Points of interest are in the sensor's own orientation; null goes back to the centre, AVFoundation's default.
        val sensor = point?.let { uprightToSource(it, sensorRotation(deviceRotationDegrees)) } ?: NormalizedPoint(0.5f, 0.5f)
        val at = CGPointMake(sensor.x.toDouble(), sensor.y.toDouble())
        configure {
            // A point only takes effect once the mode is set again after it.
            if (it.focusPointOfInterestSupported && it.isFocusModeSupported(AVCaptureFocusModeContinuousAutoFocus)) {
                it.focusPointOfInterest = at
                it.focusMode = AVCaptureFocusModeContinuousAutoFocus
            }
            if (it.exposurePointOfInterestSupported) {
                it.exposurePointOfInterest = at
                // Setting the mode would release a lock; the point is used once the lock is released instead.
                if (!exposureLocked && it.isExposureModeSupported(AVCaptureExposureModeContinuousAutoExposure)) {
                    it.exposureMode = AVCaptureExposureModeContinuousAutoExposure
                }
            }
        }
    }

    override suspend fun setLocks(exposure: Boolean, whiteBalance: Boolean) {
        exposureLocked = exposure
        configure {
            val exposureMode = if (exposure) AVCaptureExposureModeLocked else AVCaptureExposureModeContinuousAutoExposure
            if (it.isExposureModeSupported(exposureMode)) it.exposureMode = exposureMode
            val balance = if (whiteBalance) AVCaptureWhiteBalanceModeLocked else AVCaptureWhiteBalanceModeContinuousAutoWhiteBalance
            if (it.isWhiteBalanceModeSupported(balance)) it.whiteBalanceMode = balance
        }
    }

    override suspend fun setFrameAnalysis(request: FrameRequest?) {
        frameRequest = request
    }

    override suspend fun setPreview(surface: PreviewSurface?) = withContext(Dispatchers.Main) {
        this@AvFoundationBackend.surface?.layer?.session = null
        surface?.layer?.session = session
        this@AvFoundationBackend.surface = surface
    }

    override suspend fun takePhoto(request: PhotoRequest): PhotoResult.Saved {
        if (device == null) throw BackendException(FailureReason.PLATFORM, "No camera open")
        val connection = photoOutput.connectionWithMediaType(AVMediaTypeVideo)
            ?: throw BackendException(FailureReason.PLATFORM, "The photo output isn't connected")
        val rotation = deviceRotationDegrees
        if (connection.supportsVideoOrientation) connection.videoOrientation = videoOrientationFor(rotation)
        unmirror(connection, mirror = request.mirror)
        val settings = if (AVVideoCodecTypeJPEG in photoOutput.availablePhotoCodecTypes) {
            AVCapturePhotoSettings.photoSettingsWithFormat(mapOf(AVVideoCodecKey to AVVideoCodecTypeJPEG))
        } else {
            AVCapturePhotoSettings.photoSettings()
        }
        val flashMode = when (flash) {
            FlashMode.OFF -> AVCaptureFlashModeOff
            FlashMode.AUTO -> AVCaptureFlashModeAuto
            FlashMode.ON -> AVCaptureFlashModeOn
        }
        if (photoOutput.supportedFlashModes.any { (it as? NSNumber)?.longValue == flashMode }) settings.flashMode = flashMode
        // Either one asked for beyond what the output allows raises an exception instead of failing the photo.
        settings.photoQualityPrioritization = minOf(modeSetup.quality, photoOutput.maxPhotoQualityPrioritization)
        settings.depthDataDeliveryEnabled = photoOutput.isDepthDataDeliveryEnabled()

        val photo = suspendCancellableCoroutine { continuation ->
            val delegate = PhotoDelegate { photo, error ->
                photoDelegate = null
                if (photo != null) {
                    continuation.resume(photo)
                } else {
                    val message = error?.localizedDescription ?: "The photo couldn't be taken"
                    continuation.resumeWithException(BackendException(FailureReason.PLATFORM, message))
                }
            }
            photoDelegate = delegate
            photoOutput.capturePhotoWithSettings(settings, delegate)
        }
        // Cancelled while the photo was being taken: nothing may be saved.
        currentCoroutineContext().ensureActive()
        val data = if (request.keepMetadata) photo.fileDataRepresentation() else photo.fileDataRepresentationWithCustomizer(OrientationOnly())
        data ?: throw BackendException(FailureReason.PLATFORM, "The photo has no image data")
        val uri = media.savePhoto(data, request.saveTo)
        // Photo dimensions are the sensor's; the capture orientation only turns how the photo is shown.
        return photo.resolvedSettings.photoDimensions.useContents {
            if (sensorRotation(rotation) % 180 == 90) PhotoResult.Saved(uri, height, width) else PhotoResult.Saved(uri, width, height)
        }
    }

    override suspend fun startRecording(request: VideoRequest, events: (RecordingEvent) -> Unit) {
        val device = device ?: throw BackendException(FailureReason.PLATFORM, "No camera open")
        val mic = if (request.withAudio) microphoneInput() else null
        val active = ActiveVideo(media.videoFile(request.saveTo), request.saveTo, events)
        val delegate = RecordingDelegate(
            started = { active.started.complete(Unit) },
            finished = { recordedMs, error -> scope.launch { finishRecording(active, maxOf(recordedMs, active.lastMs), error) } },
        )
        active.delegate = delegate
        this.events(BackendEvent.Opening)
        try {
            reconfigure { setUpRecording(device, mic) }
            video = active
            movieOutput.startRecordingToOutputFileURL(active.file, delegate)
        } catch (e: Exception) {
            video = null
            media.delete(active.file)
            restorePhotoStreams()
            throw e
        }
        // A recording that fails to start finishes instead, which fails this and puts the photo streams back.
        // The engine waits on this holding its queue, so it can't wait for ever on a callback that never comes.
        if (withTimeoutOrNull(START_TIMEOUT_MS) { active.started.await() } == null) {
            active.done = true
            movieOutput.stopRecording()
            media.delete(active.file)
            video = null
            restorePhotoStreams()
            active.finished.complete(Unit)
            throw BackendException(FailureReason.PLATFORM, "The recording didn't start")
        }
        // No frames flow while recording, so nothing else would report that the camera is running again.
        this.events(BackendEvent.Open)
        active.progress = scope.launch {
            while (!active.done) {
                delay(PROGRESS_INTERVAL_MS)
                active.lastMs = millis(movieOutput.recordedDuration)
                events(RecordingEvent.Progress(active.lastMs))
            }
        }
    }

    // Movie outputs only pause from iOS 18 on; see ADR 0011.
    override suspend fun pauseRecording() {
        requirePause()
        movieOutput.pauseRecording()
    }

    override suspend fun resumeRecording() {
        requirePause()
        movieOutput.resumeRecording()
    }

    override suspend fun stopRecording() {
        val active = video ?: return
        movieOutput.stopRecording()
        active.finished.await()
    }

    /** Call off the main thread: swaps the frame output for the movie output, which reconfigures the session. */
    private fun setUpRecording(device: AVCaptureDevice, mic: AVCaptureDeviceInput?) {
        streaming.store(false)
        session.beginConfiguration()
        try {
            if (videoOutput in session.outputs) session.removeOutput(videoOutput)
            // Depth goes with photos only and few video formats offer it; recordings use the camera without it.
            enableDepth(false)
            // The photo preset can't record, so pick a 4:3 video format, which takes the session off the preset.
            val formats = device.formats.filterIsInstance<AVCaptureDeviceFormat>()
            val index = recordingFormat(formats.map(::videoFormat))
            if (index != null) {
                configure { it.activeFormat = formats[index] }
            } else {
                logger.log(LogLevel.WARN, "No 4:3 video format on this camera; recording at the high preset", null)
                if (session.canSetSessionPreset(AVCaptureSessionPresetHigh)) session.sessionPreset = AVCaptureSessionPresetHigh
            }
            configure { applyMode(it, modeSetup) }
            if (mic != null) {
                if (!session.canAddInput(mic)) throw BackendException(FailureReason.UNSUPPORTED, "The microphone can't be used with the camera")
                session.addInput(mic)
                microphone = mic
            }
            if (!session.canAddOutput(movieOutput)) throw BackendException(FailureReason.UNSUPPORTED, "This camera can't record video")
            session.addOutput(movieOutput)
            val connection = movieOutput.connectionWithMediaType(AVMediaTypeVideo)
                ?: throw BackendException(FailureReason.UNSUPPORTED, "This camera can't record video")
            unmirror(connection, mirror = false)
            if (connection.supportsVideoOrientation) connection.videoOrientation = videoOrientationFor(deviceRotationDegrees)
        } finally {
            session.commitConfiguration()
        }
    }

    private suspend fun finishRecording(active: ActiveVideo, recordedMs: Long, error: NSError?) {
        // Only a start that was given up on is already done; whatever it left behind isn't anyone's video.
        if (active.done) {
            media.delete(active.file)
            return
        }
        active.done = true
        active.progress?.cancel()
        val early = !active.started.isCompleted
        val playable = (error?.userInfo?.get(AVErrorRecordingSuccessfullyFinishedKey) as? NSNumber)?.boolValue ?: false
        val failure = recordingFailure(error?.code, playable && !early, error?.localizedDescription)
            ?: if (early) BackendException(FailureReason.PLATFORM, "The recording didn't start") else null
        val outcome = when {
            failure != null -> {
                media.delete(active.file)
                RecordingEvent.Failed(failure)
            }
            else -> try {
                RecordingEvent.Finished(VideoResult.Saved(media.saveVideo(active.file, active.saveTo), recordedMs))
            } catch (e: BackendException) {
                RecordingEvent.Failed(e)
            }
        }
        // A recording that never started reports through startRecording instead.
        if (!early) active.events(outcome)
        restorePhotoStreams()
        if (video === active) video = null
        if (early && failure != null) active.started.completeExceptionally(failure)
        active.finished.complete(Unit)
    }

    /** Puts the frame output and the photo preset back once a recording is over. */
    private suspend fun restorePhotoStreams() {
        events(BackendEvent.Opening)
        try {
            reconfigure {
                streaming.store(false)
                session.beginConfiguration()
                try {
                    if (movieOutput in session.outputs) session.removeOutput(movieOutput)
                    microphone?.let(session::removeInput)
                    microphone = null
                    if (session.canSetSessionPreset(AVCaptureSessionPresetPhoto)) session.sessionPreset = AVCaptureSessionPresetPhoto
                    if (videoOutput !in session.outputs && session.canAddOutput(videoOutput)) session.addOutput(videoOutput)
                    orientFrames()
                    enableDepth(modeSetup.depth)
                } finally {
                    session.commitConfiguration()
                }
                configure { applyMode(it, modeSetup) }
            }
        } catch (e: BackendException) {
            events(BackendEvent.Failed(e))
        }
    }

    private fun microphoneInput(): AVCaptureDeviceInput {
        if (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeAudio) != AVAuthorizationStatusAuthorized) {
            throw BackendException(FailureReason.PERMISSION_DENIED, "Recording sound needs microphone access")
        }
        val mic = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeAudio)
            ?: throw BackendException(FailureReason.UNSUPPORTED, "This device has no microphone")
        return memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            AVCaptureDeviceInput.deviceInputWithDevice(mic, error.ptr)
                ?: throw BackendException(FailureReason.PLATFORM, error.value?.localizedDescription ?: "The microphone couldn't be opened")
        }
    }

    private suspend fun <T> reconfigure(block: suspend () -> T): T = configuring.withLock { withContext(Dispatchers.IO) { block() } }

    private fun requirePause() {
        val ios18 = cValue<NSOperatingSystemVersion> { majorVersion = 18 }
        // Kotlin compiles the call whatever the deployment target, so the version has to be checked first.
        if (!NSProcessInfo.processInfo.isOperatingSystemAtLeastVersion(ios18)) {
            throw BackendException(FailureReason.UNSUPPORTED, "Pausing a recording needs iOS 18")
        }
    }

    /** Call inside a session configuration: the frame output's connection is new each time it's added. */
    private fun orientFrames() {
        // A fixed, unmirrored orientation for frames; the converter turns them upright for both lenses.
        videoOutput.connectionWithMediaType(AVMediaTypeVideo)?.let { connection ->
            unmirror(connection, mirror = false)
            if (connection.supportsVideoOrientation) connection.videoOrientation = AVCaptureVideoOrientationLandscapeRight
        }
    }

    private fun onFrame(sample: CMSampleBufferRef) {
        // A frame from the running session is the reliable sign that the camera works and photos can be taken.
        if (streaming.compareAndSet(expectedValue = false, newValue = true)) events(BackendEvent.Open)
        delivered.store(true)
        val request = frameRequest ?: return
        val buffer = CMSampleBufferGetImageBuffer(sample) ?: return
        val timestamp = CMTimeConvertScale(CMSampleBufferGetPresentationTimeStamp(sample), NANOS_PER_SECOND, kCMTimeRoundingMethod_Default)
            .useContents { value }
        if (!request.throttle.tryAcquire(timestamp)) return
        val frame = converter.convert(buffer, sensorRotation(deviceRotationDegrees), timestamp, lens, request.longSide)
        try {
            request.analyzer.analyze(frame)
        } catch (e: Exception) {
            // A throwing logger mustn't escape into AVFoundation's delegate callback either.
            try {
                logger.log(LogLevel.ERROR, "Frame analyzer threw; the frame was skipped", e)
            } catch (_: Exception) {
            }
        }
    }

    private fun updateRotation() {
        deviceRotationFor(UIDevice.currentDevice.orientation)?.let { deviceRotationDegrees = it }
    }

    private fun capabilities(device: AVCaptureDevice) = CameraCapabilities(
        lenses = emptyList(),
        zoomRange = (device.minAvailableVideoZoomFactor / wideFactor).toFloat()..(device.maxAvailableVideoZoomFactor / wideFactor).toFloat(),
        exposureRangeEv = device.minExposureTargetBias..device.maxExposureTargetBias,
        exposureStepEv = EXPOSURE_STEP_EV,
        flashModes = if (device.hasFlash) FlashMode.entries.toSet() else setOf(FlashMode.OFF),
        hasTorch = device.hasTorch,
        captureModes = emptySet(),
        supportsExposureLock = device.isExposureModeSupported(AVCaptureExposureModeLocked),
        supportsWhiteBalanceLock = device.isWhiteBalanceModeSupported(AVCaptureWhiteBalanceModeLocked),
    )

    /** Call inside a session configuration: depth delivery depends on the connected camera. */
    private fun enableDepth(on: Boolean) {
        val supported = photoOutput.isDepthDataDeliverySupported()
        if (on && !supported) throw BackendException(FailureReason.UNSUPPORTED, "This camera can't deliver depth with these streams")
        // Setting it where it isn't supported raises an exception.
        if (supported) photoOutput.setDepthDataDeliveryEnabled(on)
    }

    private fun configure(block: (AVCaptureDevice) -> Unit) {
        val device = device ?: return
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            if (!device.lockForConfiguration(error.ptr)) {
                throw BackendException(FailureReason.PLATFORM, error.value?.localizedDescription ?: "The camera can't be configured")
            }
        }
        try {
            block(device)
        } finally {
            device.unlockForConfiguration()
        }
    }
}

private val DEVICE_TYPES = listOfNotNull(
    AVCaptureDeviceTypeBuiltInTripleCamera,
    AVCaptureDeviceTypeBuiltInDualWideCamera,
    AVCaptureDeviceTypeBuiltInDualCamera,
    AVCaptureDeviceTypeBuiltInWideAngleCamera,
    AVCaptureDeviceTypeBuiltInUltraWideCamera,
    AVCaptureDeviceTypeBuiltInTelephotoCamera,
)

// iOS takes any bias; the engine rounds to a step, so offer the third of a stop cameras usually step by.
private const val EXPOSURE_STEP_EV = 1f / 3f

private const val NANOS_PER_SECOND = 1_000_000_000

private const val PROGRESS_INTERVAL_MS = 200L

private const val START_TIMEOUT_MS = 5_000L

private fun millis(time: CValue<CMTime>): Long = (CMTimeGetSeconds(time) * 1000).toLong().coerceAtLeast(0)

private fun videoFormat(format: AVCaptureDeviceFormat): VideoFormat {
    val maxFps = format.videoSupportedFrameRateRanges.filterIsInstance<AVFrameRateRange>().maxOfOrNull { it.maxFrameRate } ?: 0.0
    return CMVideoFormatDescriptionGetDimensions(format.formatDescription).useContents { VideoFormat(width, height, maxFps) }
}

/** One recording: where it's written, who hears about it, and how far it got. */
private class ActiveVideo(val file: NSURL, val saveTo: SaveLocation, val events: (RecordingEvent) -> Unit) {
    val started = CompletableDeferred<Unit>()
    val finished = CompletableDeferred<Unit>()

    // AVFoundation holds the delegate weakly.
    var delegate: RecordingDelegate? = null
    var progress: Job? = null

    @Volatile var lastMs = 0L

    /** Set once the outcome is settled, by finishing or by giving up on the start. */
    @Volatile var done = false
}

private fun facing(device: AVCaptureDevice): Facing? = when (device.position) {
    AVCaptureDevicePositionBack -> Facing.BACK
    AVCaptureDevicePositionFront -> Facing.FRONT
    else -> null
}

/** Zoom relative to the wide lens, from the field of view, since iOS 16 has no direct way to ask. */
private fun intrinsicZoom(device: AVCaptureDevice, wide: AVCaptureDevice?): Float {
    if (device.virtualDevice || wide == null) return 1f
    fun halfAngle(fov: Float) = tan(fov / 2.0 * PI / 180.0)
    return (halfAngle(wide.activeFormat.videoFieldOfView) / halfAngle(device.activeFormat.videoFieldOfView)).toFloat()
}

/**
 * Checked before the camera is in the session, so the photo preset hasn't picked a format yet. It only picks among
 * the formats with the highest photo quality, so only those count: a depth or HDR format the preset never uses would
 * list a mode that then can't be applied. Portrait needs depth to go with the photo; HDR, the device's automatic
 * HDR; night, low-light boost.
 */
private fun modes(device: AVCaptureDevice): Set<CaptureMode> {
    val formats = device.formats.filterIsInstance<AVCaptureDeviceFormat>().filter { it.highestPhotoQualitySupported }
    return offeredModes(
        hdr = formats.any { it.videoHDRSupported },
        lowLightBoost = device.lowLightBoostSupported,
        depth = formats.any { it.supportedDepthDataFormats.isNotEmpty() },
    )
}

private fun applyMode(device: AVCaptureDevice, setup: ModeSetup) {
    device.automaticallyAdjustsVideoHDREnabled = setup.autoHdr
    // Turning automatic HDR off keeps whatever it last chose, so switch HDR off too.
    if (!setup.autoHdr && device.activeFormat.videoHDRSupported) device.videoHDREnabled = false
    // Setting it on a camera without low-light boost raises an exception.
    if (device.lowLightBoostSupported) device.automaticallyEnablesLowLightBoostWhenAvailable = setup.lowLightBoost
}

private fun wideFactor(device: AVCaptureDevice): Double {
    val hasUltraWide = device.constituentDevices.any { (it as? AVCaptureDevice)?.deviceType == AVCaptureDeviceTypeBuiltInUltraWideCamera }
    if (!device.virtualDevice || !hasUltraWide) return 1.0
    return (device.virtualDeviceSwitchOverVideoZoomFactors.firstOrNull() as? NSNumber)?.doubleValue ?: 1.0
}

private fun unmirror(connection: AVCaptureConnection, mirror: Boolean) {
    // Left automatic, AVFoundation mirrors front-camera frames and photos.
    connection.automaticallyAdjustsVideoMirroring = false
    if (connection.supportsVideoMirroring) connection.videoMirrored = mirror
}

internal fun inputFailure(code: Long?, message: String?): BackendException {
    val reason = when (code) {
        AVErrorApplicationIsNotAuthorizedToUseDevice -> FailureReason.PERMISSION_DENIED
        AVErrorDeviceNotConnected, AVErrorDeviceWasDisconnected -> FailureReason.NO_CAMERA
        else -> FailureReason.PLATFORM
    }
    return BackendException(reason, message ?: "The camera couldn't be opened")
}

/**
 * Maps a capture session runtime error with AVFoundation error [code]. An unknown error before the camera has
 * delivered a single frame means there is no camera it can use: that is how the Simulator's stub camera, which is
 * listed but can't run, fails. Every other error, including any after frames have flowed, is a platform error.
 */
internal fun runtimeFailure(code: Long?, message: String?, delivered: Boolean): BackendException =
    if (!delivered && code == AVErrorUnknown) {
        BackendException(FailureReason.NO_CAMERA, "No camera on this device can be started")
    } else {
        BackendException(FailureReason.PLATFORM, message ?: "The camera stopped")
    }

@Suppress("UNCHECKED_CAST")
private fun cfKey(key: platform.CoreFoundation.CFStringRef?): String = CFBridgingRelease(CFRetain(key)) as String

private class FrameDelegate(private val onFrame: (CMSampleBufferRef) -> Unit) :
    NSObject(),
    AVCaptureVideoDataOutputSampleBufferDelegateProtocol {
    override fun captureOutput(output: AVCaptureOutput, didOutputSampleBuffer: CMSampleBufferRef?, fromConnection: AVCaptureConnection) {
        didOutputSampleBuffer?.let(onFrame)
    }
}

private class RecordingDelegate(
    private val started: () -> Unit,
    private val finished: (recordedMs: Long, NSError?) -> Unit,
) : NSObject(),
    AVCaptureFileOutputRecordingDelegateProtocol {
    override fun captureOutput(output: AVCaptureFileOutput, didStartRecordingToOutputFileAtURL: NSURL, fromConnections: List<*>) {
        started()
    }

    override fun captureOutput(
        output: AVCaptureFileOutput,
        didFinishRecordingToOutputFileAtURL: NSURL,
        fromConnections: List<*>,
        error: NSError?,
    ) {
        finished(millis(output.recordedDuration), error)
    }
}

private class PhotoDelegate(private val done: (AVCapturePhoto?, NSError?) -> Unit) :
    NSObject(),
    AVCapturePhotoCaptureDelegateProtocol {
    override fun captureOutput(output: AVCapturePhotoOutput, didFinishProcessingPhoto: AVCapturePhoto, error: NSError?) {
        done(if (error == null) didFinishProcessingPhoto else null, error)
    }
}

/** Replaces a photo's metadata with just its orientation, for `keepMetadata = false`. */
private class OrientationOnly : NSObject(), AVCapturePhotoFileDataRepresentationCustomizerProtocol {
    private val orientationKey = cfKey(kCGImagePropertyOrientation)

    override fun replacementMetadataForPhoto(photo: AVCapturePhoto): Map<Any?, *>? =
        photo.metadata[orientationKey]?.let { mapOf(orientationKey to it) } ?: emptyMap<Any?, Any?>()
}
