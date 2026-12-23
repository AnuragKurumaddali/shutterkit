// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

/** Which side of the phone a camera faces. */
public enum class Facing { BACK, FRONT }

/** The kind of lens: the main wide camera, or an ultra-wide or telephoto where the phone has one. */
public enum class LensType { WIDE, ULTRA_WIDE, TELEPHOTO }

/**
 * A camera picked by the side it faces and its lens type.
 *
 * @property facing The side of the phone the camera faces.
 * @property type The lens on that side. Defaults to the main wide camera.
 */
public data class Lens(val facing: Facing, val type: LensType = LensType.WIDE)

/** What the flash does when a photo is taken. */
public enum class FlashMode { OFF, AUTO, ON }

/**
 * How photos are processed.
 *
 * [AUTO] lets the phone choose its own processing, or none if it has no automatic mode. [NATURAL] skips extra
 * processing and favours quality over shutter speed. Both are always available. [HDR], [NIGHT] and [PORTRAIT]
 * use the phone's own processing for them and are listed in [CameraCapabilities.captureModes] only on lenses
 * where the phone really supports them.
 */
public enum class CaptureMode { AUTO, NATURAL, HDR, NIGHT, PORTRAIT }

/**
 * A point in the camera image, each axis from 0 to 1 with the origin at the top left.
 *
 * Points are always in the upright, unmirrored image of the current lens, the same space as [Frame],
 * so a point found by analysing a frame can be passed straight to [CameraSession.setFocusPoint].
 *
 * @property x Distance from the left edge, 0 to 1.
 * @property y Distance from the top edge, 0 to 1.
 */
public data class NormalizedPoint(val x: Float, val y: Float)
