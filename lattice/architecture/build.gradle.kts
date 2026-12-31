// The house rules as tests (#151): a JVM module with no code of its own, nothing of it ships.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    testImplementation(kotlin("test"))
    testImplementation(libs.konsist)
}

tasks.test {
    // The tests read every module's source, so a change to any of it runs them again.
    inputs.files(fileTree(rootDir) { include("lattice/*/src/**/*.kt", "lattice/*/*/src/**/*.kt", "shared/*/src/**/*.kt", "shared/*/*/src/**/*.kt") })
        .withPropertyName("sources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // ...and what people read (everythingToReadIsAmerican).
    inputs.files(
        fileTree(rootDir) {
            include(
                "lattice/*/src/**/strings.xml",
                "lattice/*/*/src/**/strings.xml",
                "shared/*/src/**/strings.xml",
                "docs/site/**/*.md",
                "README.md",
                "lattice/*.md",
            )
        },
    )
        .withPropertyName("words")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
