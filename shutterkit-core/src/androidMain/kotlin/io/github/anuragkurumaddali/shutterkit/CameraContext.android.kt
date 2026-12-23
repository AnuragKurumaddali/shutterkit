// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

import android.content.Context
import androidx.lifecycle.LifecycleOwner

/**
 * What a [CameraSession] needs on Android.
 *
 * @param context Any context; the session keeps only the application context.
 * @param lifecycleOwner The camera runs while this is started and is released while it is stopped.
 */
public actual class CameraContext(
    internal val context: Context,
    internal val lifecycleOwner: LifecycleOwner,
)
