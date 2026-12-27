import org.gradle.jvm.tasks.Jar
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(17)
}

val desktopTarget = providers.gradleProperty("desktopTarget").orNull

dependencies {
    implementation(
        when (desktopTarget) {
            "linux-arm64" -> compose.desktop.linux_arm64
            else -> compose.desktop.currentOs
        },
    )
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(compose.ui)
    implementation(compose.foundation)
    implementation(libs.graphics.shapes)
    implementation("com.google.zxing:core:3.5.3")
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
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "9B4E3E14-8A12-4F55-9F21-7A6B2D8C4E10"
            }
        }
    }
}

tasks.register<Jar>("packageArm64Jar") {
    group = "distribution"
    archiveFileName.set("K-Share-Linux-ARM64.jar")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest { attributes["Main-Class"] = "com.kshare.desktop.MainKt" }
    from(sourceSets["main"].output)
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get()
            .filter { it.name.endsWith(".jar") }
            .map { zipTree(it) }
    })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
}

tasks.register<JavaExec>("captureScreenshots") {
    group = "verification"
    description = "Renders all K-Share Desktop screens to PNG files."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.kshare.desktop.ScreenshotRunnerKt")
    args = listOf(layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
    jvmArgs("-Dskiko.renderApi=SOFTWARE")
}
