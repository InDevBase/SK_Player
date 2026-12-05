plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.skplayer.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.skplayer.app"
        minSdk = 26
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 28
        versionName = "4.1.0"
    }

    buildTypes {
        // The development build must be installable next to the published app, so it uses
        // its own application id. 3.5.1 (com.skplayer.app) stays untouched on the device.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
            // Monetization is development-only in this mission: the official Google demo
            // ad unit, the UMP consent flow and the fake billing provider. The release
            // build type compiles none of it (see the debugImplementation block below),
            // so a production build cannot show a demo ad or grant a test entitlement.
            buildConfigField("String", "ADS_MODE", "\"TEST\"")
            buildConfigField("String", "ADMOB_APP_ID", "\"ca-app-pub-3940256099942544~3347511713\"")
            buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
            buildConfigField("String", "BILLING_MODE", "\"FAKE\"")
            // Play licensing public key (not a secret: it is the public half). Empty until the
            // owner copies it from Play Console, which makes client verification fail closed.
            buildConfigField("String", "PLAY_PUBLIC_KEY", "\"\"")
        }

        release {
            isMinifyEnabled = false
            // Advertising and billing are OFF and unlinked in production until the owner
            // supplies real AdMob IDs and activates the Play product.
            buildConfigField("String", "ADS_MODE", "\"OFF\"")
            buildConfigField("String", "ADMOB_APP_ID", "\"\"")
            buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"\"")
            buildConfigField("String", "BILLING_MODE", "\"DISABLED\"")
            buildConfigField("String", "PLAY_PUBLIC_KEY", "\"\"")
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

    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.4.1")
    implementation("androidx.media3:media3-exoplayer-rtsp:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")
    // P3 background playback: MediaSessionService + MediaController.
    implementation("androidx.media3:media3-session:1.4.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")

    // Monetization SDKs are deliberately DEBUG ONLY. The release APK therefore contains no
    // advertising or billing code at all: there is no application id to get wrong, no demo
    // inventory to ship and no way to reach the fake purchase provider from production.
    // Turning this on for a release is a reviewed change that also supplies real IDs.
    debugImplementation("com.google.android.gms:play-services-ads:24.5.0")
    debugImplementation("com.google.android.ump:user-messaging-platform:4.0.0")
    debugImplementation("com.android.billingclient:billing:9.1.0")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.03"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
