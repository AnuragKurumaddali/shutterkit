// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.session

import io.github.anuragkurumaddali.shutterkit.CameraCapabilities
import io.github.anuragkurumaddali.shutterkit.CameraConfig
import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.CameraSession
import io.github.anuragkurumaddali.shutterkit.CameraState
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.FlashMode
import io.github.anuragkurumaddali.shutterkit.FrameAnalyzer
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.LogLevel
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.PhotoOptions
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.Recording
import io.github.anuragkurumaddali.shutterkit.VideoOptions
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
import io.github.anuragkurumaddali.shutterkit.internal.policy.FrameThrottle
import io.github.anuragkurumaddali.shutterkit.internal.policy.cameraErrorFor
import io.github.anuragkurumaddali.shutterkit.internal.policy.captureModes
import io.github.anuragkurumaddali.shutterkit.internal.policy.clampZoom
import io.github.anuragkurumaddali.shutterkit.internal.policy.lensIds
import io.github.anuragkurumaddali.shutterkit.internal.policy.modeToUse
import io.github.anuragkurumaddali.shutterkit.internal.policy.processingFor
import io.github.anuragkurumaddali.shutterkit.internal.policy.requireUnitPoint
import io.github.anuragkurumaddali.shutterkit.internal.policy.roundExposure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile

/**
 * The session engine: every decision the public API promises, made once for all platforms.
 *
 * Commands are coroutines launched on a single-threaded dispatcher, so they start in call order, and each one
 * holds [lock] while it runs, so a command that suspends in the backend can't be overtaken by a later one.
 * All mutable state below is touched only while holding [lock].
 */
