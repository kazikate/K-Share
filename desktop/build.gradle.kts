import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(compose.ui)
    implementation(compose.foundation)
    implementation(libs.graphics.shapes)
}

compose.desktop {
    application {
        mainClass = "com.kshare.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Dmg)
            packageName = "K-Share"
            packageVersion = "1.0.0"
            description = "Fast, encrypted local file sharing across Phone, Watch, TV and PC"
            vendor = "kazikate"

            modules(
                "java.desktop",
                "java.logging",
                "jdk.crypto.ec",
                "jdk.localedata",
                "jdk.unsupported",
            )

            windows {
                menuGroup = "K-Share"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "9B4E3E14-8A12-4F55-9F21-7A6B2D8C4E10"
            }
        }
    }
}

tasks.register<JavaExec>("captureScreenshots") {
    group = "verification"
    description = "Renders all K-Share Desktop screens to PNG files."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.kshare.desktop.ScreenshotRunnerKt")
    args = listOf(layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
    jvmArgs("-Dskiko.renderApi=SOFTWARE")
}
