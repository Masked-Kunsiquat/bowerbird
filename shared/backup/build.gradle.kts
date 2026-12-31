import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // The settings kept on the phone (StoredBackupEncryption).
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    // KMP Android libraries only create lint tasks for main code when this plugin is applied.
    alias(libs.plugins.android.lint)
}

// Encrypted backups (#195, #325): locking a backup with a password and a recovery code, and opening it. What a backup holds is
// each app's own. A module of its own because it brings in the age library.
kotlin {
    android {
        namespace = "shared.backup"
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

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    iosArm64()
    iosSimulatorArm64()

    // javaSharedMain: code over java.* (zips, files, the age library) that Android and the desktop JVM share, so
    // the JVM tests run the very code the app ships. Main only: the test source sets are as before.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("javaShared") {
                withCompilations {
                    it.compilationName == KotlinCompilation.MAIN_COMPILATION_NAME &&
                        (it.target.platformType == KotlinPlatformType.jvm || it.target.platformType == KotlinPlatformType.androidJvm)
                }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            // api: the result type and the clock are in the signatures.
            api(project(":shared:base"))
            // api: BackupEncryption.state is a Flow.
            api(libs.kotlinx.coroutines.core)
        }
        getByName("javaSharedMain").dependencies {
            // Used only by BackupLock.kt and LockedBackup.kt.
            implementation(libs.kage)
            // The settings file (StoredBackupEncryption).
            implementation(libs.kotlinx.serialization.json)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
