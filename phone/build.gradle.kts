plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Sabit imza anahtarı varsa kullanılır (güncellemeler üzerine kurulsun diye), yoksa normal debug imzası
val kshareKeystore = rootProject.file("kshare.jks")

android {
    namespace = "com.kshare.phone"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.kshare.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 4
        versionName = "0.3.1"
    }
    buildFeatures { compose = true }

    signingConfigs {
        if (kshareKeystore.exists()) {
            create("kshare") {
                storeFile = kshareKeystore
                storePassword = "kshare123"
                keyAlias = "kshare"
                keyPassword = "kshare123"
            }
        }
    }
    buildTypes {
        getByName("debug") {
            // Hata ayıklama yükünü kapatır; release'e geçmeden biraz hızlandırır
            isDebuggable = false
            if (kshareKeystore.exists()) signingConfig = signingConfigs.getByName("kshare")
        }
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.core.ktx)
}
