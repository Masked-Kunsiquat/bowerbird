import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    // KMP Android libraries only create lint tasks for main code when this plugin is applied.
    alias(libs.plugins.android.lint)
}

// The look both apps share (#323). It knows neither app, and no data layer.
kotlin {
    android {
        namespace = "shared.ui"
        compileSdk {
            version = release(libs.versions.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.minSdk.get().toInt()

        withHostTestBuilder {}

        // Packs the Compose resources (composeResources/) into the Android build.
        androidResources { enable = true }

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            // api: composables, and these libraries' types in their signatures.
            api(libs.compose.mp.runtime)
            api(libs.compose.mp.ui)
            // api: leave() is inlined into the modules that call it.
            api(libs.jetbrains.navigation.compose)
            api(libs.compose.mp.foundation)
            api(libs.compose.mp.material3)
            // api: UiText names an app's own resources.
            api(libs.compose.mp.components.resources)
        }
        androidMain.dependencies {
            // The system bars' icons (WindowCompat).
            implementation(libs.androidx.core.ktx)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            // Headless Compose UI tests (runComposeUiTest) on the desktop JVM.
            implementation(libs.compose.mp.ui.test)
            // Compose 1.13 publishes desktop binaries for every OS in ui itself (replaces compose.desktop.currentOs).
            implementation(libs.compose.mp.ui)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}

compose.resources {
    packageOfResClass = "shared.ui.resources"
    publicResClass = false
}
