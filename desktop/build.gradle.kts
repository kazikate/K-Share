import java.awt.BasicStroke
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.Arc2D
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.FileSystems
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.gradle.jvm.tasks.Jar
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask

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

val installerAssetsDir = layout.buildDirectory.dir("installer-assets")
val jpackageResDir = layout.buildDirectory.dir("installer-assets/jpackage-res")
val generatedIconFile = layout.buildDirectory.file("installer-assets/kshare.ico")

fun drawKShareBadge(g: Graphics2D, cx: Double, cy: Double, radius: Double, customLogo: BufferedImage?) {
    if (customLogo != null) {
        val size = (radius * 2.0).toInt().coerceAtLeast(1)
        val x = (cx - radius).toInt()
        val y = (cy - radius).toInt()
        g.drawImage(customLogo, x, y, size, size, null)
        return
    }

    val cookie = Path2D.Double()
    val steps = 180
    for (i in 0..steps) {
        val theta = (2.0 * PI * i) / steps
        val r = radius * (0.91 + 0.09 * cos(9.0 * theta))
        val px = cx + r * cos(theta)
        val py = cy + r * sin(theta)
        if (i == 0) cookie.moveTo(px, py) else cookie.lineTo(px, py)
    }
    cookie.closePath()
    g.color = Color(0x4F, 0x37, 0x8B)
    g.fill(cookie)

    val inset = radius * 0.46
    val strokeW = (radius * 0.19).toFloat().coerceAtLeast(1.5f)
    g.color = Color(0xEA, 0xDD, 0xFF)
    g.stroke = BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
    val arcX = cx - radius + inset
    val arcY = cy - radius + inset
    val arcD = (radius - inset) * 2.0
    g.draw(Arc2D.Double(arcX, arcY, arcD, arcD, 60.0, 100.0, Arc2D.OPEN))
    g.draw(Arc2D.Double(arcX, arcY, arcD, arcD, 240.0, 100.0, Arc2D.OPEN))

    val dotR = radius * 0.16
    g.fill(Ellipse2D.Double(cx - dotR, cy - dotR, dotR * 2.0, dotR * 2.0))
}

fun writeWindowsIco(outFile: File, customLogo: BufferedImage?) {
    val sizes = listOf(16, 32, 48, 64, 256)
    val dibs = sizes.map { s ->
        val img = BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        drawKShareBadge(g, s / 2.0, s / 2.0, s * 0.47, customLogo)
        g.dispose()

        val xorSize = s * s * 4
        val andRowBytes = ((s + 31) / 32) * 4
        val andSize = andRowBytes * s
        val buf = ByteBuffer.allocate(40 + xorSize + andSize).order(ByteOrder.LITTLE_ENDIAN)

        buf.putInt(40)
        buf.putInt(s)
        buf.putInt(s * 2)
        buf.putShort(1)
        buf.putShort(32)
        buf.putInt(0)
        buf.putInt(xorSize + andSize)
        buf.putInt(0)
        buf.putInt(0)
        buf.putInt(0)
        buf.putInt(0)

        for (y in (s - 1) downTo 0) {
            for (x in 0 until s) {
                val argb = img.getRGB(x, y)
                buf.put((argb and 0xFF).toByte())
                buf.put(((argb ushr 8) and 0xFF).toByte())
                buf.put(((argb ushr 16) and 0xFF).toByte())
                buf.put(((argb ushr 24) and 0xFF).toByte())
            }
        }
        for (y in (s - 1) downTo 0) {
            val row = ByteArray(andRowBytes)
            for (x in 0 until s) {
                val a = (img.getRGB(x, y) ushr 24) and 0xFF
                if (a < 128) {
                    row[x / 8] = (row[x / 8].toInt() or (1 shl (7 - (x % 8)))).toByte()
                }
            }
            buf.put(row)
        }
        s to buf.array()
    }

    val totalBytes = 6 + 16 * dibs.size + dibs.sumOf { it.second.size }
    val out = ByteBuffer.allocate(totalBytes).order(ByteOrder.LITTLE_ENDIAN)
    out.putShort(0)
    out.putShort(1)
    out.putShort(dibs.size.toShort())

    var offset = 6 + 16 * dibs.size
    for ((s, bytes) in dibs) {
        out.put((if (s == 256) 0 else s).toByte())
        out.put((if (s == 256) 0 else s).toByte())
        out.put(0)
        out.put(0)
        out.putShort(1)
        out.putShort(32)
        out.putInt(bytes.size)
        out.putInt(offset)
        offset += bytes.size
    }
    for ((_, bytes) in dibs) {
        out.put(bytes)
    }
    outFile.writeBytes(out.array())
}

