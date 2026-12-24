// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.policy

import io.github.anuragkurumaddali.shutterkit.CaptureMode

/**
 * The modes a lens supports, given the ones its platform [offered] processing for. AUTO and NATURAL need no
 * special processing, so every lens has them. Listed in declaration order so a mode picker stays stable.
 */
internal fun captureModes(offered: Set<CaptureMode>): Set<CaptureMode> =
    CaptureMode.entries.filter { it in offered || it == CaptureMode.AUTO || it == CaptureMode.NATURAL }.toSet()

/** [requested] if the lens supports it, otherwise AUTO. */
internal fun modeToUse(requested: CaptureMode, offered: Set<CaptureMode>): CaptureMode =
    if (requested in captureModes(offered)) requested else CaptureMode.AUTO

/**
 * What the backend should apply for [mode]: AUTO is the platform's automatic processing where it has one and the
 * plain camera (null) where it doesn't; every other mode is applied as itself.
 */
internal fun processingFor(mode: CaptureMode, offered: Set<CaptureMode>): CaptureMode? =
    if (mode == CaptureMode.AUTO && CaptureMode.AUTO !in offered) null else mode
