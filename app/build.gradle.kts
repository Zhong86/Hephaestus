import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing: CI passes the key through environment variables (from GitHub secrets);
// locally it is read from a properties file kept outside the repo. Without either,
// release builds are left unsigned.
val releaseSigning: Properties? =
    System.getenv("RELEASE_KEYSTORE_FILE")?.let { file ->
        Properties().apply {
            setProperty("storeFile", file)
            setProperty("storePassword", System.getenv("RELEASE_STORE_PASSWORD"))
            setProperty("keyAlias", System.getenv("RELEASE_KEY_ALIAS"))
            setProperty("keyPassword", System.getenv("RELEASE_KEY_PASSWORD"))
        }
    } ?: File(System.getProperty("user.home"), ".android/hephaestus-release/keystore.properties")
        .takeIf { it.exists() }
        ?.let { file -> Properties().apply { file.inputStream().use { load(it) } } }

// Release versions come from the git tag (vMAJOR.MINOR.PATCH) in CI.
val appVersionName: String = System.getenv("VERSION_NAME") ?: "0.5.0"
val appVersionCode: Int = appVersionName.split('.').map { it.toInt() }
    .let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }

android {
    namespace = "com.hephaestus.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.hephaestus.app"
        minSdk = 24
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        releaseSigning?.let { props ->
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            // Separate app ID so a debug build and the released app can be installed side by side.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.container)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
