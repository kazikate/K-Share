plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val kshareKeystore = rootProject.file("kshare.jks")
fun envOr(name: String, fallback: String): String = System.getenv(name)?.takeIf { it.isNotEmpty() } ?: fallback
val kshareStorePassword = System.getenv("KSHARE_KEYSTORE_PASSWORD").orEmpty()
val kshareKeyAlias = System.getenv("KSHARE_KEY_ALIAS").orEmpty()
val kshareKeyPassword = System.getenv("KSHARE_KEY_PASSWORD")?.takeIf { it.isNotEmpty() } ?: kshareStorePassword
val hasReleaseSigning = kshareKeystore.exists() && kshareStorePassword.isNotEmpty() && kshareKeyAlias.isNotEmpty()

android {
    namespace = "com.kshare.wear"
    compileSdk = 37
    defaultConfig {
        // Wearable Data Layer'ın telefonla konuşabilmesi için telefonla aynı paket adı
        applicationId = "com.kshare.app"
        minSdk = 30
        targetSdk = 36
        versionCode = envOr("KSHARE_VERSION_CODE", "10").toInt()
        versionName = envOr("KSHARE_VERSION_NAME", "1.0.0")
        missingDimensionStrategy("distribution", "gms")
    }
    buildFeatures { compose = true }
    lint { checkReleaseBuilds = false }

    signingConfigs {
        if (hasReleaseSigning) {
            create("kshare") {
                storeFile = kshareKeystore
                storePassword = kshareStorePassword
                keyAlias = kshareKeyAlias
                keyPassword = kshareKeyPassword
            }
        }
    }
    buildTypes {
        getByName("debug") {
            isDebuggable = true
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("kshare")
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("kshare")
        }
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material.icons.core)
    implementation(libs.androidx.wear) // ambient (AOD) desteği: AmbientLifecycleObserver
    implementation(libs.androidx.wear.ongoing) // Ongoing Activity desteği
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.graphics.shapes)
    implementation(libs.compose.animation)
    implementation("com.google.android.gms:play-services-wearable:18.2.0")
}
