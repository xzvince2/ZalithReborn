// From Zalith Launcher 2 (GPL-3.0-or-later), built with this project's toolchain
plugins {
    id("com.android.library")
}

android {
    namespace = "com.movtery.inputmap"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.9.1")
}
