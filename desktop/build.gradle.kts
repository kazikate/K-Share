import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.Arc2D
import java.awt.geom.Ellipse2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.FileSystems
import java.nio.file.Files
import javax.imageio.ImageIO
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

fun runGit(vararg args: String): String? = runCatching {
    val proc = ProcessBuilder("git", *args)
        .directory(rootProject.projectDir)
        .redirectErrorStream(true)
        .start()
    val out = proc.inputStream.bufferedReader().readText().trim()
    if (proc.waitFor() == 0 && out.isNotEmpty()) out else null
}.getOrNull()

fun resolveKShareVersionName(): String {
    val fromEnv = System.getenv("KSHARE_VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
    if (fromEnv != null) return fromEnv.removePrefix("v").removePrefix("V")

    val fromProp = providers.gradleProperty("kshareVersionName").orNull?.trim()?.takeIf { it.isNotEmpty() }
    if (fromProp != null) return fromProp.removePrefix("v").removePrefix("V")

    val exactTag = runGit("describe", "--tags", "--exact-match")?.removePrefix("v")?.removePrefix("V")
    if (exactTag != null) return exactTag

    val latestTag = runGit("describe", "--tags", "--abbrev=0")?.removePrefix("v")?.removePrefix("V") ?: "1.0.0"
    val commitCount = runGit("rev-list", "--count", "HEAD")
    return if (commitCount != null) "$latestTag-dev.$commitCount" else latestTag
}

fun resolveJPackageVersion(versionName: String): String {
    val nums = versionName.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
    val major = nums.getOrElse(0) { 1 }.coerceAtLeast(1)
    val minor = nums.getOrElse(1) { 0 }.coerceAtLeast(0)
    val patch = nums.getOrElse(2) { 0 }.coerceAtLeast(0)
    return "$major.$minor.$patch"
}

val kshareVersionName = resolveKShareVersionName()
val ksharePackageVersion = resolveJPackageVersion(kshareVersionName)

val generatedVersionDir = layout.buildDirectory.dir("generated/kshare-version")
val generateDesktopVersionResource by tasks.registering {
    val outDir = generatedVersionDir
    val ver = kshareVersionName
    inputs.property("kshareVersionName", ver)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile.apply { mkdirs() }
        dir.resolve("kshare-version.properties").writeText("version=$ver\n")
    }
}

