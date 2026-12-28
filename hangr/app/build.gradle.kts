import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Signing credentials — resolved in priority order:
//   1. Environment variables (set by `op run --env-file=.env.build` locally,
//      or by GitHub Actions secrets in CI)
//   2. keystore.properties fallback (gitignored local file)
// If neither is present the release build type has no signingConfig (unsigned).
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) keystorePropertiesFile.inputStream().use { load(it) }
}

fun signingProp(envKey: String, propKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(propKey)?.takeIf { it.isNotBlank() }

val signingStoreFile   = signingProp("KEYSTORE_FILE_PATH", "storeFile")
val signingStorePass   = signingProp("KEYSTORE_PASSWORD",  "storePassword")
val signingKeyAlias    = signingProp("KEY_ALIAS",          "keyAlias")
val signingKeyPass     = signingProp("KEY_PASSWORD",       "keyPassword")
val canSign            = listOf(signingStoreFile, signingStorePass, signingKeyAlias, signingKeyPass).all { it != null }

android {
    namespace = "com.closet"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.closet"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 16
        versionName = "0.11.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        // Full build: includes GMS-backed features (Gemini Nano, future segmentation, etc.)
        // Use this for local dev, GitHub releases, and sideload APKs.
        create("full") {
            dimension = "distribution"
        }
        // FOSS build: no Google Play Services dependencies.
        // GMS features are stubbed to no-ops; everything else is identical.
        // Target: F-Droid distribution.
        create("foss") {
            dimension = "distribution"
        }
    }

    if (canSign) {
        signingConfigs {
            create("release") {
                storeFile = file(signingStoreFile!!)
                storePassword = signingStorePass
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPass
            }
        }
    }

    buildTypes {
        debug {
            // A separate app with its own data, so a test build never touches the real wardrobe.
            // src/debug overrides the app name and the shortcuts, whose targetPackage must match.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (canSign) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    lint {
        // androidx.startup.InitializationProvider is a transitive WorkManager dependency;
        // lint can't resolve transitive classes in release mode — known false positive.
        disable += "MissingClass"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Release APKs are also copied to build/outputs/hangr/hangr-<flavor>-<versionName>.apk, where
// hangr-release.yml picks them up. AGP 9's variant API cannot rename an output in place.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val apkDir = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.APK)
        val versionName = variant.outputs.single().versionName
        val flavor = variant.flavorName
        val taskSuffix = variant.name.replaceFirstChar { it.uppercase() }
        val copyApk = tasks.register<Copy>("copy${taskSuffix}HangrApk") {
            from(apkDir) { include("*.apk") }
            into(layout.buildDirectory.dir("outputs/hangr"))
            rename { "hangr-$flavor-${versionName.get()}.apk" }
        }
        tasks.matching { it.name == "assemble$taskSuffix" }.configureEach { finalizedBy(copyApk) }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

tasks.withType<Test>().configureEach {
    // DebugShortcutsTest compares the two copies, so a change to either runs it again.
    inputs.files("src/main/res/xml/shortcuts.xml", "src/debug/res/xml/shortcuts.xml")
        .withPropertyName("shortcuts")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

// A configuration for one flavor of one build type has to be made by hand.
configurations.create("fullDebugImplementation")

dependencies {
    implementation(project(":hangr:core:data"))
    implementation(project(":hangr:core:ui"))
    implementation(project(":hangr:shared"))
    implementation(libs.room.runtime)
    implementation(project(":hangr:features:wardrobe"))
    implementation(project(":hangr:features:outfits"))
    implementation(project(":hangr:features:stats"))
    implementation(project(":hangr:features:settings"))
    implementation(project(":hangr:features:recommendations"))
    implementation(project(":hangr:features:chat"))
    // GMS / ML Kit implementations — full flavor only; the only GMS scoping in the build.
    "fullImplementation"(project(":hangr:platform:gms"))
    // Debug builds of the full flavor only: rounds of invented questions against Nano (tools/nano).
    "fullDebugImplementation"(project(":shared:nano:lab"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    
    // Navigation
    implementation(libs.jetbrains.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    
    // Required for Material 3 XML theme parent
    implementation(libs.google.material)

    // Koin
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.koin.androidx.workmanager)

    // Logging
    implementation(libs.timber)

    testImplementation(libs.junit)
    testImplementation(platform(libs.koin.bom))
    testImplementation(libs.koin.test.junit4)
    testImplementation(libs.mockk)
    testImplementation(libs.ktor.client.okhttp)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
