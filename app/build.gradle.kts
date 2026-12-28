// SPDX-License-Identifier: AGPL-3.0-or-later
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "org.eduwisp.famiglia"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "org.eduwisp.famiglia"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.2.0"
    }

    buildTypes {
        debug {
            // Solo per provare con un server locale sull'emulatore (http://10.0.2.2:8000).
            manifestPlaceholders["reteConfig"] = "@xml/network_security_config_debug"
        }
        release {
            manifestPlaceholders["reteConfig"] = "@xml/network_security_config"
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

    lint {
        abortOnError = true
        warningsAsErrors = false
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.unifiedpush.connector)
    // Sblocco con impronta o PIN del telefono per il controllo familiare (ADR-0025).
    implementation(libs.androidx.biometric)
    implementation(libs.zxing.core)
    implementation(libs.compose.material.icons)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
