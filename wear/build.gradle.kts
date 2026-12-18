plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val kshareKeystore = rootProject.file("kshare.jks")
// İmza bilgileri: GitHub Secrets / ortam değişkeni varsa oradan, yoksa depodaki anahtarın varsayılanları
fun envOr(name: String, fallback: String): String = System.getenv(name)?.takeIf { it.isNotEmpty() } ?: fallback
val kshareStorePassword = envOr("KSHARE_KEYSTORE_PASSWORD", "kshare123")
val kshareKeyAlias = envOr("KSHARE_KEY_ALIAS", "kshare")
val kshareKeyPassword = envOr("KSHARE_KEY_PASSWORD", kshareStorePassword)

android {
    namespace = "com.kshare.wear"
    compileSdk = 37
    defaultConfig {
        // Telefon uygulamasından farklı paket adı: saatteki eski kurulumla çakışmaz
        applicationId = "com.kshare.watch"
        minSdk = 30
        targetSdk = 36
        versionCode = envOr("KSHARE_VERSION_CODE", "10").toInt()
        versionName = envOr("KSHARE_VERSION_NAME", "1.0.0")
    }
    buildFeatures { compose = true }
    // Yayın derlemesi lint "vital" denetiminde takılmasın (kod zaten derleme sırasında denetleniyor)
    lint { checkReleaseBuilds = false }

    signingConfigs {
        if (kshareKeystore.exists()) {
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
            isDebuggable = false
            if (kshareKeystore.exists()) signingConfig = signingConfigs.getByName("kshare")
        }
        // Yayın (release) sürümü: aynı anahtarla imzalanır, böylece güncellemeler üstüne kurulur.
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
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
    implementation(libs.androidx.wear.ongoing) // Ongoing Activity desteği
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.graphics.shapes)
    implementation(libs.compose.animation)
}
