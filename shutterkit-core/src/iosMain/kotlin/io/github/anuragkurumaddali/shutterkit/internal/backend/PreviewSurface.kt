// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.backend

import io.github.anuragkurumaddali.shutterkit.InternalShutterKitApi
import platform.UIKit.UIView

/** Wraps the view the preview is drawn into. */
@InternalShutterKitApi
public actual class PreviewSurface(
    /** The view that hosts the preview layer. */
    public val view: UIView,
)
