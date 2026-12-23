// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

/** Where a [CameraSession] is in its life. See [CameraSession.state]. */
public sealed interface CameraState {
    /** The session was closed with [CameraSession.close]. It won't open again. */
    public data object Closed : CameraState

    /** The camera is opening, or waiting for the lifecycle to start again. */
    public data object Opening : CameraState

    /**
     * The camera is running and accepts captures.
     *
     * @property lens The lens in use.
     * @property capabilities What that lens can do.
     */
    public data class Ready(val lens: Lens, val capabilities: CameraCapabilities) : CameraState

    /**
     * The camera couldn't open or stopped working. Not final: [CameraSession.setLens] or the lifecycle starting
     * again tries once more.
     *
     * @property error What went wrong.
     */
    public data class Failed(val error: CameraError) : CameraState
}

/** Why something failed. Runtime failures come back as one of these, never as an exception. */
public sealed interface CameraError {
    /** The app doesn't have the permission it needs. ShutterKit never asks for it; the app does. */
    public data object PermissionDenied : CameraError

    /** The phone has no camera. */
    public data object NoCamera : CameraError

    /** Another app holds the camera. */
    public data object CameraInUse : CameraError

    /** The session was closed before the call finished, or the call came after [CameraSession.close]. */
    public data object SessionClosed : CameraError

    /** A capture was asked for before the session reached [CameraState.Ready]. */
    public data object NotReady : CameraError

    /**
     * The phone or this version of ShutterKit can't do what was asked.
     *
     * @property what A short description of the missing feature.
     */
    public data class Unsupported(val what: String) : CameraError

    /**
     * The photo or video couldn't be written.
     *
     * @property message What the platform reported.
     */
    public data class StorageFailed(val message: String) : CameraError

    /**
     * Any other failure reported by CameraX or AVFoundation.
     *
     * @property message What the platform reported.
     */
    public data class Platform(val message: String) : CameraError
}
