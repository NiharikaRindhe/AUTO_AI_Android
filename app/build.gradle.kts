import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Vega server settings from local.properties (git-ignored): vega.server.url, vega.device.token, vega.car.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun localProp(key: String, default: String = "") = localProps.getProperty(key, default).trim()

android {
    namespace = "com.vega"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vega"
        // The head unit runs Android 14; 31 lets the app also run on an Android 12 test phone.
        // Newer APIs (AGSL orb shader, speech pack download, notification permission) are guarded.
        minSdk = 31
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        // Blank URL = no server: Vega runs fully offline on its rules.
        buildConfigField("String", "VEGA_SERVER_URL", "\"${localProp("vega.server.url")}\"")
        buildConfigField("String", "VEGA_DEVICE_TOKEN", "\"${localProp("vega.device.token")}\"")
        buildConfigField("String", "VEGA_CAR", "\"${localProp("vega.car", "sample")}\"")
    }

    buildTypes {
        // Target IVI: Qualcomm SM6225, 64-bit ARM only. Debug also carries x86_64 for the emulator.
        debug {
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            ndk { abiFilters += "arm64-v8a" }
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    // sherpa-onnx 1.13.8 (wake word now; speech-to-text and voices later). From github.com/k2-fsa/sherpa-onnx/releases.
    implementation(files("libs/sherpa-onnx-1.13.8.aar"))
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    // Real JSON parsing for tests of the bundled manual; not shipped in the APK.
    testImplementation("org.json:json:20240303")
}
