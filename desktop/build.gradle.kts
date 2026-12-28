fun drawKShareBadge(g: Graphics2D, cx: Double, cy: Double, radius: Double) {
    val cookie = Path2D.Double()
    val steps = 240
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

fun renderCrispBadge(size: Int): BufferedImage {
    // Kucuk ikon boyutlarinda (16-64px) kenar keskinligi icin supersampling
    val scale = if (size <= 64) 4 else 2
    val hiSize = size * scale
    val hi = BufferedImage(hiSize, hiSize, BufferedImage.TYPE_INT_ARGB)
    val hg = hi.createGraphics()
    hg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    hg.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    hg.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    drawKShareBadge(hg, hiSize / 2.0, hiSize / 2.0, hiSize * 0.47)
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
        val img = renderCrispBadge(s)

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

        // 1) Vektor tabanli yuksek cozunurluklu ICO (kshare.png yerine)
        val icoFile = outDir.resolve("kshare.ico")
        if (customIcoFile.isFile) {
            customIcoFile.copyTo(icoFile, overwrite = true)
        } else {
            writeWindowsIco(icoFile)
        }

        // 2) Sol dikey banner (dialog.bmp: 493x312, sol 164px koyu mor)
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

            g.paint = GradientPaint(0f, 0f, Color(0x1B, 0x13, 0x2B), 164f, 312f, Color(0x33, 0x22, 0x5A))
            g.fillRect(0, 0, 164, 312)

            g.clip = Rectangle(0, 0, 164, 312)
            g.color = Color(0xD0, 0xBC, 0xFF, 28)
            g.stroke = BasicStroke(18f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Ellipse2D.Double(-58.0, 188.0, 210.0, 210.0))
            g.color = Color(0xD0, 0xBC, 0xFF, 44)
            g.stroke = BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Ellipse2D.Double(-18.0, 224.0, 130.0, 130.0))

            drawKShareBadge(g, 82.0, 108.0, 42.0)

            val titleFont = java.awt.Font("SansSerif", java.awt.Font.BOLD, 20)
            g.font = titleFont
            g.color = Color(0xF5, 0xEE, 0xFF)
            val title = "K-Share"
            val tw = g.fontMetrics.stringWidth(title)
            g.drawString(title, (164 - tw) / 2, 182)

            val subFont = java.awt.Font("SansSerif", java.awt.Font.PLAIN, 11)
            g.font = subFont
            g.color = Color(0xCA, 0xC4, 0xD0)
            val sub = "Desktop · $displayVer"
            val sw = g.fontMetrics.stringWidth(sub)
            g.drawString(sub, (164 - sw) / 2, 200)

            g.clip = null
            g.color = Color(0xE6, 0xE0, 0xE9)
            g.fillRect(163, 0, 1, 312)
            g.dispose()
            ImageIO.write(img, "bmp", dialogBmp)
        }

        // 3) Ust baslik bandi ve sag ust ikon (banner.bmp: 493x58)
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
            drawKShareBadge(g, 460.0, 29.0, 20.0)
            g.color = Color(0xE6, 0xE0, 0xE9)
            g.fillRect(0, 57, 493, 1)
            g.dispose()
            ImageIO.write(img, "bmp", bannerBmp)
        }

        // 4) main.wxs dosyasini yamala ve sonucu acikca logla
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

tasks.withType<AbstractJPackageTask>().configureEach {
    dependsOn(generateInstallerAssets)
    if (name.endsWith("Exe") || name.endsWith("Msi")) {
        freeArgs.addAll("--resource-dir", jpackageResDir.get().asFile.absolutePath)
        freeArgs.add("--verbose")
    }
}
