import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// The release key is supplied by GitHub Actions from repository secrets.
// It is never committed. Without it, the release APK is built unsigned (compile check only).
val keystorePath: String? = System.getenv("EXERCITIUM_KEYSTORE_PATH")
val keystorePassword: String? = System.getenv("EXERCITIUM_KEYSTORE_PASSWORD")

android {
    namespace = "com.stoicstrides.exercitium"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.stoicstrides.exercitium"
        minSdk = 31
        targetSdk = 36
        versionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (project.findProperty("versionName") as String?) ?: "0.1.0-dev"

        // Both phones are 64-bit ARM. Leaving out other processor types keeps the APK small
        // (the bundled text-recognition model ships native code for each type).
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storeType = "pkcs12"
                storePassword = keystorePassword
                keyAlias = "exercitium"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (keystorePath != null) signingConfigs.getByName("release") else null
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    // No Google dependency metadata blob inside the APK.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    // Migration tests read the exported schemas. Debug only, so they never ship in the release APK;
    // unit tests run against the debug variant (same code, no shrinking).
    sourceSets {
        getByName("debug").assets.srcDir("$projectDir/schemas")
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// Exported schemas are committed (CI commits new ones) so every future migration can be tested.
room {
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    // On-device text recognition with the model bundled in the APK (nothing downloads at runtime).
    implementation(libs.mlkit.text.recognition)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.room.testing)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Print the full reason when a test fails, so CI logs show what went wrong.
tasks.withType<Test>().configureEach {
    // -Pscreens=<folder> makes the walk-through test save a picture of every step.
    (project.findProperty("screens") as String?)?.let { systemProperty("screens", it) }
    systemProperty("robolectric.pixelCopyRenderMode", "hardware")
    maxHeapSize = "3g"
    testLogging {
        events("failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
    // The walk-through test's note of where it got stuck, if it ever does.
    addTestOutputListener { _, event -> if ("WATCHDOG" in event.message) logger.error(event.message.trimEnd()) }
}
