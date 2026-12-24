// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.CaptureMode
import platform.AVFoundation.AVCapturePhotoQualityPrioritization
import platform.AVFoundation.AVCapturePhotoQualityPrioritizationBalanced
import platform.AVFoundation.AVCapturePhotoQualityPrioritizationQuality
import platform.AVFoundation.AVCapturePhotoQualityPrioritizationSpeed

/**
 * The capture modes AVFoundation backs on a camera with automatic [hdr], [lowLightBoost] and [depth] delivery.
 * AUTO isn't among them: the camera as AVFoundation sets it up already is iOS's automatic processing.
 */
internal fun offeredModes(hdr: Boolean, lowLightBoost: Boolean, depth: Boolean): Set<CaptureMode> = buildSet {
    if (hdr) add(CaptureMode.HDR)
    if (lowLightBoost) add(CaptureMode.NIGHT)
    if (depth) add(CaptureMode.PORTRAIT)
}

/** How the device and photo output are set up for a mode. */
internal data class ModeSetup(
    val quality: AVCapturePhotoQualityPrioritization,
    val autoHdr: Boolean,
    val lowLightBoost: Boolean,
    val depth: Boolean,
)

/** The setup for [mode]; null, the plain camera, is AVFoundation's own defaults. */
internal fun modeSetup(mode: CaptureMode?): ModeSetup = when (mode) {
    CaptureMode.NATURAL -> ModeSetup(AVCapturePhotoQualityPrioritizationSpeed, autoHdr = false, lowLightBoost = false, depth = false)
    CaptureMode.HDR -> ModeSetup(AVCapturePhotoQualityPrioritizationQuality, autoHdr = true, lowLightBoost = false, depth = false)
    // iOS has no public night mode; low-light boost with quality-first capture is the closest it offers.
    CaptureMode.NIGHT -> ModeSetup(AVCapturePhotoQualityPrioritizationQuality, autoHdr = true, lowLightBoost = true, depth = false)
    CaptureMode.PORTRAIT -> ModeSetup(AVCapturePhotoQualityPrioritizationBalanced, autoHdr = true, lowLightBoost = false, depth = true)
    CaptureMode.AUTO, null -> ModeSetup(AVCapturePhotoQualityPrioritizationBalanced, autoHdr = true, lowLightBoost = false, depth = false)
}
