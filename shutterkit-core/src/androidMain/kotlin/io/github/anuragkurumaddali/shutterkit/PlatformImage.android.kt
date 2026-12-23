// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

import androidx.camera.core.ImageProxy

/**
 * Holds the CameraX image behind a [Frame].
 *
 * @property imageProxy The analysis image. Don't close it; ShutterKit does once [FrameAnalyzer.analyze] returns.
 */
@DelicateShutterKitApi
public actual class PlatformImage internal constructor(public val imageProxy: ImageProxy)

@OptIn(DelicateShutterKitApi::class)
internal actual fun platformImageOf(image: Any): PlatformImage = PlatformImage(image as ImageProxy)
