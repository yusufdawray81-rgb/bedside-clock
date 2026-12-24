plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.dawray.edity"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dawray.edity.app"
        minSdk = 26
        targetSdk = 35
        // Each CI build gets a higher number, so Android treats it as an update.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.9.0-ai"

        ndk {
            // Phones from the last decade are 64-bit ARM; one ABI keeps the APK and CI build small.
            // CI passes -Pabi=x86_64 to run a real edit on an emulator; that build is never published.
            abiFilters += (project.findProperty("abi") as String?) ?: "arm64-v8a"
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=c++_static"
            }
        }
    }

    signingConfigs {
        // A fixed debug key, committed on purpose, so each new test APK
        // installs over the last one instead of failing with "App not installed".
        // It is only for test builds and protects nothing.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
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
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // On-device face detection, model bundled in the APK so it works offline.
    implementation("com.google.mlkit:face-detection:16.1.7")
    // On-device person cutout for photos (model bundled, works offline).
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")
    // Reading caption text in reference videos (bundled model, works offline).
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // On-device image labels: learns what kinds of pictures the references use.
    implementation("com.google.mlkit:image-labeling:17.0.9")
    // Runs Edi's brain (an open language model) on the phone.
    implementation("com.google.mediapipe:tasks-genai:0.10.24")

    // Takes background noise out from behind a voice, on the phone (DeepFilterNet 3, Apache 2.0).
    // Its own model makes the voice jump back and forth by 20 ms, so res/raw/deep_filter_mobile_model puts
    // the project's full model in its place: DeepFilterNet3_onnx.tar.gz from github.com/Rikorose/DeepFilterNet.
    implementation("io.github.kaleyravideo:android-deepfilternet:0.0.8")

    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-transformer:$media3")
    implementation("androidx.media3:media3-effect:$media3")
    implementation("androidx.media3:media3-common:$media3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
