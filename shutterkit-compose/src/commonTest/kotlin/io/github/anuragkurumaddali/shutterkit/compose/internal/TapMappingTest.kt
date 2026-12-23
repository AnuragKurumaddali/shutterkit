// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.compose.internal

import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.compose.PreviewFill
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TapMappingTest {
    // A 300 x 600 portrait view showing a 3:4 portrait image.
    private fun tap(x: Float, y: Float, fill: PreviewFill = PreviewFill.CROP, mirrored: Boolean = false, rotation: Int = 0) =
        previewTapToImage(x, y, 300f, 600f, 3f / 4f, fill, mirrored, rotation)

    @Test
    fun crop_trimsTheSidesAndMapsTheCentre() {
        // Cropped to 450 x 600, so 75 px hang off each side.
        assertClose(NormalizedPoint(0.5f, 0.5f), tap(150f, 300f))
        assertClose(NormalizedPoint(75f / 450f, 0f), tap(0f, 0f))
        assertClose(NormalizedPoint(375f / 450f, 1f), tap(300f, 600f))
    }

    @Test
    fun fit_ignoresTapsInTheBars() {
        // Fitted to 300 x 400, with 100 px bars above and below.
        assertNull(tap(150f, 50f, PreviewFill.FIT))
        assertClose(NormalizedPoint(0f, 0f), tap(0f, 100f, PreviewFill.FIT))
        assertClose(NormalizedPoint(0.5f, 0.5f), tap(150f, 300f, PreviewFill.FIT))
    }

    @Test
    fun frontCamera_tapIsUnmirrored() {
        assertClose(NormalizedPoint(0f, 0f), tap(300f, 100f, PreviewFill.FIT, mirrored = true))
    }

    @Test
    fun screenNotTurningWithThePhone_tapIsTurnedIntoTheImage() {
        // Screen locked in portrait, phone on its side with its top to the left: the top of the screen is the
        // left edge of the upright image.
        assertClose(NormalizedPoint(0f, 0.5f), tap(150f, 100f, PreviewFill.FIT, rotation = 90))
        assertClose(NormalizedPoint(0.5f, 0.5f), tap(150f, 300f, PreviewFill.FIT, rotation = 270))
    }

    private fun assertClose(expected: NormalizedPoint, actual: NormalizedPoint?) {
        assertTrue(actual != null && abs(expected.x - actual.x) < 1e-4f && abs(expected.y - actual.y) < 1e-4f, "$actual != $expected")
    }
}
