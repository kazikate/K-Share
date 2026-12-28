import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.RadialGradientPaint
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.Arc2D
import java.awt.geom.Ellipse2D
import java.awt.geom.Point2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.FileSystems
import java.nio.file.Files
import javax.imageio.ImageIO
import org.gradle.api.GradleException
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
val generatedPngIconFile = layout.buildDirectory.file("installer-assets/kshare.png")

fun drawKShareLauncherIcon(g: Graphics2D, x: Double, y: Double, size: Double) {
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

fun renderCrispLauncherIcon(size: Int, padRatio: Double = 0.04): BufferedImage {
    val scale = if (size <= 96) 4 else 2
    val hiSize = size * scale
    val hi = BufferedImage(hiSize, hiSize, BufferedImage.TYPE_INT_ARGB)
    val hg = hi.createGraphics()
    hg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    hg.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    hg.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

    val pad = hiSize * padRatio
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
        val img = renderCrispLauncherIcon(s, padRatio = 0.04)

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

fun readDefaultMainWxs(): String? {
    val wxsRelPath = "/modules/jdk.jpackage/jdk/jpackage/internal/resources/main.wxs"

    runCatching {
        val jrt = FileSystems.getFileSystem(URI.create("jrt:/"))
        val p = jrt.getPath(wxsRelPath)
        if (Files.exists(p)) return Files.readString(p)
    }

    val javaHome = System.getenv("JAVA_HOME")?.takeIf { it.isNotBlank() }
    if (javaHome != null) {
        runCatching {
            FileSystems.newFileSystem(URI.create("jrt:/"), mapOf("java.home" to javaHome)).use { fs ->
                val p = fs.getPath(wxsRelPath)
                if (Files.exists(p)) return Files.readString(p)
            }
        }
    }
    return null
}

fun findJPackageBinary(): File {
    val javaHome = File(System.getProperty("java.home"))
    val envJavaHome = System.getenv("JAVA_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
    return listOfNotNull(
        File(javaHome, "bin/jpackage.exe"),
        File(javaHome, "bin/jpackage"),
        envJavaHome?.let { File(it, "bin/jpackage.exe") },
        envJavaHome?.let { File(it, "bin/jpackage") },
    ).firstOrNull { it.isFile }
        ?: throw GradleException("jpackage executable not found under ${javaHome.absolutePath}")
}

val generateInstallerAssets by tasks.registering {
    val assetsDir = installerAssetsDir
    val resDir = jpackageResDir
    val customDir = layout.projectDirectory.dir("src/main/resources/installer")
    val displayVer = "v$kshareVersionName"
    val isWindowsHost = System.getProperty("os.name").orEmpty().lowercase().contains("win")

    inputs.property("displayVer", displayVer)
    inputs.property("installerDesignRev", 7)
    inputs.dir(customDir).optional()
    outputs.dir(assetsDir)

    doLast {
        val outDir = assetsDir.get().asFile.apply { mkdirs() }
        val jpRes = resDir.get().asFile.apply { mkdirs() }
        val customIcoFile = customDir.file("kshare.ico").asFile
        val customDialogFile = customDir.file("dialog.bmp").asFile
        val customBannerFile = customDir.file("banner.bmp").asFile

        // Windows ICO
        val icoFile = outDir.resolve("kshare.ico")
        if (customIcoFile.isFile) {
            customIcoFile.copyTo(icoFile, overwrite = true)
        } else {
            writeWindowsIco(icoFile)
        }
        icoFile.copyTo(jpRes.resolve("K-Share.ico"), overwrite = true)

        // Linux 512x512 PNG (vektor tabanli)
        val pngFile = outDir.resolve("kshare.png")
        ImageIO.write(renderCrispLauncherIcon(512, padRatio = 0.04), "png", pngFile)
        pngFile.copyTo(jpRes.resolve("K-Share.png"), overwrite = true)

        // Windows sol dikey kurulum banneri (493x312)
        val dialogBmp = jpRes.resolve("dialog.bmp")
        if (customDialogFile.isFile) {
            customDialogFile.copyTo(dialogBmp, overwrite = true)
        } else {
            val img = BufferedImage(493, 312, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            g.color = Color.WHITE
            g.fillRect(0, 0, 493, 312)

            g.paint = GradientPaint(0f, 0f, Color(0x0E, 0x15, 0x25), 0f, 312f, Color(0x16, 0x23, 0x42))
            g.fillRect(0, 0, 164, 312)

            g.clip = Rectangle(0, 0, 164, 312)

            g.paint = RadialGradientPaint(
                Point2D.Float(82f, 112f),
                118f,
                floatArrayOf(0f, 0.55f, 1f),
                arrayOf(
                    Color(0x3B, 0x82, 0xF6, 56),
                    Color(0x1D, 0x4E, 0xD8, 18),
                    Color(0x0E, 0x15, 0x25, 0),
                ),
            )
            g.fillRect(0, 0, 164, 312)

            g.stroke = BasicStroke(1.2f)
            g.color = Color(0x93, 0xC5, 0xFD, 28)
            g.draw(Ellipse2D.Double(82.0 - 52.0, 112.0 - 52.0, 104.0, 104.0))
            g.color = Color(0x93, 0xC5, 0xFD, 14)
            g.draw(Ellipse2D.Double(82.0 - 72.0, 112.0 - 72.0, 144.0, 144.0))

            g.color = Color(0x00, 0x00, 0x00, 72)
            g.fill(RoundRectangle2D.Double(46.0, 80.0, 72.0, 72.0, 32.0, 32.0))

            val crispIcon = renderCrispLauncherIcon(72, padRatio = 0.0)
            g.drawImage(crispIcon, 46, 76, null)

            g.font = Font("Segoe UI", Font.BOLD, 19)
            g.color = Color(0xF8, 0xFA, 0xFC)
            val title = "K-Share"
            g.drawString(title, (164 - g.fontMetrics.stringWidth(title)) / 2, 182)

            g.color = Color(0x5B, 0x9B, 0xFF)
            g.fill(RoundRectangle2D.Double(70.0, 193.0, 24.0, 2.5, 2.5, 2.5))

            g.font = Font("Segoe UI", Font.PLAIN, 11)
            g.color = Color(0x94, 0xA3, 0xB8)
            val verText = if (displayVer.length > 20) displayVer.take(19) + "…" else displayVer
            g.drawString(verText, (164 - g.fontMetrics.stringWidth(verText)) / 2, 214)

            g.font = Font("Segoe UI", Font.PLAIN, 10)
            g.color = Color(0x64, 0x74, 0x8B)
            val footer = "Fast · Local · Encrypted"
            g.drawString(footer, (164 - g.fontMetrics.stringWidth(footer)) / 2, 288)

            g.clip = null
            g.color = Color(0xE2, 0xE8, 0xF0)
            g.fillRect(163, 0, 1, 312)
            g.dispose()
            ImageIO.write(img, "bmp", dialogBmp)
        }

        // Windows ust baslik bandi ve sag ust mavi K-Share ikonu (493x58)
        val bannerBmp = jpRes.resolve("banner.bmp")
        if (customBannerFile.isFile) {
            customBannerFile.copyTo(bannerBmp, overwrite = true)
        } else {
            val img = BufferedImage(493, 58, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            g.color = Color.WHITE
            g.fillRect(0, 0, 493, 58)

            val topIcon = renderCrispLauncherIcon(40, padRatio = 0.0)
            g.drawImage(topIcon, 441, 9, null)

            g.color = Color(0xE2, 0xE8, 0xF0)
            g.fillRect(0, 57, 493, 1)
            g.dispose()
            ImageIO.write(img, "bmp", bannerBmp)
        }

        // Windows WiX main.wxs yamasi
        val raw = readDefaultMainWxs()
        if (raw == null) {
            if (isWindowsHost) {
                throw GradleException("K-Share installer: jdk.jpackage main.wxs could not be read from jrt:/")
            }
            return@doLast
        }

        val escDialog = dialogBmp.canonicalPath.replace("&", "&amp;")
        val escBanner = bannerBmp.canonicalPath.replace("&", "&amp;")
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
                else -> throw GradleException("K-Share installer: </Product> or </Package> tag not found in main.wxs")
            }
        }

        val outWxs = jpRes.resolve("main.wxs")
        outWxs.writeText(patched)
        logger.lifecycle("K-Share installer: Patched ${outWxs.canonicalPath}")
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

            linux {
                debMaintainer = "kazikate"
                menuGroup = "Network"
                appCategory = "Network"
                shortcut = true
                iconFile.set(generatedPngIconFile)
            }
        }
    }
}

tasks.withType<AbstractJPackageTask>().configureEach {
    dependsOn(generateInstallerAssets)
}

tasks.register("packageCustomExe") {
    group = "distribution"
    description = "Builds Windows EXE installer directly via jpackage with custom WiX dialog/banner resources."
    dependsOn("createDistributable", generateInstallerAssets)

    val appImageDir = layout.buildDirectory.dir("compose/binaries/main/app/K-Share")
    val exeOutDir = layout.buildDirectory.dir("compose/binaries/main/exe")
    val resDirProvider = jpackageResDir
    val pkgVersion = ksharePackageVersion

    doLast {
        val appImg = appImageDir.get().asFile
        if (!appImg.isDirectory) {
            throw GradleException("App image not found: ${appImg.absolutePath}")
        }
        val resDir = resDirProvider.get().asFile
        val mainWxs = resDir.resolve("main.wxs")
        if (!mainWxs.isFile) {
            throw GradleException("Patched main.wxs not found: ${mainWxs.absolutePath}")
        }

        val outDir = exeOutDir.get().asFile.apply { mkdirs() }
        outDir.listFiles { f -> f.isFile && f.name.endsWith(".exe", ignoreCase = true) }
            ?.forEach { it.delete() }

        val jpackageBin = findJPackageBinary()
        val cmd = listOf(
            jpackageBin.absolutePath,
            "--type", "exe",
            "--name", "K-Share",
            "--app-version", pkgVersion,
            "--vendor", "kazikate",
            "--description", "Fast, encrypted local file sharing across Phone, Watch, TV and PC",
            "--app-image", appImg.absolutePath,
            "--dest", outDir.absolutePath,
            "--resource-dir", resDir.absolutePath,
            "--win-dir-chooser",
            "--win-per-user-install",
            "--win-shortcut",
            "--win-menu",
            "--win-menu-group", "K-Share",
            "--win-upgrade-uuid", "9B4E3E14-8A12-4F55-9F21-7A6B2D8C4E10",
            "--verbose",
        )

        logger.lifecycle("K-Share Windows installer: Running ${cmd.joinToString(" ")}")
        val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val output = StringBuilder()
        proc.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                output.appendLine(line)
                logger.lifecycle(line)
            }
        }
        val exitCode = proc.waitFor()
        if (exitCode != 0) {
            throw GradleException("jpackage failed with exit code $exitCode")
        }
        val logText = output.toString()
        if (!logText.contains("Using custom package resource") || !logText.contains("main.wxs")) {
            throw GradleException("jpackage did not load custom main.wxs from ${resDir.absolutePath}")
        }
    }
}

