import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

fun loadEnvFile(file: File): Map<String, String> {
    if (!file.isFile) return emptyMap()
    val result = mutableMapOf<String, String>()
    file.forEachLine { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return@forEachLine
        val idx = line.indexOf('=')
        if (idx <= 0) return@forEachLine
        val key = line.substring(0, idx).trim()
        var value = line.substring(idx + 1).trim()
        if (value.length >= 2 &&
            ((value.startsWith('"') && value.endsWith('"')) ||
                (value.startsWith('\'') && value.endsWith('\'')))
        ) {
            value = value.substring(1, value.length - 1)
        }
        result[key] = value
    }
    return result
}

val localEnv: Map<String, String> by lazy {
    loadEnvFile(rootProject.file(".env")) + loadEnvFile(rootProject.file(".env.local"))
}

val keystoreProps: Properties by lazy {
    Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.isFile) {
            file.inputStream().use { load(it) }
        }
    }
}

fun resolveConfigValue(key: String): String {
    val fromEnv = System.getenv(key)?.trim()
    if (!fromEnv.isNullOrEmpty()) return fromEnv
    val fromProp = providers.gradleProperty(key).orNull?.trim()
    if (!fromProp.isNullOrEmpty()) return fromProp
    return localEnv[key]?.trim().orEmpty()
}

fun resolveSigningValue(key: String): String? {
    val fromEnv = System.getenv(key)?.trim()
    if (!fromEnv.isNullOrEmpty()) return fromEnv
    val fromProp = providers.gradleProperty(key).orNull?.trim()
    if (!fromProp.isNullOrEmpty()) return fromProp
    return keystoreProps.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }
}

fun escapeForBuildConfig(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

val ratesApiUrl = resolveConfigValue("EXCHANGE_RATES_API_URL")
if (ratesApiUrl.isEmpty() || !ratesApiUrl.startsWith("https://")) {
    throw GradleException(
        "EXCHANGE_RATES_API_URL must be set to a valid https:// URL via env, Gradle property, or apps/android/.env",
    )
}

val ratesFallbackApiUrl = resolveConfigValue("EXCHANGE_RATES_FALLBACK_API_URL")
if (ratesFallbackApiUrl.isNotEmpty() && !ratesFallbackApiUrl.startsWith("https://")) {
    throw GradleException("EXCHANGE_RATES_FALLBACK_API_URL must start with https:// when set")
}

val appVersionName = providers.gradleProperty("versionName").orNull?.takeIf { it.isNotBlank() } ?: "0.1.0"
val appVersionCode = providers.gradleProperty("versionCode").orNull?.toIntOrNull() ?: 1

android {
    namespace = "app.skolko"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "app.skolko"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField("String", "RATES_API_URL", "\"${escapeForBuildConfig(ratesApiUrl)}\"")
        buildConfigField("String", "RATES_FALLBACK_API_URL", "\"${escapeForBuildConfig(ratesFallbackApiUrl)}\"")
    }

    val keystorePath = resolveSigningValue("ANDROID_KEYSTORE_PATH")
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = rootProject.file(keystorePath)
                storePassword = resolveSigningValue("ANDROID_KEYSTORE_PASSWORD")
                    ?: throw GradleException("ANDROID_KEYSTORE_PASSWORD is required when ANDROID_KEYSTORE_PATH is set")
                keyAlias = resolveSigningValue("ANDROID_KEY_ALIAS")
                    ?: throw GradleException("ANDROID_KEY_ALIAS is required when ANDROID_KEYSTORE_PATH is set")
                keyPassword = resolveSigningValue("ANDROID_KEY_PASSWORD")
                    ?: throw GradleException("ANDROID_KEY_PASSWORD is required when ANDROID_KEYSTORE_PATH is set")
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
            if (keystorePath != null) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    dependenciesInfo {
        // Exclude Google-encrypted dependency metadata blob for F-Droid / IzzyOnDroid / reproducible FOSS builds.
        includeInApk = false
        includeInBundle = false
    }
}

baselineProfile {
    automaticGenerationDuringBuild = false
    dexLayoutOptimization = true
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.reorderable)
    baselineProfile(project(":baselineprofile"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
