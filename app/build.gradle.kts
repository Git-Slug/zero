plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jlleitschuh.gradle.ktlint")
}

ktlint {
    version.set("1.8.0")
    android.set(true)
    verbose.set(true)
    outputColorName.set("RED")
}

android {
    namespace = "com.vandam.zero"
    compileSdk = 35

    defaultConfig {
        // Separate id so this fork installs next to the original Zero.
        applicationId = "com.vandam.zero.lens"
        minSdk = 29
        targetSdk = 35
        // CI sets GLIMPSE_BUILD_NUMBER so every build is a higher version (Obtainium needs that).
        val buildNumber = System.getenv("GLIMPSE_BUILD_NUMBER")?.toIntOrNull()
        versionCode = if (buildNumber != null) 100 + buildNumber else 11
        versionName = if (buildNumber != null) "1.2.9-glimpse.$buildNumber" else "1.2.9-glimpse.local"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("boolean", "MONOCHROME_MODE", "false")

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        // Dev key committed on purpose: every build (GitHub or the iMac) is signed the same way,
        // so updates install over each other and lens calibrations survive. Swap for a private
        // release key before any public release.
        create("glimpseDev") {
            storeFile = rootProject.file("signing/glimpse-dev.jks")
            storePassword = "glimpse-dev"
            keyAlias = "glimpse"
            keyPassword = "glimpse-dev"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("glimpseDev")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")

            isDebuggable = false
            isJniDebuggable = false

            ndk {
                debugSymbolLevel = "NONE"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.0")

    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.0")

    implementation("com.google.accompanist:accompanist-permissions:0.36.0")

    implementation("io.coil-kt:coil-compose:2.6.0")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.core:core-splashscreen:1.2.0")
}
