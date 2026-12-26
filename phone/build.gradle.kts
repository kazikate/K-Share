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
    namespace = "com.kshare.phone"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.kshare.app"
        minSdk = 29
        targetSdk = 36
        versionCode = envOr("KSHARE_VERSION_CODE", "10").toInt()
        versionName = envOr("KSHARE_VERSION_NAME", "1.0.0")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint { checkReleaseBuilds = false }

    flavorDimensions += "distribution"
    productFlavors {
        create("gms") {
            dimension = "distribution"
            buildConfigField("boolean", "IS_FOSS", "false")
        }
        create("foss") {
    dimension = "distribution"
    applicationIdSuffix = ".foss"
    buildConfigField("boolean", "IS_FOSS", "true")
}
    }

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
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.haze)
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    "gmsImplementation"("com.google.android.gms:play-services-wearable:18.2.0")
    testImplementation("junit:junit:4.13.2")
}
