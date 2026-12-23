// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalForeignApi::class)

package io.github.anuragkurumaddali.shutterkit.compose

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import io.github.anuragkurumaddali.shutterkit.CameraContext
import io.github.anuragkurumaddali.shutterkit.CameraSession
import io.github.anuragkurumaddali.shutterkit.CameraState
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.compose.internal.CameraPreviewView
import io.github.anuragkurumaddali.shutterkit.compose.internal.previewTapToImage
import io.github.anuragkurumaddali.shutterkit.internal.backend.PreviewSurface
import io.github.anuragkurumaddali.shutterkit.internal.session.PreviewHost
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill

/** Shows the preview in an `AVCaptureVideoPreviewLayer`, upright for the screen and mirrored for front cameras. */
@Composable
public actual fun CameraPreview(
    session: CameraSession,
    modifier: Modifier,
    fill: PreviewFill,
    onTap: ((NormalizedPoint) -> Unit)?,
) {
    val view = remember { CameraPreviewView() }
    val host = session as? PreviewHost
    DisposableEffect(host, view) {
        host?.setPreviewSurface(PreviewSurface(view.previewLayer))
        onDispose { host?.setPreviewSurface(null) }
    }
    val state by session.state.collectAsState()
    // A new lens brings a new preview connection, which starts out in its default orientation.
    LaunchedEffect(state) { view.setNeedsLayout() }
    val currentTap by rememberUpdatedState(onTap)
    Box(modifier) {
        UIKitView(
            factory = { view },
            modifier = Modifier.matchParentSize(),
            update = {
                it.previewLayer.videoGravity = if (fill == PreviewFill.CROP) AVLayerVideoGravityResizeAspectFill else AVLayerVideoGravityResizeAspect
            },
            // Taps go to the Compose layer above, which turns them into image coordinates.
            properties = UIKitInteropProperties(interactionMode = null),
        )
        if (onTap != null) {
            Spacer(
                Modifier.matchParentSize().pointerInput(fill, host) {
                    detectTapGestures { offset ->
                        val mirrored = (session.state.value as? CameraState.Ready)?.lens?.facing == Facing.FRONT
                        val screen = view.interfaceRotationDegrees()
                        previewTapToImage(
                            x = offset.x,
                            y = offset.y,
                            viewWidth = size.width.toFloat(),
                            viewHeight = size.height.toFloat(),
                            // The photo preset streams 4:3, drawn upright in the screen's own orientation.
                            contentAspect = if (screen % 180 == 0) 3f / 4f else 4f / 3f,
                            fill = fill,
                            mirrored = mirrored,
                            rotationDegrees = (host?.deviceRotationDegrees ?: 0) - screen,
                        )?.let { point -> currentTap?.invoke(point) }
                    }
                },
            )
        }
    }
}

@Composable
internal actual fun rememberCameraContext(): CameraContext = remember { CameraContext() }
