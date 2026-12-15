plugins {
    id("com.android.library")
}

// Android Auto (Car App Library, navigation category) front end for DiPlay. It draws on the car
// surface: a test pattern until a CarPlay session runs, then the CarPlay video, with the car's
// taps, drags and pinch sent back to the iPhone through ExternalDisplayBridge in :common.
android {
    namespace = "com.shilapi.xcertplay.aa"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":common"))
    implementation(libs.androidx.app)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
}
