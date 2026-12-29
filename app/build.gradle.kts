plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.slate"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.slate"
        minSdk = 29
        targetSdk = 34
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.4.0"

        // shortcut: arm64-v8a only to keep APK small, add armeabi-v7a/x86_64 if targeting 32-bit devices or emulators
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    // shortcut: public dev-only keystore committed in repo, move to GitHub Secrets before public release
    val devKeystore = file("debug.keystore")
    signingConfigs {
        if (devKeystore.exists()) {
            create("devPublic") {
                storeFile = devKeystore
                storePassword = "slate-debug"
                keyAlias = "slate-debug"
                keyPassword = "slate-debug"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (devKeystore.exists()) {
                signingConfig = signingConfigs.getByName("devPublic")
            }
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")

    implementation(platform("io.github.rosemoe:editor-bom:0.24.4"))
    implementation("io.github.rosemoe:editor")

    testImplementation("junit:junit:4.13.2")
}
