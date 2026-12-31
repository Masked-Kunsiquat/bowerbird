// Stands for Hangr as a whole: `./gradlew -p hangr test` runs Hangr's modules and, through the tasks below,
// the shared ones it is built from.
listOf("test", "lint", "iosCompileCheck").forEach { check ->
    tasks.register(check) {
        group = "verification"
        description = "Runs $check in the shared modules Hangr uses."
        dependsOn(listOf(":shared:base", ":shared:ui", ":shared:nano:core", ":shared:nano:mlkit", ":shared:nano:lab").map { "$it:$check" })
    }
}
