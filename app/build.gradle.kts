import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Build config for the single app module. Versions/aliases resolve from gradle/libs.versions.toml.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)        // Compose compiler plugin (Kotlin 2.0+ first-party)
    alias(libs.plugins.kotlin.serialization)  // @Serializable for the phonebook JSON parser
    alias(libs.plugins.ksp)                    // annotation processing for Room (号码库 DAO/db)
}

android {
    namespace = "com.offcalls"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.offcalls"
        minSdk = 29        // Android 10, per PRD §6.3
        targetSdk = 35     // Android 14+, per PRD §6.3
        versionCode = 1
        versionName = "1.0.0"
        // androidTest: real Room / SQLite / SharedPreferences on a device (`connectedDebugAndroidTest`)
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true     // R8 (安卓开发规范 §10)
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true   // OffLog reads BuildConfig.DEBUG to pick the default log level (§6.5.1)
    }

    testOptions {
        unitTests {
            // Pure-logic classes (PhoneNormalizer, SearchEngine, CallMatcher, …) log through
            // OffLog, which wraps android.util.Log. In JVM unit tests the android.jar
            // stub would throw "not mocked"; returning defaults lets those paths run.
            isReturnDefaultValues = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.nav.compose)

    // Phone-number normalization (PRD §5.2.1, region=CN)
    implementation(libs.libphonenumber)
    implementation(libs.kotlinx.coroutines.core)
    // Phonebook JSON parse (PRD §7)
    implementation(libs.kotlinx.serialization.json)
    // Room — the 号码库, the app's only phonebook storage (PRD §5.8)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.ui.tooling.preview)

    // Unit tests (JVM). Coroutine code is tested via runBlocking (core); pure logic via plain JUnit.
    testImplementation(libs.junit)
    // Instrumented tests (device / AVD): what the JVM fakes can't show — SQLite snapshots under
    // concurrent writes, SharedPreferences durability, AppData's write lock. Test APK only.
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
