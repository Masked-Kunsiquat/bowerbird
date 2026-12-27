import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    // KMP Android libraries only create lint tasks for main code when this plugin is applied.
    alias(libs.plugins.android.lint)
}

// This module is in two Gradle builds, Lattice's and hangr's: each keeps its output to itself. What
// it names from `libs` has to be in both version catalogs.
layout.buildDirectory = rootProject.layout.buildDirectory.dir("nano-lab")

// Runs rounds of invented examples against Nano on a phone, for tools/nano. Debug builds only: an app
// takes it with debugImplementation, so no release contains it or the alpha library it uses.
kotlin {
    android {
        namespace = "shared.nano.lab"
        compileSdk {
            version = release(libs.versions.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.minSdk.get().toInt()

        withHostTestBuilder {}

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        androidMain.dependencies {
            implementation(project(":nano:mlkit"))
            implementation(libs.mlkit.genai.decision)
            implementation(libs.androidx.activity.compose)
            implementation(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// The apps pin it for what they ship; this is for this module's own tests and lint.
dependencies {
    constraints {
        add("androidMainImplementation", libs.guava) {
            because("ML Kit brings Guava 32.0.0-jre, which has GHSA-xxph-c9ww-hj94; fixed since 33.7.2-android")
        }
    }
}
