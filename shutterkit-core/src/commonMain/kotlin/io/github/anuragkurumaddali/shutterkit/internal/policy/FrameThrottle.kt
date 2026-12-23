// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.policy

/**
 * Lets through at most [maxFps] frames a second, judged by the frames' own timestamps so it needs no clock.
 * Used from the analysis thread only.
 */
internal class FrameThrottle(maxFps: Int) {
    private val intervalNanos = 1_000_000_000L / maxFps
    private var last = Long.MIN_VALUE

    fun tryAcquire(timestampNanos: Long): Boolean {
        // Camera timestamps jitter by a millisecond or two; without the slack a 30 fps stream throttled to 15
        // would sometimes miss a frame and drop to 10.
        if (last != Long.MIN_VALUE && timestampNanos - last < intervalNanos - JITTER_NANOS) return false
        last = timestampNanos
        return true
    }

    private companion object {
        const val JITTER_NANOS = 3_000_000L
    }
}
