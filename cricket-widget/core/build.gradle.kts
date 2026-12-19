plugins {
    id("org.jetbrains.kotlin.jvm")
}


dependencies {
    // Android ships org.json in the framework, so it is compile-only here.
    compileOnly("org.json:json:20240303")
    testImplementation("org.json:json:20240303")
    testImplementation(kotlin("test"))
}

tasks.test { useJUnit() }
