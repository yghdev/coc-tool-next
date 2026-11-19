plugins {
    id("com.android.library") version "8.9.2"
    kotlin("android") version "2.1.21"
}

android {
    namespace = "cococr.android"
    compileSdk = 35
    defaultConfig {
        minSdk = 30
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
}
