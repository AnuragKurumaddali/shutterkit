// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.backend

import io.github.anuragkurumaddali.shutterkit.CameraContext
import io.github.anuragkurumaddali.shutterkit.ShutterKitLogger
import io.github.anuragkurumaddali.shutterkit.internal.android.CameraXBackend

internal actual fun createCameraBackend(context: CameraContext, logger: ShutterKitLogger): CameraBackend =
    CameraXBackend(context.context.applicationContext, context.lifecycleOwner, logger)
