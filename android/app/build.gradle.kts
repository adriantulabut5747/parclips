import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Supabase details come from android/local.properties (never committed) or from CI secrets.
val local = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun cfg(key: String, env: String): String = (local.getProperty(key) ?: System.getenv(env) ?: "").trim()

android {
    namespace = "com.parclips.keyboard"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.parclips.keyboard"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "SUPABASE_URL", "\"${cfg("parclips.supabaseUrl", "PARCLIPS_SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${cfg("parclips.supabaseAnonKey", "PARCLIPS_SUPABASE_ANON_KEY")}\"")
        buildConfigField("String", "WEB_APP_URL", "\"${cfg("parclips.webAppUrl", "PARCLIPS_WEB_APP_URL")}\"")
    }

    buildFeatures { buildConfig = true }

    // A fixed release key keeps updates installing over each other. Without one, the debug key is used,
    // which is different on every CI run, so each new APK would need the old app uninstalled first.
    val keystore = System.getenv("PARCLIPS_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = keystore
            storePassword = System.getenv("PARCLIPS_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("PARCLIPS_KEY_ALIAS")
            keyPassword = System.getenv("PARCLIPS_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core"))
}
