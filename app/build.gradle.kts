plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.gitlab.arturbosch.detekt")
    id("org.jlleitschuh.gradle.ktlint")
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    source.setFrom("src/main/java")
}

ktlint {
    version.set("1.3.1")
}

// Signing: if CI provides a keystore (see README) the release APK is signed with it,
// otherwise it falls back to the debug key so the build still produces an installable APK.
val keystorePath: String? = System.getenv("KEYSTORE_PATH")

android {
    namespace = "app.tus"
    // Compose 1.13 requires API 37.1 or later to compile. targetSdk stays at 35, so runtime behaviour is unchanged.
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 1
            }
    }

    defaultConfig {
        // Kept as the original id on purpose: Tus then installs over an existing CBT Diary and keeps its entries.
        // Change it to e.g. "app.tus" for a brand-new app identity (it will install alongside the old one).
        applicationId = "app.cbtdiary"
        minSdk = 26
        targetSdk = 35
        // CI run number keeps versionCode increasing so new builds install over old ones.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = System.getenv("APP_VERSION_NAME") ?: "1.0.0"
        // libtuscore.so (the C# core) is built for 64-bit ARM only; see core/build-native.sh.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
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
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.core:core-ktx:1.19.1")
}

// The C# core is built outside Gradle (core/build-native.sh). Fail early with a clear message if it is missing.
val nativeCoreLib = layout.projectDirectory.file("src/main/jniLibs/arm64-v8a/libtuscore.so")
val verifyNativeCore by tasks.registering {
    val lib = nativeCoreLib
    doLast {
        check(lib.asFile.exists()) { "libtuscore.so is missing - run core/build-native.sh first" }
    }
}
tasks.named("preBuild") { dependsOn(verifyNativeCore) }
