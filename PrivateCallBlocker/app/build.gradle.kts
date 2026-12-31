// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signing = Properties().apply {
    val f = rootProject.file("keys/signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val appName = providers.gradleProperty("app.name").get()
val appId = providers.gradleProperty("app.id").get()

// The app must only ever be signed with its own key, or phones would refuse the next update. Any other key stops the build.
val official = "9BC4354E13EA07DF4323A65071677EEB5D2148E9C6A4239DEBC3E30C33E32749"
if (signing.isNotEmpty()) {
    val store = KeyStore.getInstance(rootProject.file(signing.getProperty("storeFile")), signing.getProperty("storePassword").toCharArray())
    val found = MessageDigest.getInstance("SHA-256").digest(store.getCertificate(signing.getProperty("keyAlias")).encoded).joinToString("") { "%02X".format(it) }
    check(found == official) { "This isn't the app's own key." }
}

android {
    namespace = "uk.jj.blocker"
    compileSdk = 36

    defaultConfig {
        applicationId = appId
        minSdk = 29
        targetSdk = 35
        versionCode = 4
        versionName = "1.0.1"
        resValue("string", "app_name", appName)
        resourceConfigurations += listOf("en", "de", "es", "fr", "in", "it", "pt-rBR", "ru", "tr", "hi", "b+zh+Hans")
    }

    signingConfigs {
        create("release") {
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = false
            enableV4Signing = false
            if (signing.isNotEmpty()) {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signing.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true; resValues = true }

    packaging {
        resources { excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version", "/kotlin/**", "DebugProbesKt.bin") }
    }
    dependenciesInfo { includeInApk = false; includeInBundle = false }

    bundle { language { enableSplit = false } } // every language is always there to pick
    // The number is drawn by itself, larger, above its words, so those words leave it out.
    lint { disable += "ImpliedQuantity" }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
                it.systemProperty("robolectric.dependency.repo.id", "gcs")
                it.systemProperty("shots.dir", rootProject.file("build/shots").absolutePath); listOf("langs", "looks", "pictures").forEach { k -> (project.findProperty(k) as String?)?.let { v -> it.systemProperty(k, v) } }
                it.maxHeapSize = "3g"; it.setForkEvery(1) // a fresh start for each test class, so one can't upset the next
                if (!it.name.contains("Debug")) it.exclude("**/ShotsTest*", "**/LangTest*")
            }
        }
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Reads, formats and places phone numbers entirely on the phone.
    implementation("com.googlecode.libphonenumber:libphonenumber:9.0.46")
    implementation("com.googlecode.libphonenumber:geocoder:3.46")

    testImplementation("junit:junit:4.13.2")
    testImplementation(bom)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.6.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
