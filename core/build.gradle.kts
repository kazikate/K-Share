plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.kshare.core"
    compileSdk = 37
    defaultConfig { minSdk = 29 }

    flavorDimensions += "distribution"
    productFlavors {
        create("gms") { dimension = "distribution" }
        create("foss") { dimension = "distribution" }
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(libs.androidx.core.ktx)
    api(libs.androidx.core.splashscreen)
    "gmsApi"(libs.play.services.nearby)
    api(libs.androidx.lifecycle.viewmodel)
    api(libs.kotlinx.coroutines.android)
    api(libs.zxing.core)
    testImplementation("junit:junit:4.13.2")
}
