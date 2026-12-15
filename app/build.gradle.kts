// HIDE para Android: the app, uk.hideapp.hide (issue #1). It talks to the engine only through
// :hidecore's facade.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "uk.hideapp.hide"
    compileSdk = 36

    defaultConfig {
        applicationId = "uk.hideapp.hide"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The two ABIs the engine is built for; no 32-bit devices (issue #1, «Out of Scope»).
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    androidResources {
        // English, Portuguese and Spanish, and nothing else, not even from a library: a device in any
        // other language sees the app in English.
        localeFilters += listOf("en", "pt", "es")
        // The app's language can be chosen in the system's settings (Android 13+).
        generateLocaleConfig = true
    }

    signingConfigs {
        // The upload key (issue #12) stays outside the repository: its file and passwords come from the
        // HIDE_UPLOAD_* variables, and without them a release build is left unsigned.
        create("upload") {
            System.getenv("HIDE_UPLOAD_STORE_FILE")?.let { storeFile = file(it) }
            storePassword = System.getenv("HIDE_UPLOAD_STORE_PASSWORD")
            keyAlias = System.getenv("HIDE_UPLOAD_KEY_ALIAS")
            keyPassword = System.getenv("HIDE_UPLOAD_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            if (System.getenv("HIDE_UPLOAD_STORE_FILE") != null) signingConfig = signingConfigs.getByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        // The images written by the HIDE web, which :hidecore's tests also read: one copy of them.
        getByName("androidTest").assets.srcDir("../hidecore/src/androidTest/assets")
    }

    buildFeatures {
        compose = true
    }

    lint {
        // compileSdk and targetSdk are 36 (issue #1) and the AndroidX versions are the last that
        // build with it (gradle/libs.versions.toml): newer ones are not an option yet.
        disable += listOf("OldTargetApi", "GradleDependency", "AndroidGradlePluginVersion")
        warningsAsErrors = true
    }
}

dependencies {
    implementation(project(":hidecore"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.exifinterface)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    // PreviewView only. camera-video is for recording, which CameraController alone uses, and
    // brings media3, whose manifest asks for ACCESS_NETWORK_STATE (ADR-0006).
    implementation(libs.camera.view) { exclude(group = "androidx.camera", module = "camera-video") }
    debugImplementation(libs.compose.ui.tooling)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.espresso.intents)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.zxing.core)
}
