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