val generateInstallerAssets by tasks.registering {
    val assetsDir = installerAssetsDir
    val resDir = jpackageResDir
    val customDir = layout.projectDirectory.dir("src/main/resources/installer")

    inputs.dir(customDir).optional()
    outputs.dir(assetsDir)

    doLast {
        val outDir = assetsDir.get().asFile.apply { mkdirs() }
        val jpRes = resDir.get().asFile.apply { mkdirs() }
        val customPngFile = customDir.file("kshare.png").asFile
        val customIcoFile = customDir.file("kshare.ico").asFile
        val customDialogFile = customDir.file("dialog.bmp").asFile
        val customBannerFile = customDir.file("banner.bmp").asFile

        val customLogo = if (customPngFile.isFile) ImageIO.read(customPngFile) else null

        val icoFile = outDir.resolve("kshare.ico")
        if (customIcoFile.isFile) {
            customIcoFile.copyTo(icoFile, overwrite = true)
        } else {
            writeWindowsIco(icoFile, customLogo)
        }

        val dialogBmp = outDir.resolve("dialog.bmp")
        if (customDialogFile.isFile) {
            customDialogFile.copyTo(dialogBmp, overwrite = true)
        } else {
            val img = BufferedImage(493, 312, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)

            g.color = Color.WHITE
            g.fillRect(0, 0, 493, 312)

            g.paint = GradientPaint(0f, 0f, Color(0x1B, 0x13, 0x2B), 164f, 312f, Color(0x33, 0x22, 0x5A))
            g.fillRect(0, 0, 164, 312)

            g.clip = Rectangle(0, 0, 164, 312)
            g.color = Color(0xD0, 0xBC, 0xFF, 28)
            g.stroke = BasicStroke(18f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Ellipse2D.Double(-58.0, 188.0, 210.0, 210.0))
            g.color = Color(0xD0, 0xBC, 0xFF, 44)
            g.stroke = BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Ellipse2D.Double(-18.0, 224.0, 130.0, 130.0))

            drawKShareBadge(g, 82.0, 110.0, 44.0, null)

            g.clip = null
            g.color = Color(0xE6, 0xE0, 0xE9)
            g.fillRect(163, 0, 1, 312)
            g.dispose()
            ImageIO.write(img, "bmp", dialogBmp)
        }

        val bannerBmp = outDir.resolve("banner.bmp")
        if (customBannerFile.isFile) {
            customBannerFile.copyTo(bannerBmp, overwrite = true)
        } else {
            val img = BufferedImage(493, 58, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)

            g.color = Color.WHITE
            g.fillRect(0, 0, 493, 58)
            drawKShareBadge(g, 460.0, 29.0, 20.0, null)
            g.color = Color(0xE6, 0xE0, 0xE9)
            g.fillRect(0, 57, 493, 1)
            g.dispose()
            ImageIO.write(img, "bmp", bannerBmp)
        }

        runCatching {
            val jrt = FileSystems.getFileSystem(URI.create("jrt:/"))
            val defaultWxs = jrt.getPath("/modules/jdk.jpackage/jdk/jpackage/internal/resources/main.wxs")
            if (Files.exists(defaultWxs)) {
                val raw = Files.readString(defaultWxs)
                val escDialog = dialogBmp.absolutePath.replace("&", "&amp;")
                val escBanner = bannerBmp.absolutePath.replace("&", "&amp;")
                val vars = buildString {
                    if (!raw.contains("WixUIDialogBmp")) {
                        appendLine("    <WixVariable Id=\"WixUIDialogBmp\" Value=\"$escDialog\"/>")
                    }
                    if (!raw.contains("WixUIBannerBmp")) {
                        appendLine("    <WixVariable Id=\"WixUIBannerBmp\" Value=\"$escBanner\"/>")
                    }
                }
                val patched = raw.replace("</Product>", "$vars  </Product>")
                jpRes.resolve("main.wxs").writeText(patched)
            }
        }
    }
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
                iconFile.set(generatedIconFile)
                upgradeUuid = "9B4E3E14-8A12-4F55-9F21-7A6B2D8C4E10"
            }
        }
    }
}

tasks.withType<AbstractJPackageTask>().configureEach {
    dependsOn(generateInstallerAssets)
    if (name.endsWith("Exe") || name.endsWith("Msi")) {
        freeArgs.addAll("--resource-dir", jpackageResDir.get().asFile.absolutePath)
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
