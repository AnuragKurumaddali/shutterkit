// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

/**
 * What a [CameraSession] needs from the platform to open the camera.
 *
 * On Android it holds a `Context` and the `LifecycleOwner` the camera follows. On iOS it holds nothing.
 */
public expect class CameraContext

/**
 * How a [CameraSession] starts.
 *
 * @property lens The camera to open first.
 * @property mode The capture mode to use once the camera is ready, if the lens supports it.
 * @property logger Where ShutterKit sends its log lines. Silent by default.
 */
public data class CameraConfig(
    val lens: Lens = Lens(Facing.BACK),
    val mode: CaptureMode = CaptureMode.AUTO,
    val logger: ShutterKitLogger = ShutterKitLogger.None,
)