tasks.register("packageCustomDeb") {
    group = "distribution"
    description = "Builds Linux .deb package with crisp vector icon, rich metadata, AppStream and StartupWMClass."
    dependsOn("createDistributable", generateInstallerAssets)

    val appImageDir = layout.buildDirectory.dir("compose/binaries/main/app/K-Share")
    val debOutDir = layout.buildDirectory.dir("compose/binaries/main/deb")
    val linuxResDir = layout.buildDirectory.dir("installer-assets/jpackage-linux-res")
    val pngIconProvider = generatedPngIconFile
    val pkgVersion = ksharePackageVersion

    doLast {
        val appImg = appImageDir.get().asFile
        if (!appImg.isDirectory) {
            throw GradleException("Linux app image not found: ${appImg.absolutePath}")
        }

        val generatedPng = pngIconProvider.get().asFile
        if (!generatedPng.isFile) {
            throw GradleException("Generated PNG icon not found: ${generatedPng.absolutePath}")
        }

        // 1) App-image icindeki tum varsayilan PNG ikonlari 512px mavi ikonla ez
        val appLibDir = File(appImg, "lib").apply { mkdirs() }
        appLibDir.listFiles { f -> f.isFile && f.name.endsWith(".png", ignoreCase = true) }
            ?.forEach { generatedPng.copyTo(it, overwrite = true) }
        generatedPng.copyTo(File(appLibDir, "K-Share.png"), overwrite = true)

        // 2) jpackage --resource-dir icin temiz Linux kaynak klasoru hazirla
        val resDir = linuxResDir.get().asFile.apply {
            deleteRecursively()
            mkdirs()
        }
        generatedPng.copyTo(File(resDir, "K-Share.png"), overwrite = true)

        val outDir = debOutDir.get().asFile.apply { mkdirs() }
        outDir.listFiles { f -> f.isFile && f.name.endsWith(".deb", ignoreCase = true) }
            ?.forEach { it.delete() }

        fun runChecked(label: String, vararg args: String): String {
            val proc = ProcessBuilder(*args).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            if (out.isNotBlank()) {
                out.lineSequence().forEach { logger.lifecycle("[$label] $it") }
            }
            if (code != 0) {
                throw GradleException("$label failed with exit code $code:\n$out")
            }
            return out
        }

        val jpackageBin = findJPackageBinary()
        runChecked(
            "jpackage-deb",
            jpackageBin.absolutePath,
            "--type", "deb",
            "--name", "K-Share",
            "--app-version", pkgVersion,
            "--vendor", "kazikate",
            "--description", "Fast, encrypted local file sharing across Phone, Watch, TV and PC",
            "--app-image", appImg.absolutePath,
            "--dest", outDir.absolutePath,
            "--resource-dir", resDir.absolutePath,
            "--linux-package-name", "k-share",
            "--linux-deb-maintainer", "kazikate",
            "--linux-menu-group", "Network",
            "--linux-app-category", "Network",
            "--linux-shortcut",
            "--verbose",
        )

        val debFile = outDir.listFiles { f -> f.isFile && f.name.endsWith(".deb", ignoreCase = true) }
            ?.firstOrNull()
            ?: throw GradleException("No .deb file produced in ${outDir.absolutePath}")

        val unpackDir = File(outDir, "_deb_repack").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            runChecked("dpkg-deb-unpack", "dpkg-deb", "-R", debFile.absolutePath, unpackDir.absolutePath)

            // 3) Paket icindeki tum PNG ikonlari kesin olarak mavi K-Share ikonuyla degistir
            unpackDir.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".png", ignoreCase = true) }
                .forEach { target ->
                    generatedPng.copyTo(target, overwrite = true)
                    logger.lifecycle("K-Share Linux deb: Replaced icon ${target.relativeTo(unpackDir)}")
                }
            listOf(
                File(unpackDir, "opt/k-share/lib/K-Share.png"),
                File(unpackDir, "usr/share/icons/hicolor/512x512/apps/k-share.png"),
                File(unpackDir, "usr/share/pixmaps/k-share.png"),
            ).forEach { target ->
                target.parentFile?.mkdirs()
                generatedPng.copyTo(target, overwrite = true)
            }

            // 4) .desktop dosyalarina kesin ikon yolu + StartupWMClass yaz
            unpackDir.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".desktop") }
                .forEach { df ->
                    val lines = df.readLines().filterNot {
                        it.startsWith("Icon=") || it.startsWith("StartupWMClass=")
                    }.toMutableList()
                    lines.add("Icon=/opt/k-share/lib/K-Share.png")
                    lines.add("StartupWMClass=com-kshare-desktop-MainKt")
                    df.writeText(lines.joinToString("\n", postfix = "\n"))
                    logger.lifecycle("K-Share Linux deb: Updated ${df.relativeTo(unpackDir)}")
                }

            // 5) DEBIAN/control: bos satirlari temizle ve zengin cok satirli aciklama yaz
            val controlFile = File(unpackDir, "DEBIAN/control")
            if (!controlFile.isFile) {
                throw GradleException("DEBIAN/control not found inside unpacked .deb")
            }
            val rawLines = controlFile.readLines()
            val filtered = mutableListOf<String>()
            var skippingDesc = false
            for (line in rawLines) {
                if (line.isBlank()) continue
                if (skippingDesc) {
                    if (line.startsWith(" ") || line.startsWith("\t")) continue
                    skippingDesc = false
                }
                when {
                    line.startsWith("Description:") -> skippingDesc = true
                    line.startsWith("Homepage:") -> Unit
                    line.startsWith("Section:") -> Unit
                    else -> filtered.add(line)
                }
            }
            filtered.add("Section: net")
            filtered.add("Homepage: https://github.com/kazikate/K-Share")
            filtered.add("Description: Fast, encrypted local file sharing across Phone, Watch, TV and PC")
            filtered.add(" K-Share lets you transfer files, folders, and text notes over your local")
            filtered.add(" Wi-Fi or Ethernet network with zero cloud uploads and full encryption.")
            filtered.add(" .")
            filtered.add(" Key features:")
            filtered.add("  * High-speed parallel multi-stream LAN transfers")
            filtered.add("  * End-to-end encrypted KSL2 handshake with trusted device pairing")
            filtered.add("  * Built-in Web QR Share for instant browser downloads and uploads")
            filtered.add("  * Cross-platform support: Android Phone, Wear OS, Android TV, Windows & Linux")
            controlFile.writeText(filtered.joinToString("\n", postfix = "\n"))

            // 6) Ubuntu App Center / GNOME Software / KDE Discover icin AppStream metainfo
            val metainfoFile = File(unpackDir, "usr/share/metainfo/com.kshare.desktop.metainfo.xml")
            metainfoFile.parentFile?.mkdirs()
            metainfoFile.writeText(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <component type="desktop-application">
                  <id>com.kshare.desktop</id>
                  <metadata_license>FSFAP</metadata_license>
                  <project_license>GPL-3.0-or-later</project_license>
                  <name>K-Share</name>
                  <summary>Fast, encrypted local file sharing across Phone, Watch, TV and PC</summary>
                  <description>
                    <p>K-Share lets you share files, folders, and notes across your devices on the same local network without cloud servers or size limits.</p>
                    <ul>
                      <li>High-speed parallel multi-stream LAN transfers</li>
                      <li>End-to-end encrypted KSL2 handshake with trusted device pairing</li>
                      <li>Built-in Web QR Share for any phone or browser</li>
                      <li>Seamless ecosystem across Android, Wear OS, Android TV, Windows, and Linux</li>
                    </ul>
                  </description>
                  <url type="homepage">https://github.com/kazikate/K-Share</url>
                  <url type="bugtracker">https://github.com/kazikate/K-Share/issues</url>
                  <developer_name>kazikate</developer_name>
                  <categories>
                    <category>Network</category>
                    <category>Utility</category>
                  </categories>
                </component>
                """.trimIndent() + "\n",
            )

            // 7) Yeniden paketle — hata olursa sessizce gecme, build'i durdur
            val repacked = File(outDir, "${debFile.name}.tmp")
            runChecked("dpkg-deb-repack", "dpkg-deb", "--root-owner-group", "-b", unpackDir.absolutePath, repacked.absolutePath)
            if (!repacked.isFile) {
                throw GradleException("Repacked .deb file was not created: ${repacked.absolutePath}")
            }
            if (!debFile.delete() || !repacked.renameTo(debFile)) {
                throw GradleException("Failed to replace original .deb with repacked file")
            }

            // 8) Dogrulama: yeni aciklamanin gercekten pakete yazildigini kontrol et
            val verifiedDesc = runChecked("dpkg-deb-verify", "dpkg-deb", "-f", debFile.absolutePath, "Description")
            if (!verifiedDesc.contains("Key features:")) {
                throw GradleException("Repacked .deb verification failed; Description was:\n$verifiedDesc")
            }
        } finally {
            unpackDir.deleteRecursively()
        }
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
