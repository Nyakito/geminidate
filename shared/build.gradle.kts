plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

// The dot-matrix UI kit shared by Walk Clock and GeminiDate: views, colours,
// pill drawables and text styles. Plain framework only, like the apps.
android {
    namespace = "com.walkalarm.shared"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        minSdk = 27
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