internal class DefaultCameraSession(
    private val backend: CameraBackend,
    config: CameraConfig,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
) : CameraSession, PreviewHost {
    private val logger = config.logger
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val lock = Mutex()
    private val closed = MutableStateFlow(false)

    private val stateFlow = MutableStateFlow<CameraState>(CameraState.Opening)
    private val modeFlow = MutableStateFlow(CaptureMode.AUTO)

    private var lens = config.lens
    private var requestedMode = config.mode
    private var zoom = 1f
    private var flash = FlashMode.OFF
    private var torch = false
    private var exposureEv = 0f
    private var focusPoint: NormalizedPoint? = null
    private var locked = false
    private var cameras: List<CameraDescriptor>? = null
    private var openLens: Lens? = null
    private var offeredModes: Set<CaptureMode> = emptySet()

    /** The mode the backend has applied on the open camera, so an unchanged one isn't sent again. */
    private var appliedMode = CaptureMode.AUTO

    private var capabilities: CameraCapabilities? = null

    /** The frame size the streams run at; the public API promises that changing it restarts them. */
    private var analysisLongSide = 640
    private var recording: SessionRecording? = null

    override val state: StateFlow<CameraState> = stateFlow.asStateFlow()
    override val mode: StateFlow<CaptureMode> = modeFlow.asStateFlow()
    override val deviceRotationDegrees: Int get() = backend.deviceRotationDegrees

    init {
        backend.attach { event -> command { onEvent(event) } }
        command { open() }
    }

    override fun setLens(lens: Lens) = command {
        this.lens = lens
        focusPoint = null
        open()
    }

    override fun setMode(mode: CaptureMode): Boolean {
        if (closed.value) return false
        val current = stateFlow.value
        if (current is CameraState.Ready && mode !in current.capabilities.captureModes) return false
        command {
            requestedMode = mode
            if (isReady()) applyMode()
        }
        return true
    }

    override fun setZoom(ratio: Float) = setting({ zoom = ratio }, ::applyZoom)

    override fun setFlash(mode: FlashMode) = setting({ flash = mode }, ::applyFlash)

    override fun setTorch(on: Boolean) = setting({ torch = on }, ::applyTorch)

    override fun setExposureCompensation(ev: Float) = setting({ exposureEv = ev }, ::applyExposure)

    override fun setFocusPoint(point: NormalizedPoint?) {
        requireUnitPoint(point)
        setting({ focusPoint = point }, ::applyFocus)
    }

    override fun setExposureAndWhiteBalanceLock(locked: Boolean) = setting({ this.locked = locked }, ::applyLocks)

    override fun setFrameAnalyzer(analyzer: FrameAnalyzer?, maxFps: Int, longSide: Int) {
        require(maxFps in 1..60) { "maxFps must be within 1..60, was $maxFps" }
        require(longSide in 64..4096) { "longSide must be within 64..4096, was $longSide" }
        command {
            if (analyzer != null && longSide != analysisLongSide) {
                stopActiveRecording()
                analysisLongSide = longSide
            }
            backend.setFrameAnalysis(analyzer?.let { FrameRequest(it, FrameThrottle(maxFps), longSide) })
        }
    }

    override fun setPreviewSurface(surface: PreviewSurface?) = command { backend.setPreview(surface) }

    override suspend fun takePhoto(options: PhotoOptions): PhotoResult = capture { listOf(photo(options)) }.single()

    override suspend fun takeBurst(count: Int, options: PhotoOptions): List<PhotoResult> {
        require(count in 1..10) { "Burst count must be within 1..10, was $count" }
        return capture(count) { List(count) { photo(options) } }
    }

    override fun startRecording(options: VideoOptions): Recording {
        options.maxDurationMs?.let { require(it > 0) { "maxDurationMs must be more than 0, was $it" } }
        val recording = SessionRecording(options.maxDurationMs)
        val start = scope.launch { lock.withLock { if (!closed.value) start(recording, options) } }
        // A start that never ran, because the session closed first, still owes stop() an answer.
        start.invokeOnCompletion {
            if (!recording.started) recording.finish(VideoResult.Failed(CameraError.SessionClosed))
        }
        return recording
    }

    override fun close() {
        if (!closed.compareAndSet(expect = false, update = true)) return
        stateFlow.value = CameraState.Closed
        val work = scope.coroutineContext.job
        scope.cancel()
        // Released on a fresh scope once in-flight commands have unwound, so the backend sees no call after close.
        CoroutineScope(dispatcher).launch {
            work.join()
            activeRecording()?.let { active ->
                runCatching { withTimeoutOrNull(STOP_TIMEOUT_MS) { backend.stopRecording() } }
                    .onFailure { log(LogLevel.WARN, "Stopping the recording failed", it) }
                active.finish(VideoResult.Failed(CameraError.SessionClosed))
            }
            runCatching { backend.close() }.onFailure { log(LogLevel.WARN, "Releasing the camera failed", it) }
        }
    }

    /** Runs [block] in call order and returns its results, or fills [count] failures if it can't. */
    private suspend fun capture(count: Int = 1, block: suspend () -> List<PhotoResult>): List<PhotoResult> {
        fun failed(error: CameraError) = List(count) { PhotoResult.Failed(error) }
        if (closed.value) return failed(CameraError.SessionClosed)
        val job = scope.async {
            lock.withLock { if (isReady()) block() else failed(CameraError.NotReady) }
        }
        return try {
            job.await()
        } catch (e: CancellationException) {
            job.cancel()
            // The caller was cancelled: let that propagate. Otherwise the session closed under us.
            currentCoroutineContext().ensureActive()
            failed(CameraError.SessionClosed)
        }
    }

    private suspend fun photo(options: PhotoOptions): PhotoResult {
        val request = PhotoRequest(
            saveTo = options.saveTo,
            mirror = options.mirrorFrontCamera && openLens?.facing == Facing.FRONT,
            keepMetadata = options.keepMetadata,
        )
        return try {
            backend.takePhoto(request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log(LogLevel.WARN, "Photo failed", e)
            PhotoResult.Failed(cameraErrorFor(e))
        }
    }

    private suspend fun start(recording: SessionRecording, options: VideoOptions) {
        val refused = when {
            !isReady() -> CameraError.NotReady
            activeRecording() != null -> CameraError.Unsupported("A second recording while one is running")
            else -> null
        }
        if (refused != null) {
            recording.finish(VideoResult.Failed(refused))
            return
        }
        try {
            // Once the platform is recording, close() has to know about it to stop and save it.
            withContext(NonCancellable) {
                backend.startRecording(VideoRequest(options.saveTo, options.withAudio), recording::onEvent)
            }
            this.recording = recording
            recording.started = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log(LogLevel.WARN, "Recording didn't start", e)
            recording.finish(VideoResult.Failed(cameraErrorFor(e)))
        }
    }

    private fun activeRecording(): SessionRecording? = recording?.takeIf { !it.result.isCompleted }

    private suspend fun stop(recording: SessionRecording) {
        if (activeRecording() !== recording || recording.stopping) return
        recording.stopping = true
        backend.stopRecording()
    }

    /** The camera is about to restart, which would cut the recording off, so it is saved first. */
    private suspend fun stopActiveRecording() {
        activeRecording()?.let { stop(it) }
    }

    /** Remembers a setting and, when the camera is ready, applies just that one: re-sending focus would refocus. */
    private fun setting(update: () -> Unit, apply: suspend (CameraCapabilities) -> Unit) = command {
        update()
        val caps = capabilities
        if (isReady() && caps != null) apply(caps)
    }

    private fun command(block: suspend () -> Unit) {
        if (closed.value) return
        scope.launch {
            lock.withLock {
                if (closed.value) return@withLock
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    log(LogLevel.WARN, "Camera command failed", e)
                }
            }
        }
    }

    private suspend fun open() {
        stopActiveRecording()
        setState(CameraState.Opening)
        openLens = null
        capabilities = null
        try {
            val cameras = cameras ?: backend.cameras().also { cameras = it }
            val ids = lensIds(cameras)
            if (ids.isEmpty()) throw BackendException(FailureReason.NO_CAMERA, "This device has no camera")
            val id = ids[lens] ?: throw BackendException(FailureReason.UNSUPPORTED, "$lens isn't on this device")
            val offered = cameras.first { it.id == id }.modes
            // Opening straight into the mode saves restarting the camera for it right after it opens.
            val mode = modeToUse(requestedMode, offered)
            val opened = backend.open(id, lens, processingFor(mode, offered))
            offeredModes = offered
            appliedMode = mode
            capabilities = opened.copy(lenses = ids.keys.toList(), captureModes = captureModes(offered))
            openLens = lens
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            fail(e)
        }
    }

    private suspend fun onEvent(event: BackendEvent) {
        when (event) {
            BackendEvent.Opening -> if (openLens != null) setState(CameraState.Opening)
            BackendEvent.Open -> {
                val lens = openLens ?: return
                val caps = capabilities ?: return
                setState(CameraState.Ready(lens, caps))
                applyMode()
                applySettings(caps)
            }
            is BackendEvent.Failed -> fail(event.failure)
            BackendEvent.Restarted -> if (stateFlow.value is CameraState.Failed) open()
        }
    }

    private suspend fun applyMode() {
        if (capabilities == null) return
        val mode = modeToUse(requestedMode, offeredModes)
        if (mode != requestedMode) log(LogLevel.INFO, "$requestedMode isn't available on $openLens, using AUTO", null)
        if (mode != appliedMode) {
            stopActiveRecording()
            try {
                backend.setMode(processingFor(mode, offeredModes))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Switching can restart the camera; if that fails there is no camera left to report Ready about.
                fail(e)
                return
            }
            appliedMode = mode
        }
        modeFlow.value = mode
    }

    private suspend fun applySettings(caps: CameraCapabilities) {
        applyZoom(caps)
        applyFlash(caps)
        applyTorch(caps)
        applyExposure(caps)
        applyFocus(caps)
        applyLocks(caps)
    }

    private suspend fun applyZoom(caps: CameraCapabilities) = backend.setZoom(clampZoom(zoom, caps.zoomRange))

    private suspend fun applyFlash(caps: CameraCapabilities) =
        backend.setFlash(if (flash in caps.flashModes) flash else FlashMode.OFF)

    private suspend fun applyTorch(caps: CameraCapabilities) = backend.setTorch(torch && caps.hasTorch)

    private suspend fun applyExposure(caps: CameraCapabilities) =
        backend.setExposureCompensation(roundExposure(exposureEv, caps.exposureRangeEv, caps.exposureStepEv))

    @Suppress("UNUSED_PARAMETER")
    private suspend fun applyFocus(caps: CameraCapabilities) = backend.setFocusPoint(focusPoint)

    private suspend fun applyLocks(caps: CameraCapabilities) =
        backend.setLocks(locked && caps.supportsExposureLock, locked && caps.supportsWhiteBalanceLock)

    private fun isReady() = stateFlow.value is CameraState.Ready

    private fun fail(error: Throwable) {
        log(LogLevel.ERROR, "Camera failed", error)
        setState(CameraState.Failed(cameraErrorFor(error)))
    }

    private fun setState(state: CameraState) {
        if (!closed.value) stateFlow.value = state
    }

    private fun log(level: LogLevel, message: String, error: Throwable?) {
        // A throwing logger must not take the camera down with it.
        try {
            logger.log(level, message, error)
        } catch (_: Exception) {
        }
    }

    /**
     * One call to [startRecording]. [result] and [elapsedMs] are safe from any thread; [paused] and [stopping]
     * are touched only while holding [lock].
     */
    private inner class SessionRecording(private val maxDurationMs: Long?) : Recording {
        private val elapsed = MutableStateFlow(0L)
        private val maxReached = MutableStateFlow(false)
        val result = CompletableDeferred<VideoResult>()

        @Volatile var started = false
        var paused = false
        var stopping = false

        override val elapsedMs: StateFlow<Long> = elapsed.asStateFlow()

        override fun pause() = command {
            if (activeRecording() === this && !paused && !stopping) {
                backend.pauseRecording()
                paused = true
            }
        }

        override fun resume() = command {
            if (activeRecording() === this && paused && !stopping) {
                backend.resumeRecording()
                paused = false
            }
        }

        override suspend fun stop(): VideoResult {
            if (!result.isCompleted) command { stop(this) }
            return result.await()
        }

        fun onEvent(event: RecordingEvent) {
            when (event) {
                is RecordingEvent.Progress -> {
                    elapsed.value = event.elapsedMs
                    val max = maxDurationMs ?: return
                    if (event.elapsedMs >= max && maxReached.compareAndSet(expect = false, update = true)) {
                        command { stop(this) }
                    }
                }
                is RecordingEvent.Finished -> finish(event.video)
                is RecordingEvent.Failed -> {
                    log(LogLevel.WARN, "Recording failed", event.failure)
                    finish(VideoResult.Failed(cameraErrorFor(event.failure)))
                }
            }
        }

        fun finish(outcome: VideoResult) {
            result.complete(outcome)
        }
    }
}

/** How long close() waits for an active recording to be saved before releasing the camera anyway. */
private const val STOP_TIMEOUT_MS = 5_000L
