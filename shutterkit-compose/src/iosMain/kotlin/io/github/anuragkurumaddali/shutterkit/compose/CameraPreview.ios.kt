// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.anuragkurumaddali.shutterkit.CameraContext
import io.github.anuragkurumaddali.shutterkit.CameraSession
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint

/** Reserves the preview's space. The AVFoundation preview layer isn't wired up yet, so it stays empty. */
@Composable
public actual fun CameraPreview(
    session: CameraSession,
    modifier: Modifier,
    fill: PreviewFill,
    onTap: ((NormalizedPoint) -> Unit)?,
) {
    Box(modifier)
}

@Composable
internal actual fun rememberCameraContext(): CameraContext = remember { CameraContext() }
