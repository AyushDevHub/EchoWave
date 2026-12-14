import java.util.Properties
import java.io.StringReader
import java.nio.charset.StandardCharsets

val releaseSigningPropertiesFile = file("${System.getProperty("user.home")}/.android/echowave-release.properties")
val releaseSigningProperties = Properties().apply {
    if (releaseSigningPropertiesFile.isFile) {
        releaseSigningPropertiesFile.inputStream().use(::load)
    }
}
val expectedReleaseStoreFile = file("${System.getProperty("user.home")}/.android/echowave-release.jks").canonicalFile
val releaseStorePath = releaseSigningProperties.getProperty("storeFile")?.takeIf(String::isNotBlank)
val releaseStoreFile = releaseStorePath?.let { file(it).canonicalFile }
val releaseSigningValues = listOf("storePassword", "keyPassword")
val releaseSigningConfigured = releaseSigningPropertiesFile.isFile &&
    releaseStoreFile == expectedReleaseStoreFile &&
    releaseStoreFile?.isFile == true &&
    releaseSigningProperties.getProperty("keyAlias") == "echowave" &&
    releaseSigningValues.all { !releaseSigningProperties.getProperty(it).isNullOrBlank() }

val apiPropertiesFile = file("${System.getProperty("user.home")}/.android/echowave-api.properties")
val apiProperties = Properties().apply {
    if (apiPropertiesFile.isFile) {
        val bytes = apiPropertiesFile.readBytes()
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val stripped = if (bytes.size >= 2 && b0 == 0xFF && b1 == 0xFE) {
            bytes.copyOfRange(2, bytes.size)
        } else if (bytes.size >= 2 && b0 == 0xFE && b1 == 0xFF) {
            bytes.copyOfRange(2, bytes.size)
        } else bytes
        val text = String(stripped, StandardCharsets.UTF_16LE)
        val reader = StringReader(text)
        this@apply.load(reader)
    }
}

val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
    group = "verification"
    description = "Checks that the external EchoWave release signing configuration is ready."
    doLast {
        if (!releaseSigningConfigured) {
            throw GradleException(
                "Release signing is not configured. Create ${releaseSigningPropertiesFile.absolutePath} " +
                    "with storeFile, storePassword, keyAlias, and keyPassword, and ensure the keystore exists.",
            )
        }
    }
}

tasks.configureEach {
    if (name in setOf("preReleaseBuild", "assembleRelease", "bundleRelease", "packageRelease")) {
        dependsOn(verifyReleaseSigning)
        mustRunAfter(verifyReleaseSigning)
    }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.howdy.echowave"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.howdy.echowave"
        // Donor parity (Echo-Music minSdk 26): java.util.Base64 in JsCodec needs API 26+.
        minSdk = 26
        targetSdk = 37
        versionCode = 8
        versionName = "1.0.7"
        buildConfigField("String", "GITHUB_REPO_OWNER", "\"AyushDevHub\"")
        buildConfigField("String", "GITHUB_REPO_NAME", "\"EchoWave\"")
        buildConfigField("String", "INNERTUBE_API_KEY", "\"${apiProperties.getProperty("INNERTUBE_API_KEY", "")}\"")
        buildConfigField("String", "GOOGLE_API_KEY", "\"${apiProperties.getProperty("GOOGLE_API_KEY", "")}\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseSigningProperties.getProperty("storePassword")
                keyAlias = releaseSigningProperties.getProperty("keyAlias")
                keyPassword = releaseSigningProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // Resolver/probe unit tests exercise code that calls android.util.Log;
        // return defaults instead of throwing "not mocked".
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation("androidx.compose.material:material-icons-extended")

    // Navigation (no Hilt nav — manual ViewModel wiring for AGP 9 compat)
    implementation(libs.androidx.navigation.compose)

    // Playback (Media3) — heart of EchoWave, UI never touches ExoPlayer directly
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.common)

    // Local persistence
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    // Network + images
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)

    // innertubex v0.7.0 REVERTED 2026-10-06: artifact ships kotlin-stdlib
    // 2.4.10 (metadata 2.4.0) which our Kotlin 2.2.0 compiler cannot read.
    // Revisit on a dedicated Kotlin-2.4 upgrade track. None of its APIs are
    // called yet, so nothing else changes.
    // implementation(libs.innertubex)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
