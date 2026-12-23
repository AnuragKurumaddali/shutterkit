// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal

import io.github.anuragkurumaddali.shutterkit.Frame
import io.github.anuragkurumaddali.shutterkit.InternalShutterKitApi
import io.github.anuragkurumaddali.shutterkit.Lens

/** Builds a [Frame] outside a camera session, for shutterkit-testing. [rgba] is used as is, not copied. */
@InternalShutterKitApi
public fun newFrame(width: Int, height: Int, rgba: ByteArray, timestampNanos: Long, lens: Lens): Frame {
    require(width > 0 && height > 0) { "Frame size must be positive, was ${width}x$height" }
    require(rgba.size == width * height * 4) { "rgba must hold width * height * 4 bytes" }
    return Frame(rgba).apply { set(width, height, timestampNanos, lens, image = null) }
}
