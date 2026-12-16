plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val kshareKeystore = rootProject.file("kshare.jks")

android {
    namespace = "com.kshare.wear"
    compileSdk = 37
    defaultConfig {
        // Telefon uygulamasından farklı paket adı: saatteki eski kurulumla çakışmaz
        applicationId = "com.kshare.watch"
        minSdk = 30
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
    implementation(libs.compose.material.icons.core)
    implementation(libs.androidx.wear) // ambient (AOD) desteği: AmbientLifecycleObserver
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.graphics.shapes)
    implementation(libs.compose.animation)
}
