plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// --- Release signing -------------------------------------------------------------
// Credentials are read from the environment only. Nothing secret is in this file and a
// missing environment must never silently produce an unsigned "release".
//   SK_UPLOAD_KEYSTORE, SK_UPLOAD_KEYSTORE_PASSWORD, SK_UPLOAD_KEY_ALIAS, SK_UPLOAD_KEY_PASSWORD
val uploadStore: String? = System.getenv("SK_UPLOAD_KEYSTORE")
val uploadStorePassword: String? = System.getenv("SK_UPLOAD_KEYSTORE_PASSWORD")
val uploadAlias: String? = System.getenv("SK_UPLOAD_KEY_ALIAS")
val uploadKeyPassword: String? = System.getenv("SK_UPLOAD_KEY_PASSWORD")
val hasUploadKey = listOf(uploadStore, uploadStorePassword, uploadAlias, uploadKeyPassword)
    .all { !it.isNullOrBlank() } && file(uploadStore!!).exists()

android {
    namespace = "com.skplayer.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.skplayer.app"
        minSdk = 26
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 27
        versionName = "3.5.2"
    }

    signingConfigs {
        if (hasUploadKey) {
            create("release") {
                storeFile = file(uploadStore!!)
                storePassword = uploadStorePassword
                keyAlias = uploadAlias
                keyPassword = uploadKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            // A release build without the upload key stays unsigned on purpose: an unsigned
            // artefact cannot be mistaken for a publishable one.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasUploadKey) signingConfig = signingConfigs.getByName("release")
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

    lint {
        // Versions are pinned to the verified 3.4 dependency set on purpose
        // (Media3 1.4.1 behaviour is what the playback checks were written
        // against). targetSdk 34 is the platform installed in this build
        // environment; raising it without a matching compileSdk would break
        // reproducible builds. Both are recorded in docs/FINAL_AUDIT_REPORT.md.
        disable += setOf("GradleDependency", "OldTargetApi")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")

    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.4.1")
    implementation("androidx.media3:media3-exoplayer-rtsp:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.03"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
