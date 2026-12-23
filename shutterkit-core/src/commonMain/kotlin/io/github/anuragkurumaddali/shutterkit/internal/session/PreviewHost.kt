// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.session

import io.github.anuragkurumaddali.shutterkit.InternalShutterKitApi
import io.github.anuragkurumaddali.shutterkit.internal.backend.PreviewSurface

/** Lets shutterkit-compose attach a preview to a session it didn't create. */
@InternalShutterKitApi
public interface PreviewHost {
    /** Display rotation, in degrees, that frames and photos are upright for right now. */
    public val deviceRotationDegrees: Int

    /** Draws the preview into [surface], or stops when it is null. */
    public fun setPreviewSurface(surface: PreviewSurface?)
}
