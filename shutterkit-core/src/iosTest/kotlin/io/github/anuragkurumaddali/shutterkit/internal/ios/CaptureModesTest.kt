// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.CaptureMode
import platform.AVFoundation.AVCapturePhotoQualityPrioritizationBalanced
import platform.AVFoundation.AVCapturePhotoQualityPrioritizationQuality
import platform.AVFoundation.AVCapturePhotoQualityPrioritizationSpeed
import kotlin.test.Test
import kotlin.test.assertEquals

class CaptureModesTest {
    @Test
    fun offeredModes_followWhatTheCameraHas() {
        assertEquals(emptySet(), offeredModes(hdr = false, lowLightBoost = false, depth = false))
        assertEquals(setOf(CaptureMode.HDR), offeredModes(hdr = true, lowLightBoost = false, depth = false))
        assertEquals(setOf(CaptureMode.NIGHT), offeredModes(hdr = false, lowLightBoost = true, depth = false))
        assertEquals(setOf(CaptureMode.PORTRAIT), offeredModes(hdr = false, lowLightBoost = false, depth = true))
        // AUTO is never offered: the plain camera already is iOS's automatic processing.
        assertEquals(
            setOf(CaptureMode.HDR, CaptureMode.NIGHT, CaptureMode.PORTRAIT),
            offeredModes(hdr = true, lowLightBoost = true, depth = true),
        )
    }

    @Test
    fun eachMode_setsUpAvFoundationAsDocumented() {
        val plain = ModeSetup(AVCapturePhotoQualityPrioritizationBalanced, autoHdr = true, lowLightBoost = false, depth = false)
        assertEquals(plain, modeSetup(null))
        assertEquals(plain, modeSetup(CaptureMode.AUTO))
        assertEquals(
            ModeSetup(AVCapturePhotoQualityPrioritizationSpeed, autoHdr = false, lowLightBoost = false, depth = false),
            modeSetup(CaptureMode.NATURAL),
        )
        assertEquals(
            ModeSetup(AVCapturePhotoQualityPrioritizationQuality, autoHdr = true, lowLightBoost = false, depth = false),
            modeSetup(CaptureMode.HDR),
        )
        assertEquals(
            ModeSetup(AVCapturePhotoQualityPrioritizationQuality, autoHdr = true, lowLightBoost = true, depth = false),
            modeSetup(CaptureMode.NIGHT),
        )
        assertEquals(
            ModeSetup(AVCapturePhotoQualityPrioritizationBalanced, autoHdr = true, lowLightBoost = false, depth = true),
            modeSetup(CaptureMode.PORTRAIT),
        )
    }
}
