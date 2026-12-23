// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.anuragkurumaddali.shutterkit.CameraConfig
import io.github.anuragkurumaddali.shutterkit.CameraContext
import io.github.anuragkurumaddali.shutterkit.CameraSession
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint

/**
 * Opens a [CameraSession] for as long as this call stays in the composition, and closes it when it leaves.
 * On Android the session follows the composition's `LifecycleOwner`.
 *
 * @param config Read once, when the session opens.
 */
@Composable
public fun rememberCameraSession(config: CameraConfig = CameraConfig()): CameraSession {
    val context = rememberCameraContext()
    val session = remember(context) { CameraSession(context, config) }
    DisposableEffect(session) { onDispose { session.close() } }
    return session
}

/**
 * Shows the live camera image of [session].
 *
 * @param fill Whether the image fills the bounds and trims the edges, or fits inside them.
 * @param onTap Called with the tapped spot in the upright, unmirrored image of the current lens, ready to pass to
 *   [CameraSession.setFocusPoint]. Taps outside the image, in [PreviewFill.FIT] bars, are ignored.
 */
@Composable
public expect fun CameraPreview(
    session: CameraSession,
    modifier: Modifier = Modifier,
    fill: PreviewFill = PreviewFill.CROP,
    onTap: ((NormalizedPoint) -> Unit)? = null,
)

@Composable
internal expect fun rememberCameraContext(): CameraContext
