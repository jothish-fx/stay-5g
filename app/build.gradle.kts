plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "fx.stay5g.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "fx.stay5g"
        minSdk = 29
        targetSdk = 37
        versionCode = 4
        versionName = "0.3.1"
    }
    buildFeatures { compose = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Left unsigned. The project's key isn't in this repository, and whoever holds it signs by hand.
        }
    }
    // The app speaks English only, so the libraries' other languages are never seen.
    androidResources.localeFilters += "en"
    // Half the size to download. Android prefers its code uncompressed, for speed, but starting the app took as long
    // either way within what could be measured, and the helper about 50 ms longer.
    packaging.dex.useLegacyPackaging = true
    packaging.resources.excludes += listOf(
        // For debuggers and Kotlin reflection, and the app uses neither.
        "DebugProbesKt.bin", "kotlin/**", "META-INF/*.version",
        // Seven copies of the Apache licence. The app shows its own, from res/raw.
        "META-INF/androidx/**/LICENSE.txt",
    )
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all { it.maxParallelForks = 3 }
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":designsystem"))
    implementation(project(":network"))
    implementation(libs.activity.compose)
    implementation(libs.coroutines.android)
    implementation(libs.datastore)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.nav3.runtime)
    implementation(libs.nav3.ui)
    implementation(libs.compose.tooling.preview)
    debugImplementation(libs.compose.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.turbine)
}
