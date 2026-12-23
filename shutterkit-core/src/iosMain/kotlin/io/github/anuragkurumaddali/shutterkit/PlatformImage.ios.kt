// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalForeignApi::class)

package io.github.anuragkurumaddali.shutterkit

import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreVideo.CVPixelBufferRef

/**
 * Holds the AVFoundation pixel buffer behind a [Frame].
 *
 * @property pixelBuffer The frame's `CVPixelBufferRef`. Don't release it; ShutterKit does once
 *   [FrameAnalyzer.analyze] returns.
 */
@DelicateShutterKitApi
public actual class PlatformImage internal constructor(public val pixelBuffer: CVPixelBufferRef)

@OptIn(DelicateShutterKitApi::class)
@Suppress("UNCHECKED_CAST")
internal actual fun platformImageOf(image: Any): PlatformImage = PlatformImage(image as CVPixelBufferRef)
