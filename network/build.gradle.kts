plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "fx.stay5g.network"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        minSdk = 29
        consumerProguardFiles("consumer-rules.pro")
    }
    buildFeatures { aidl = true }
    testOptions.unitTests.isIncludeAndroidResources = true
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(libs.coroutines.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    testImplementation(libs.conscrypt)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.turbine)
}
