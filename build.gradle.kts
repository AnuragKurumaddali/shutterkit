// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.maven.publish) apply false
    alias(libs.plugins.dokka)
}

// One API reference covering every published module: ./gradlew dokkaGenerate
dependencies {
    dokka(projects.shutterkitCore)
    dokka(projects.shutterkitCompose)
    dokka(projects.shutterkitTesting)
}
