// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

/**
 * What the open camera can do. Anything the phone lacks shows up here rather than as different behaviour.
 *
 * @property lenses Every lens on this phone that a session can switch to.
 * @property zoomRange Zoom ratios the current lens accepts. Values below 1 reach a wider view where the phone allows it.
 * @property exposureRangeEv Exposure compensation range in EV. `0..0` when the lens has no compensation.
 * @property exposureStepEv Smallest exposure change the lens can make, in EV. 0 when it has no compensation.
 * @property flashModes Flash modes the current lens supports. Always contains [FlashMode.OFF].
 * @property hasTorch Whether the current lens has a light that can stay on.
 * @property captureModes Capture modes the current lens really supports. Always contains [CaptureMode.AUTO] and [CaptureMode.NATURAL].
 * @property supportsExposureLock Whether auto exposure can be locked.
 * @property supportsWhiteBalanceLock Whether auto white balance can be locked.
 */
public data class CameraCapabilities(
    val lenses: List<Lens>,
    val zoomRange: ClosedFloatingPointRange<Float>,
    val exposureRangeEv: ClosedFloatingPointRange<Float>,
    val exposureStepEv: Float,
    val flashModes: Set<FlashMode>,
    val hasTorch: Boolean,
    val captureModes: Set<CaptureMode>,
    val supportsExposureLock: Boolean,
    val supportsWhiteBalanceLock: Boolean,
)
