// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.policy

import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendException
import io.github.anuragkurumaddali.shutterkit.internal.backend.FailureReason

internal fun cameraErrorFor(error: Throwable): CameraError {
    val message = error.message ?: error::class.simpleName ?: "Unknown error"
    if (error !is BackendException) return CameraError.Platform(message)
    return when (error.reason) {
        FailureReason.PERMISSION_DENIED -> CameraError.PermissionDenied
        FailureReason.NO_CAMERA -> CameraError.NoCamera
        FailureReason.CAMERA_IN_USE -> CameraError.CameraInUse
        FailureReason.UNSUPPORTED -> CameraError.Unsupported(message)
        FailureReason.STORAGE -> CameraError.StorageFailed(message)
        FailureReason.PLATFORM -> CameraError.Platform(message)
    }
}
