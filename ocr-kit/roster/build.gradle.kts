plugins {
    kotlin("jvm") version "2.1.21"
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(project(":core"))
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "failed", "skipped") }
}
