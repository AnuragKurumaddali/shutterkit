// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

/** How serious a log line is. */
public enum class LogLevel { DEBUG, INFO, WARN, ERROR }

/**
 * Receives ShutterKit's log lines. Only sizes, timings and error messages are logged, never image content.
 */
public fun interface ShutterKitLogger {
    /**
     * Called for each log line, on whatever thread produced it.
     *
     * @param level How serious it is.
     * @param message What happened.
     * @param error The exception behind it, if any.
     */
    public fun log(level: LogLevel, message: String, error: Throwable?)

    /** Holds [None]. */
    public companion object {
        /** Drops everything. The default. */
        public val None: ShutterKitLogger = ShutterKitLogger { _, _, _ -> }
    }
}
