// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

/** Marks API that works but whose shape may change in a minor release. */
@RequiresOptIn(
    message = "This ShutterKit API may change in a minor release.",
    level = RequiresOptIn.Level.WARNING,
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.TYPEALIAS)
public annotation class ExperimentalShutterKitApi

/** Marks API that is easy to misuse, such as [PlatformImage], which is only valid inside [FrameAnalyzer.analyze]. */
@RequiresOptIn(
    message = "This ShutterKit API is easy to misuse. Read its documentation before opting in.",
    level = RequiresOptIn.Level.WARNING,
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.TYPEALIAS)
public annotation class DelicateShutterKitApi

/** Marks declarations that are public only so ShutterKit's own modules can reach each other. Never use them in an app. */
@RequiresOptIn(
    message = "This is ShutterKit internal API. It can change or disappear in any release.",
    level = RequiresOptIn.Level.ERROR,
)
@Retention(AnnotationRetention.BINARY)
@Target(
    AnnotationTarget.CLASS,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY,
    AnnotationTarget.TYPEALIAS,
    AnnotationTarget.CONSTRUCTOR,
)
public annotation class InternalShutterKitApi
