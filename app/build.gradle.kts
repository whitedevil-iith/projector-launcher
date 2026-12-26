import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val appVersion = property("appVersion") as String
val signingFile = rootProject.file("signing/signing.properties")

android {
    namespace = "dev.glasshome"
    compileSdk = 34
    defaultConfig {
        applicationId = "dev.glasshome"
        minSdk = 30
        // The projector runs Android 11. WebView's dark mode switch is ignored for targets above 32.
        targetSdk = 30
        versionCode = appVersion.split(".").map(String::toInt).let { (major, minor, patch) -> major * 10000 + minor * 100 + patch }
        versionName = appVersion
        buildConfigField("String", "UPDATE_REPO", "\"${property("updateRepo")}\"")
    }
    buildFeatures { buildConfig = true }
    // The key stays on the developer's computer. Without it, builds use the local debug key.
    signingConfigs {
        if (signingFile.exists()) create("release") {
            val secret = Properties().apply { signingFile.inputStream().use(::load) }.getProperty("password")
            storeFile = rootProject.file("signing/release.jks"); storePassword = secret; keyAlias = "glasshome"; keyPassword = secret
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    dependenciesInfo { includeInApk = false }
    lint { disable += setOf("ExpiredTargetSdkVersion", "QueryAllPackagesPermission") }
}

// No runtime libraries on purpose: no analytics, small APK, little memory.
dependencies { testImplementation("junit:junit:4.13.2") }
