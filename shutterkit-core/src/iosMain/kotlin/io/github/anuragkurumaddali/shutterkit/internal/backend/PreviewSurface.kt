// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.backend

import io.github.anuragkurumaddali.shutterkit.InternalShutterKitApi
import platform.AVFoundation.AVCaptureVideoPreviewLayer

/** Wraps the layer the preview is drawn into. Whoever shows it sizes and orients it; the session only feeds it. */
@InternalShutterKitApi
public actual class PreviewSurface(
    /** The layer the camera session is attached to. */
    public val layer: AVCaptureVideoPreviewLayer,
)
