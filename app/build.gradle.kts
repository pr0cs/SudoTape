import java.time.Duration

plugins {
    alias(libs.plugins.android.application)
    // Kotlin is built into AGP 9, so there is no kotlin-android plugin; this one is the Compose compiler
    alias(libs.plugins.kotlin.compose)
    // @Serializable: project.json is read and written by kotlinx.serialization
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "net.pixelsystems.sudotape2"
    compileSdk = 37

    defaultConfig {
        // Its own id, so it can be installed beside the 2012 app
        applicationId = "net.pixelsystems.sudotape2"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        // A hung unit test fails here, fast, instead of running on. Covers the whole suite.
        unitTests.all { it.timeout.set(Duration.ofSeconds(30)) }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // viewModel { } in a composable: each screen gets its ViewModel, with its dependencies passed by hand
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // LifecycleEventEffect: the editor autosaves when the app goes to the background
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    // Navigation 3: home grid -> a project -> the editor; the back stack is a list of @Serializable keys
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    // Each screen's ViewModel lives as long as its entry on the back stack
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    // project.json, from @Serializable data classes instead of hand-written parsing
    implementation(libs.kotlinx.serialization.json)
    // The default marker style, kept between launches
    implementation(libs.androidx.datastore.preferences)
    // viewModelScope, Dispatchers.IO: decoding and saving off the main thread. Declared, not left to
    // arrive through lifecycle, because the app imports it
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    // Runs ViewModels' coroutines in unit tests, in place of Android's main thread
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
