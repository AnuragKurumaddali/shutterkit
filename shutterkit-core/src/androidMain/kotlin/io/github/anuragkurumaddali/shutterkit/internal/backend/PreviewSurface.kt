// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.backend

import androidx.camera.core.Preview
import io.github.anuragkurumaddali.shutterkit.InternalShutterKitApi

/** Wraps the CameraX surface provider of the view the preview is drawn into. */
@InternalShutterKitApi
public actual class PreviewSurface(
    /** Where CameraX draws the preview. */
    public val provider: Preview.SurfaceProvider,
)
