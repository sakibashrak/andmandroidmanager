plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Backend settings come from .env in the project root: the same file and names
// as mdm_frontend's .env. An environment variable with the same name wins, as in
// the frontend's scripts/write-config.mjs. They are baked into BuildConfig, so
// rebuild after changing them.
val dotEnv: Map<String, String> = providers.fileContents(rootProject.layout.projectDirectory.file(".env"))
    .asText.orNull.orEmpty().lines()
    .mapNotNull { Regex("""^\s*(?:export\s+)?([A-Za-z_]\w*)\s*=\s*(.*?)\s*$""").matchEntire(it)?.destructured }
    .associate { (name, value) -> name to value.removeSurrounding("\"").removeSurrounding("'") }

fun backendSetting(name: String): String {
    val value = providers.environmentVariable(name).orNull ?: dotEnv[name].orEmpty()
    if (value.isEmpty()) logger.warn("w: $name is not set in .env; the app won't reach the backend.")
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

android {
    namespace = "com.example.admandroidmanager"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.admandroidmanager"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "API_BASE_URL", backendSetting("VITE_API_BASE_URL"))
        buildConfigField("String", "API_KEY", backendSetting("DEVICE_API_KEY"))
        buildConfigField("String", "API_SECRET", backendSetting("DEVICE_API_SECRET"))
    }

    buildTypes {
        release {
            optimization {
                enable = false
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
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.okhttp.coroutines)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}