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
        versionCode = 29
        versionName = "4.2.0"
        val playKey = providers.gradleProperty("SK_PLAY_PUBLIC_KEY").orNull.orEmpty().trim()
        require(playKey.matches(Regex("[A-Za-z0-9+/=]*")))
        buildConfigField("String", "PLAY_PUBLIC_KEY", "\"" + playKey + "\"")
    }

    buildTypes {
        // The development build must be installable next to the published app, so it uses
        // its own application id. 3.5.1 (com.skplayer.app) stays untouched on the device.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
        }

        // Isolated test build id for the 4.2 integrated player: installable next to both the
        // published app (com.skplayer.app) and the 4.1 dev build (com.skplayer.app.debug).
        create("preview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            matchingFallbacks += listOf("debug")
        }

        release {
            // Owner-approved Phase 2 fix: R8 code + resource shrinking, verified by
            // assembleRelease, mapping/seed inspection and an installed release smoke test.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
        // Debug-only test bridge in the 4.2 player checks BuildConfig.DEBUG.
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
    implementation("com.android.billingclient:billing:8.3.0")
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

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.03"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Optional host-side renders. Normal builds and JVM tests do not download Robolectric.
if (providers.gradleProperty("renderQa").isPresent) {
    android.sourceSets.getByName("test").java.srcDir(rootProject.file("tools/render"))
    android.testOptions.unitTests.isIncludeAndroidResources = true
    dependencies { testImplementation("org.robolectric:robolectric:4.14.1") }
    tasks.withType<Test>().configureEach {
        maxHeapSize = "1536m"
        listOf("https.proxyHost", "https.proxyPort", "javax.net.ssl.trustStore", "robolectric.dependency.repo.url").forEach { name ->
            System.getProperty(name)?.let { systemProperty(name, it) }
        }
    }
}
