// Hangr's house rules as tests (#324): a JVM module with no code of its own, nothing of it ships.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    testImplementation(kotlin("test"))
    testImplementation(libs.konsist)
}

tasks.test {
    // The tests read every module's source, so a change to any of it runs them again.
    inputs.files(fileTree(rootDir) { include("hangr/*/src/**/*.kt", "hangr/*/*/src/**/*.kt") })
        .withPropertyName("sources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // ...and what people read (everythingToReadIsAmerican).
    inputs.files(
        fileTree(rootDir) {
            include("hangr/*/src/**/strings.xml", "hangr/*/*/src/**/strings.xml", "hangr/docs/site/**/*.md", "hangr/*.md")
        },
    )
        .withPropertyName("words")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
