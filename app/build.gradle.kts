import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Release signing: read from keystore.properties (git-ignored, never in the zip).
// If the file is missing, assembleRelease still works and produces an UNSIGNED APK.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "app.owed"
    compileSdk = 35

    defaultConfig {
        // Permanent public ID (F-Droid). Never change it after the first release.
        // Code still lives in the app.owed package: that name is internal only.
        applicationId = "io.github.plethon1.kerma"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "2.6.0"
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                // The password can stay out of every file: make-apk.sh asks for it and passes it in KERMA_KEY_PASSWORD.
                storePassword = keystoreProps.getProperty("storePassword") ?: System.getenv("KERMA_KEY_PASSWORD")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword") ?: System.getenv("KERMA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        // Test builds install next to the real app as "Kerma Dev", with their own data
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
            manifestPlaceholders["appLabel"] = "Kerma Dev"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // Only for trying a release build on your own phone: gradle assembleRelease -PtestSigning
            if (project.hasProperty("testSigning")) signingConfig = signingConfigs.getByName("debug")
            // Reproducible builds: no git commit info baked into the APK
            vcsInfo.include = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }

    // F-Droid: no Google dependency-info blob in the APK
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        // Fail the build if a string is missing from the Greek translation
        error += "MissingTranslation"
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Optional fingerprint unlock
    implementation("androidx.biometric:biometric:1.1.0")

    testImplementation("junit:junit:4.13.2")
}
