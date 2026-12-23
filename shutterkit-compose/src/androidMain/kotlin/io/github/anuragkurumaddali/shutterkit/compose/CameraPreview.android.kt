// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.compose

import android.content.res.Configuration
import android.view.Surface
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.anuragkurumaddali.shutterkit.CameraContext
import io.github.anuragkurumaddali.shutterkit.CameraSession
import io.github.anuragkurumaddali.shutterkit.CameraState
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.compose.internal.previewTapToImage
import io.github.anuragkurumaddali.shutterkit.internal.backend.PreviewSurface
import io.github.anuragkurumaddali.shutterkit.internal.session.PreviewHost

/** Shows the preview in a CameraX `PreviewView`. */
@Composable
public actual fun CameraPreview(
    session: CameraSession,
    modifier: Modifier,
    fill: PreviewFill,
    onTap: ((NormalizedPoint) -> Unit)?,
) {
    val context = LocalContext.current
    val view = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    val host = session as? PreviewHost
    DisposableEffect(host, view) {
        host?.setPreviewSurface(PreviewSurface(view.surfaceProvider))
        onDispose { host?.setPreviewSurface(null) }
    }
    // Every camera stream is bound at 4:3, drawn upright in the screen's own orientation.
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val currentTap by rememberUpdatedState(onTap)
    Box(modifier) {
        AndroidView(
            factory = { view },
            modifier = Modifier.matchParentSize(),
            update = { it.scaleType = if (fill == PreviewFill.CROP) PreviewView.ScaleType.FILL_CENTER else PreviewView.ScaleType.FIT_CENTER },
        )
        if (onTap != null) {
            Spacer(
                Modifier.matchParentSize().pointerInput(fill, portrait, host) {
                    detectTapGestures { offset ->
                        val mirrored = (session.state.value as? CameraState.Ready)?.lens?.facing == Facing.FRONT
                        val rotation = (host?.deviceRotationDegrees ?: 0) - displayRotation(view)
                        previewTapToImage(
                            x = offset.x,
                            y = offset.y,
                            viewWidth = size.width.toFloat(),
                            viewHeight = size.height.toFloat(),
                            contentAspect = if (portrait) 3f / 4f else 4f / 3f,
                            fill = fill,
                            mirrored = mirrored,
                            rotationDegrees = rotation,
                        )?.let { point -> currentTap?.invoke(point) }
                    }
                },
            )
        }
    }
}

@Composable
internal actual fun rememberCameraContext(): CameraContext {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    return remember(context, owner) { CameraContext(context, owner) }
}

private fun displayRotation(view: PreviewView): Int = when (view.display?.rotation) {
    Surface.ROTATION_90 -> 90
    Surface.ROTATION_180 -> 180
    Surface.ROTATION_270 -> 270
    else -> 0
}