sourceSets.named("main") {
    resources.srcDir(generateDesktopVersionResource)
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

fun drawKShareLauncherIcon(g: Graphics2D, x: Double, y: Double, size: Double) {
    // RoundRectangle2D kose capi (2 * r) alir -> r = size * 0.225
    val arcDiameter = size * 0.45
    val rounded = RoundRectangle2D.Double(x, y, size, size, arcDiameter, arcDiameter)

    val oldClip = g.clip
    val oldPaint = g.paint
    val oldStroke = g.stroke

    // ic_launcher_background.xml: #5B9BFF -> #1B4FD8 capraz gradyan
    g.paint = GradientPaint(
        x.toFloat(),
        y.toFloat(),
        Color(0x5B, 0x9B, 0xFF),
        (x + size).toFloat(),
        (y + size).toFloat(),
        Color(0x1B, 0x4F, 0xD8),
    )
    g.fill(rounded)

    // ic_launcher_foreground.xml (72dp gorunur alan icinde: r=22, stroke=8, nokta=6)
    val cx = x + size / 2.0
    val cy = y + size / 2.0
    val arcR = size * (22.0 / 72.0)
    val strokeW = (size * (8.0 / 72.0)).toFloat().coerceAtLeast(1.4f)
    val dotR = size * (6.0 / 72.0)

    g.clip(rounded)
    g.color = Color.WHITE
    g.stroke = BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
    val arcX = cx - arcR
    val arcY = cy - arcR
    val arcD = arcR * 2.0
    g.draw(Arc2D.Double(arcX, arcY, arcD, arcD, 60.0, 100.0, Arc2D.OPEN))
    g.draw(Arc2D.Double(arcX, arcY, arcD, arcD, 240.0, 100.0, Arc2D.OPEN))
    g.fill(Ellipse2D.Double(cx - dotR, cy - dotR, dotR * 2.0, dotR * 2.0))

    g.stroke = oldStroke
    g.paint = oldPaint
    g.clip = oldClip
}

fun renderCrispLauncherIcon(size: Int): BufferedImage {
    val scale = if (size <= 64) 4 else 2
    val hiSize = size * scale
    val hi = BufferedImage(hiSize, hiSize, BufferedImage.TYPE_INT_ARGB)
    val hg = hi.createGraphics()
    hg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    hg.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    hg.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

    val pad = hiSize * 0.04
    drawKShareLauncherIcon(hg, pad, pad, hiSize - pad * 2.0)
    hg.dispose()

    val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    g.drawImage(hi, 0, 0, size, size, null)
    g.dispose()
    return img
}

fun writeWindowsIco(outFile: File) {
    val sizes = listOf(16, 32, 48, 64, 256)
    val dibs = sizes.map { s ->
        val img = renderCrispLauncherIcon(s)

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
    val displayVer = "v$kshareVersionName"

    inputs.property("displayVer", displayVer)
    inputs.dir(customDir).optional()
    outputs.dir(assetsDir)

    doLast {
        val outDir = assetsDir.get().asFile.apply { mkdirs() }
        val jpRes = resDir.get().asFile.apply { mkdirs() }
        val customIcoFile = customDir.file("kshare.ico").asFile
        val customDialogFile = customDir.file("dialog.bmp").asFile
        val customBannerFile = customDir.file("banner.bmp").asFile

        val icoFile = outDir.resolve("kshare.ico")
        if (customIcoFile.isFile) {
            customIcoFile.copyTo(icoFile, overwrite = true)
        } else {
            writeWindowsIco(icoFile)
        }

        // Sol dikey banner (493x312): tv_banner.xml koyu lacivert zemini + mavi vektor ikon
        val dialogBmp = jpRes.resolve("dialog.bmp")
        if (customDialogFile.isFile) {
            customDialogFile.copyTo(dialogBmp, overwrite = true)
        } else {
            val img = BufferedImage(493, 312, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            g.color = Color.WHITE
            g.fillRect(0, 0, 493, 312)

            g.paint = GradientPaint(0f, 0f, Color(0x14, 0x18, 0x24), 164f, 312f, Color(0x1F, 0x26, 0x38))
            g.fillRect(0, 0, 164, 312)

            g.clip = Rectangle(0, 0, 164, 312)
            g.color = Color(0x5B, 0x9B, 0xFF, 28)
            g.stroke = BasicStroke(18f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Ellipse2D.Double(-58.0, 188.0, 210.0, 210.0))
            g.color = Color(0x5B, 0x9B, 0xFF, 44)
            g.stroke = BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Ellipse2D.Double(-18.0, 224.0, 130.0, 130.0))

            drawKShareLauncherIcon(g, 42.0, 68.0, 80.0)

            g.font = Font("SansSerif", Font.BOLD, 20)
            g.color = Color(0xF0, 0xF4, 0xFF)
            val title = "K-Share"
            g.drawString(title, (164 - g.fontMetrics.stringWidth(title)) / 2, 182)

            g.font = Font("SansSerif", Font.PLAIN, 11)
            g.color = Color(0xA9, 0xB8, 0xD6)
            val sub = "Desktop · $displayVer"
            g.drawString(sub, (164 - g.fontMetrics.stringWidth(sub)) / 2, 200)

            g.clip = null
            g.color = Color(0xE0, 0xE5, 0xF0)
            g.fillRect(163, 0, 1, 312)
            g.dispose()
            ImageIO.write(img, "bmp", dialogBmp)
        }

        // Ust baslik bandi ve sag ust ikon (493x58)
        val bannerBmp = jpRes.resolve("banner.bmp")
        if (customBannerFile.isFile) {
            customBannerFile.copyTo(bannerBmp, overwrite = true)
        } else {
            val img = BufferedImage(493, 58, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            g.color = Color.WHITE
            g.fillRect(0, 0, 493, 58)
            drawKShareLauncherIcon(g, 441.0, 10.0, 38.0)
            g.color = Color(0xE0, 0xE5, 0xF0)
            g.fillRect(0, 57, 493, 1)
            g.dispose()
            ImageIO.write(img, "bmp", bannerBmp)
        }

        val patchResult = runCatching {
            val jrt = FileSystems.getFileSystem(URI.create("jrt:/"))
            val defaultWxs = jrt.getPath("/modules/jdk.jpackage/jdk/jpackage/internal/resources/main.wxs")
            if (!Files.exists(defaultWxs)) {
                logger.warn("K-Share installer: main.wxs not found at $defaultWxs")
                return@runCatching
            }
            val raw = Files.readString(defaultWxs)
            val escDialog = dialogBmp.absolutePath.replace("&", "&amp;")
            val escBanner = bannerBmp.absolutePath.replace("&", "&amp;")

            val dialogVarLine = """    <WixVariable Id="WixUIDialogBmp" Value="$escDialog"/>"""
            val bannerVarLine = """    <WixVariable Id="WixUIBannerBmp" Value="$escBanner"/>"""

            val dialogRe = Regex(
                """<WixVariable\b[^>]*Id\s*=\s*"WixUIDialogBmp"[^>]*(?:/>|>.*?</WixVariable>)""",
                RegexOption.DOT_MATCHES_ALL,
            )
            val bannerRe = Regex(
                """<WixVariable\b[^>]*Id\s*=\s*"WixUIBannerBmp"[^>]*(?:/>|>.*?</WixVariable>)""",
                RegexOption.DOT_MATCHES_ALL,
            )

            var patched = raw
            val missing = mutableListOf<String>()

            if (dialogRe.containsMatchIn(patched)) {
                patched = dialogRe.replace(patched, Regex.escapeReplacement(dialogVarLine.trim()))
            } else {
                missing += dialogVarLine
            }

            if (bannerRe.containsMatchIn(patched)) {
                patched = bannerRe.replace(patched, Regex.escapeReplacement(bannerVarLine.trim()))
            } else {
                missing += bannerVarLine
            }

            if (missing.isNotEmpty()) {
                val block = missing.joinToString(separator = "\n", postfix = "\n")
                patched = when {
                    patched.contains("</Product>") -> patched.replaceFirst("</Product>", "$block  </Product>")
                    patched.contains("</Package>") -> patched.replaceFirst("</Package>", "$block  </Package>")
                    else -> {
                        logger.warn("K-Share installer: Could not find </Product> or </Package> in main.wxs")
                        patched
                    }
                }
            }

            val outWxs = jpRes.resolve("main.wxs")
            outWxs.writeText(patched)
            logger.lifecycle("K-Share installer: Patched ${outWxs.absolutePath} (missingInjected=${missing.size})")
        }
        patchResult.onFailure { err ->
            logger.warn("K-Share installer: Failed to patch main.wxs: ${err.message}")
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.kshare.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Dmg)
            packageName = "K-Share"
            packageVersion = ksharePackageVersion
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
        freeArgs.add("--verbose")
    }
}

tasks.register<Jar>("packageArm64Jar") {
    group = "distribution"
    archiveFileName.set("K-Share-Linux-ARM64.jar")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes["Main-Class"] = "com.kshare.desktop.MainKt"
        attributes["Implementation-Version"] = kshareVersionName
    }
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
