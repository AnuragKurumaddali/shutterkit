// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.backend

import io.github.anuragkurumaddali.shutterkit.CameraCapabilities
import io.github.anuragkurumaddali.shutterkit.CameraContext
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.FlashMode
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.ShutterKitLogger

internal actual fun createCameraBackend(context: CameraContext, logger: ShutterKitLogger): CameraBackend =
    UnavailableBackend()

/** Stands in until the AVFoundation backend lands: every session fails with Unsupported instead of crashing. */
private class UnavailableBackend : CameraBackend {
    override val deviceRotationDegrees: Int = 0

    override fun attach(events: (BackendEvent) -> Unit) = Unit

    override suspend fun cameras(): List<CameraDescriptor> = unavailable()

    override suspend fun open(id: String, lens: Lens, mode: CaptureMode?): CameraCapabilities = unavailable()

    override suspend fun close() = Unit

    override suspend fun setMode(mode: CaptureMode?) = Unit

    override suspend fun setZoom(ratio: Float) = Unit

    override suspend fun setFlash(mode: FlashMode) = Unit

    override suspend fun setTorch(on: Boolean) = Unit

    override suspend fun setExposureCompensation(ev: Float) = Unit

    override suspend fun setFocusPoint(point: NormalizedPoint?) = Unit

    override suspend fun setLocks(exposure: Boolean, whiteBalance: Boolean) = Unit

    override suspend fun setFrameAnalysis(request: FrameRequest?) = Unit

    override suspend fun setPreview(surface: PreviewSurface?) = Unit

    override suspend fun takePhoto(request: PhotoRequest): PhotoResult.Saved = unavailable()

    private fun unavailable(): Nothing = throw BackendException(FailureReason.UNSUPPORTED, "The camera isn't available on iOS yet")
}
