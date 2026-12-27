pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

@Suppress("UnstableApiUsage")
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Closet"
include(":app")
include(":core:data")
include(":core:ui")
include(":features:wardrobe")
include(":features:outfits")
include(":features:stats")
include(":features:settings")
include(":features:recommendations")
include(":features:chat")
include(":shared")
include(":platform:gms")
include(":tools:demo-backup")

// Shared with Lattice: one folder at the root of the repository, in both builds.
include(":nano:core")
include(":nano:mlkit")
include(":nano:lab")
project(":nano").projectDir = file("../nano")
project(":nano:core").projectDir = file("../nano/core")
project(":nano:mlkit").projectDir = file("../nano/mlkit")
project(":nano:lab").projectDir = file("../nano/lab")
