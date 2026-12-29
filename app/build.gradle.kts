plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Load local root `.env` for local builds; process environment variables (CI/GitHub Secrets)
// always take precedence over `.env`.
val dotenv: Map<String, String> = run {
    val f = rootProject.file(".env")
    if (!f.exists()) {
        emptyMap()
    } else {
        f.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
            .associate { line ->
                val idx = line.indexOf('=')
                line.substring(0, idx).trim() to line.substring(idx + 1).trim().trim('"', '\'')
            }
    }
}

fun env(key: String, default: String = ""): String =
    System.getenv(key)?.takeIf { it.isNotBlank() } ?: dotenv[key] ?: default

fun buildConfigString(value: String): String =
    "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

android {
    namespace = "com.lumen.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lumen.tv"
        minSdk = 24
        targetSdk = 35
        val computedVersionCode = env("VERSION_CODE").toIntOrNull()
            ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
            ?: 1
        versionCode = computedVersionCode
        versionName = env("VERSION_NAME").ifBlank { "0.1.$computedVersionCode" }

        buildConfigField("String", "TMDB_API_KEY", buildConfigString(env("TMDB_API_KEY")))
        buildConfigField("String", "TMDB_PROXY_URL", buildConfigString(env("TMDB_PROXY_URL")))
        buildConfigField("String", "LIBRARY_BASE_URL", buildConfigString(env("LIBRARY_BASE_URL")))
        buildConfigField("String", "STREAM_PROXY_URL", buildConfigString(env("STREAM_PROXY_URL")))
        buildConfigField("String", "UPDATE_APK_URL", buildConfigString(env("UPDATE_APK_URL")))
    }

    signingConfigs {
        create("release") {
            val keystorePath = env("KEYSTORE_FILE", "lumen-release.jks")
            val keystoreFile = file(keystorePath)
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = env("KEYSTORE_PASSWORD")
                keyAlias = env("KEY_ALIAS")
                keyPassword = env("KEY_PASSWORD")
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
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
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
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.tv:tv-material:1.0.0")

    // Networking + JSON (TMDB & Modal Library)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Fast cached poster & backdrop loading
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Native Android TV playback (Media3 ExoPlayer + OkHttp range streaming)
    val media3Version = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
}
