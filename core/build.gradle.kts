plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.kshare.core"
    compileSdk = 37
    defaultConfig { minSdk = 29 }

    sourceSets {
        getByName("main") {
            assets.srcDir(rootProject.file("web"))
        }
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(libs.androidx.core.ktx)
    api(libs.androidx.core.splashscreen)
    api(libs.play.services.nearby)
    api(libs.androidx.lifecycle.viewmodel)
    api(libs.kotlinx.coroutines.android)
    api(libs.zxing.core)
    implementation(libs.okhttp)
    implementation(libs.stream.webrtc)
}
