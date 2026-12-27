// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}

// Aggregate iOS compile check for KMP modules (main sources for both iOS targets,
// test sources for the simulator). Wiring uses task paths (strings), so it is lazy
// and independent of project evaluation order.
val iosCompileCheck = tasks.register("iosCompileCheck") {
    group = "verification"
    description = "Compiles every Kotlin Multiplatform module for iOS (arm64 device + simulator)."
}

subprojects {
    val subproject = this
    plugins.withId("org.jetbrains.kotlin.multiplatform") {
        iosCompileCheck.configure {
            // Test sources too (simulator only: same sources, so one target is enough). A module without
            // iOS (nano/mlkit) has none of these.
            val names = setOf("compileKotlinIosArm64", "compileKotlinIosSimulatorArm64", "compileTestKotlinIosSimulatorArm64")
            dependsOn(subproject.tasks.matching { it.name in names })
        }
        // hangr's own modules each make their `test` task; the shared ones get it here, because in
        // Lattice's build the root makes it for them.
        if (subproject.path.startsWith(":nano:")) {
            subproject.tasks.register("test") {
                group = "verification"
                description = "Runs this module's Android host tests and JVM tests."
                val names = setOf("testAndroidHostTest", "jvmTest")
                dependsOn(subproject.tasks.matching { it.name in names })
            }
        }
    }
}
