import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Gem AI server settings from local.properties (git-ignored): vega.server.url, vega.device.token, vega.car.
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
        // Blank URL = no server: Gem AI runs fully offline on its rules.
        buildConfigField("String", "VEGA_SERVER_URL", "\"${localProp("vega.server.url")}\"")
        buildConfigField("String", "VEGA_DEVICE_TOKEN", "\"${localProp("vega.device.token")}\"")
        buildConfigField("String", "VEGA_CAR", "\"${localProp("vega.car", "sample")}\"")
        // The cloud model called straight from the app: test builds only (see debug below). Never in a release.
        buildConfigField("String", "VEGA_LLM_URL", "\"\"")
        buildConfigField("String", "VEGA_LLM_KEY", "\"\"")
        buildConfigField("String", "VEGA_LLM_MODEL", "\"\"")
        buildConfigField("String", "VEGA_LLM_REASONING", "\"none\"")
    }

    buildTypes {
        // Target IVI: Qualcomm SM6225, 64-bit ARM only. Debug also carries x86_64 for the emulator.
        debug {
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
            // Team test builds on our own IVI (7 Dec): the app calls NVIDIA itself, no server needed.
            // From local.properties (git-ignored). Anyone with this APK can read the key: replace it if one leaks.
            buildConfigField("String", "VEGA_LLM_URL", "\"${localProp("vega.llm.url")}\"")
            buildConfigField("String", "VEGA_LLM_KEY", "\"${localProp("vega.llm.key")}\"")
            buildConfigField("String", "VEGA_LLM_MODEL", "\"${localProp("vega.llm.model")}\"")
            buildConfigField("String", "VEGA_LLM_REASONING", "\"${localProp("vega.llm.reasoning", "none")}\"")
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
    // We only ship 64-bit. sherpa-onnx and onnxruntime-android both carry a 32-bit libonnxruntime.so,
    // which clash; leave the 32-bit folders out.
    packaging {
        jniLibs {
            excludes += listOf("lib/x86/**", "lib/armeabi-v7a/**")
        }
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
    // "Hey Gem" wake word: openWakeWord models (assets/wake). sherpa-onnx links its own ONNX Runtime
    // statically on arm64/x86_64, so this one does not clash with it.
    implementation(libs.onnxruntime.android)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    // Real JSON parsing for tests of the bundled manual; not shipped in the APK.
    testImplementation("org.json:json:20240303")
}
