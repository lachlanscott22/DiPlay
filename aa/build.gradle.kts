plugins {
    alias(libs.plugins.android.application)
}

// Android Auto (Car App Library, navigation category) front end for DiPlay.
// Stage 1: a test app that draws a pattern on the car surface and shows the touch
// events the car sends. Later stages route the CarPlay video into the same surface.
android {
    namespace = "com.shilapi.xcertplay.aa"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.shihab.diplay.aatest"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-aa-test"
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
    implementation(libs.androidx.app)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
}
