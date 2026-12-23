// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

rootProject.name = "ShutterKit"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

include(":shutterkit-core")
include(":shutterkit-compose")
include(":shutterkit-testing")
include(":sample:shared")
include(":sample:androidApp")
