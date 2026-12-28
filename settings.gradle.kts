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

rootProject.name = "Lattice"

// Lattice, still in the folders at the root of the repository; #322 moves them into lattice/.
listOf(
    "app",
    "architecture",
    "core:ai",
    "core:data",
    "core:sample",
    "core:ui",
    "features:insights",
    "features:journal",
    "features:people",
    "features:settings",
    "shared",
).forEach { module ->
    include(":lattice:$module")
}
listOf("app", "architecture", "core", "features", "shared").forEach { folder ->
    project(":lattice:$folder").projectDir = file(folder)
}
listOf("ai", "data", "sample", "ui").forEach { project(":lattice:core:$it").projectDir = file("core/$it") }
listOf("insights", "journal", "people", "settings").forEach { project(":lattice:features:$it").projectDir = file("features/$it") }

include(":hangr:app")
include(":hangr:core:data")
include(":hangr:core:ui")
include(":hangr:features:wardrobe")
include(":hangr:features:outfits")
include(":hangr:features:stats")
include(":hangr:features:settings")
include(":hangr:features:recommendations")
include(":hangr:features:chat")
include(":hangr:shared")
include(":hangr:platform:gms")
include(":hangr:tools:demo-backup")

// In both apps.
include(":nano:core")
include(":nano:mlkit")
include(":nano:lab")
