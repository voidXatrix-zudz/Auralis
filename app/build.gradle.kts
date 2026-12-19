import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

// Release signing lives in keystore.properties (gitignored). For a release APK that must install
// over a locally signed debug build, pass -PreleaseWithDebugKey=true.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) keystorePropertiesFile.inputStream().use { load(it) }
}
val hasReleaseKeystore = keystorePropertiesFile.exists()
val releaseWithDebugKey = (project.findProperty("releaseWithDebugKey") as String?)?.toBoolean() ?: false

// Optional Clerk publishable key. Supply it in gradle.properties (CLERK_PUBLISHABLE_KEY=pk_test_…)
// or in local.properties. Clerk publishable keys are safe to ship in the client, but keeping it out
// of the repo (local.properties is gitignored) is the tidier default. When it is blank the app
// builds and runs exactly as before with no sign-in gate.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val clerkPublishableKey: String =
    (project.findProperty("CLERK_PUBLISHABLE_KEY") as String?)
        ?: localProperties.getProperty("CLERK_PUBLISHABLE_KEY")
        ?: ""

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.auralis.app"
    // Clerk (and its okhttp 5 / androidx.browser 1.10 transitive deps) require API 36 to compile
    // against. targetSdk stays at 35 so runtime behaviour is unchanged.
    compileSdk = 36

    defaultConfig {
        applicationId = "com.auralis.app"
        minSdk = 26
        targetSdk = 35
        // Single source of truth for app versioning. Bump BOTH for every release:
        // versionCode must always increase; versionName is what the updater compares.
        versionCode = 4
        versionName = "1.5.1"

        // Blank when no key was supplied; ClerkAuthRepository skips auth in that case.
        buildConfigField("String", "CLERK_PUBLISHABLE_KEY", "\"$clerkPublishableKey\"")
        buildConfigField("String", "SYNC_WORKER_URL", "\"https://auralis-sync-worker.auralis-sync-dp-2026.workers.dev\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The embedded QuickJS engine (YouTube.js provider) ships libquickjs.so per ABI. Keep the
        // three ABIs real devices use; drop x86 (32-bit emulator-only) to trim ~880 KB of APK.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Minification stays off until the Room/Media3/NewPipe keep rules are verified on a device.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The debug key keeps this release installable over debug builds when explicitly requested.
            if (releaseWithDebugKey) {
                signingConfig = signingConfigs.getByName("debug")
            } else if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        // Backports java.nio.file and URLDecoder.decode(String, Charset) to API 26+ so
        // NewPipeExtractor's Utils.decodeUrlUtf8 does not throw NoSuchMethodError on Android 12.
        isCoreLibraryDesugaringEnabled = true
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

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // The exported Room schemas ship with the instrumentation tests so MigrationTestHelper can load
    // the expected schema for each version.
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.documentfile)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.newpipe.extractor)
    implementation(libs.quickjs.kt)
    implementation(libs.clerk.android.api)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.datasource)
    implementation(libs.media3.database)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime.ktx)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    // Instrumentation tests (Room migration validation). Kept as direct coordinates so the shared
    // version catalog stays untouched.
    androidTestImplementation("androidx.room:room-testing:2.7.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
}
