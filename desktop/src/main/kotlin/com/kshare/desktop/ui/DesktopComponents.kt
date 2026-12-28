package com.kshare.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kshare.desktop.Cookie9SidedShape
import com.kshare.desktop.DesktopGlyph
import com.kshare.desktop.DesktopI18n
import com.kshare.desktop.DesktopReceiveGlyph
import com.kshare.desktop.DesktopSendGlyph
import com.kshare.desktop.DesktopTab
import com.kshare.desktop.KShareLogoGlyph
import com.kshare.desktop.PhoneGlyph
import com.kshare.desktop.StatsBarGlyph
import com.kshare.desktop.TvGlyph
import com.kshare.desktop.WatchGlyph
import com.kshare.desktop.dt
import com.kshare.desktop.net.DesktopStorage
import com.kshare.desktop.net.IncomingRequest
import com.kshare.desktop.net.PeerDeviceType
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Image
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage

internal val ExpressiveGreenContainer = Color(0xFF0B5128)
internal val ExpressiveOnGreen = Color(0xFFB7F5C0)

internal fun isApkFile(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return lower.endsWith(".apk") || lower.endsWith(".apks") || lower.endsWith(".xapk") || lower.endsWith(".apkm")
}

internal fun isImageFile(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
        lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".bmp")
}

@Composable
internal fun PeerDeviceType.displayLabel(): String = when (this) {
    PeerDeviceType.Watch -> "Wear OS"
    PeerDeviceType.Tv -> "Android TV"
    PeerDeviceType.Desktop -> dt("Masaüstü PC", "Desktop PC")
    PeerDeviceType.Phone -> dt("Android Telefon", "Android Phone")
}

internal object DesktopThumbCache {
    private const val MAX_ENTRIES = 120
    private const val MAX_FILE_BYTES = 35L * 1024L * 1024L

    private val cache = object : LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > MAX_ENTRIES
    }

    fun load(file: File, targetPx: Int = 96): ImageBitmap? {
        if (!file.isFile || !file.canRead()) return null
        val len = file.length()
        if (len <= 0L || len > MAX_FILE_BYTES) return null

        val key = "${file.absolutePath}|${file.lastModified()}|$targetPx"
        synchronized(cache) {
            cache[key]?.let { return it }
        }

        val loaded = decodeScaled(file, targetPx) ?: return null
        synchronized(cache) {
            cache[key] = loaded
        }
        return loaded
    }

    private fun decodeScaled(file: File, targetPx: Int): ImageBitmap? {
        // 1) Standart ImageIO (PNG, JPG, GIF, BMP)
        val buffered = runCatching { ImageIO.read(file) }.getOrNull()
        if (buffered != null && buffered.width > 0 && buffered.height > 0) {
            val scaled = scaleCenterCrop(buffered, targetPx)
            return runCatching { scaled.toComposeImageBitmap() }.getOrNull()
        }

        // 2) WebP ve diger formatlar icin Skia yedegi
        return runCatching {
            if (file.length() > 16L * 1024L * 1024L) return@runCatching null
            val bytes = file.readBytes()
            SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
        }.getOrNull()
    }

    private fun scaleCenterCrop(src: BufferedImage, targetPx: Int): BufferedImage {
        val w = src.width
        val h = src.height
        val side = minOf(w, h)
        val sx = (w - side) / 2
        val sy = (h - side) / 2
        val outSize = targetPx.coerceAtLeast(32)
        val dst = BufferedImage(outSize, outSize, BufferedImage.TYPE_INT_ARGB)
        val g = dst.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.drawImage(src, 0, 0, outSize, outSize, sx, sy, sx + side, sy + side, null)
        } finally {
            g.dispose()
        }
        return dst
    }
}

internal object DesktopOsActions {
    private val osName: String get() = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
    private val isWindows: Boolean get() = "win" in osName
    private val isMac: Boolean get() = "mac" in osName

    private fun <T> onEdt(block: () -> T): T {
        if (SwingUtilities.isEventDispatchThread()) return block()
        var out: Any? = null
        SwingUtilities.invokeAndWait { out = block() }
        @Suppress("UNCHECKED_CAST")
        return out as T
    }

    private fun runAsync(name: String, block: () -> Unit) {
        Thread(block, name).apply {
            isDaemon = true
            start()
        }
    }

    private fun tryExec(vararg cmd: String): Boolean = runCatching {
        ProcessBuilder(*cmd).redirectErrorStream(true).start()
        true
    }.getOrDefault(false)

    private fun commandExists(cmd: String): Boolean = runCatching {
        val which = if (isWindows) arrayOf("where", cmd) else arrayOf("which", cmd)
        val p = ProcessBuilder(*which).redirectErrorStream(true).start()
        p.waitFor() == 0
    }.getOrDefault(false)

    private fun activeParentFrame(): Frame? =
        Frame.getFrames().firstOrNull { it.isShowing && it.isVisible }

    fun openFile(file: File) {
        if (!file.exists()) return
        runAsync("kshare-open-file") {
            val openedDesktop = runCatching {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    Desktop.getDesktop().open(file)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)

            if (openedDesktop) return@runAsync

            val path = file.absolutePath
            when {
                isWindows -> {
                    if (!tryExec("cmd", "/c", "start", "\"\"", path)) {
                        tryExec("explorer.exe", path)
                    }
                }
                isMac -> {
                    tryExec("open", path)
                }
                else -> {
                    when {
                        commandExists("xdg-open") -> tryExec("xdg-open", path)
                        commandExists("gio") -> tryExec("gio", "open", path)
                        commandExists("pcmanfm") -> tryExec("pcmanfm", path)
                        else -> Unit
                    }
                }
            }
        }
    }

    fun openFolder(dir: File) {
        dir.mkdirs()
        runAsync("kshare-open-folder") {
            val openedDesktop = runCatching {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    Desktop.getDesktop().open(dir)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)

            if (openedDesktop) return@runAsync

            val path = dir.absolutePath
            when {
                isWindows -> tryExec("explorer.exe", path)
                isMac -> tryExec("open", path)
                else -> {
                    when {
                        commandExists("pcmanfm") -> tryExec("pcmanfm", path)
                        commandExists("xdg-open") -> tryExec("xdg-open", path)
                        commandExists("gio") -> tryExec("gio", "open", path)
                        else -> Unit
                    }
                }
            }
        }
    }

    fun openUrl(url: String) {
        if (url.isBlank()) return
        runAsync("kshare-open-url") {
            val opened = runCatching {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(URI(url))
                    true
                } else {
                    false
                }
            }.getOrDefault(false)

            if (opened) return@runAsync

            when {
                isWindows -> tryExec("cmd", "/c", "start", "\"\"", url)
                isMac -> tryExec("open", url)
                else -> {
                    when {
                        commandExists("xdg-open") -> tryExec("xdg-open", url)
                        commandExists("gio") -> tryExec("gio", "open", url)
                        else -> Unit
                    }
                }
            }
        }
    }

    fun pickFiles(): List<File> = try {
        val title = DesktopI18n.t("Gönderilecek Dosyaları Seç", "Select Files to Send")

        // Linux'ta zenity varsa modern GTK seciciyi kullan
        if (!isWindows && !isMac && commandExists("zenity")) {
            val p = ProcessBuilder(
                "zenity",
                "--file-selection",
                "--multiple",
                "--separator=\n",
                "--title=$title",
            ).start()
            val out = p.inputStream.readBytes().toString(StandardCharsets.UTF_8)
            if (p.waitFor() == 0) {
                return out.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map(::File)
                    .filter { it.isFile }
                    .toList()
            }
            return emptyList()
        }

        // Windows 10/11 (yerlesik Explorer) ve macOS (yerlesik Finder) icin java.awt.FileDialog
        onEdt<List<File>> {
            val dialog = FileDialog(activeParentFrame(), title, FileDialog.LOAD).apply {
                isMultipleMode = true
                isVisible = true
            }
            val selected = dialog.files?.filter { it.isFile }.orEmpty()
            if (selected.isNotEmpty()) {
                selected
            } else {
                val dir = dialog.directory
                val name = dialog.file
                if (!dir.isNullOrBlank() && !name.isNullOrBlank()) {
                    listOf(File(dir, name)).filter { it.isFile }
                } else {
                    emptyList()
                }
            }
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun pickFolder(current: File): File? = try {
        val title = DesktopI18n.t("İndirme Klasörünü Seç", "Select Download Folder")
        when {
            isWindows -> pickFolderWindows(current, title) ?: pickFolderSwingFallback(current, title)
            isMac -> onEdt<File?> {
                val prev = System.getProperty("apple.awt.fileDialogForDirectories")
                try {
                    System.setProperty("apple.awt.fileDialogForDirectories", "true")
                    val dialog = FileDialog(activeParentFrame(), title, FileDialog.LOAD).apply {
                        if (current.isDirectory) directory = current.absolutePath
                        isVisible = true
                    }
                    val dir = dialog.directory
                    val name = dialog.file
                    if (!dir.isNullOrBlank() && !name.isNullOrBlank()) File(dir, name) else null
                } finally {
                    if (prev == null) {
                        System.clearProperty("apple.awt.fileDialogForDirectories")
                    } else {
                        System.setProperty("apple.awt.fileDialogForDirectories", prev)
                    }
                }
            }
            commandExists("zenity") -> {
                val p = ProcessBuilder(
                    "zenity",
                    "--file-selection",
                    "--directory",
                    "--title=$title",
                    "--filename=${current.absolutePath}/",
                ).start()
                val out = p.inputStream.readBytes().toString(StandardCharsets.UTF_8).trim()
                if (p.waitFor() == 0 && out.isNotEmpty()) File(out).takeIf { it.isDirectory } else null
            }
            else -> pickFolderSwingFallback(current, title)
        }
    } catch (_: Exception) {
        null
    }

    private fun pickFolderWindows(current: File, title: String): File? = runCatching {
        val script = """
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            Add-Type -AssemblyName System.Windows.Forms
            ${'$'}d = New-Object System.Windows.Forms.OpenFileDialog
            ${'$'}d.Title = if (${'$'}env:KSHARE_PICKER_TITLE) { ${'$'}env:KSHARE_PICKER_TITLE } else { 'Select Download Folder' }
            ${'$'}d.ValidateNames = ${'$'}false
            ${'$'}d.CheckFileExists = ${'$'}false
            ${'$'}d.CheckPathExists = ${'$'}true
            ${'$'}d.FileName = if (${'$'}env:KSHARE_PICKER_LABEL) { ${'$'}env:KSHARE_PICKER_LABEL } else { 'Select Folder' }
            if (${'$'}env:KSHARE_INIT_DIR -and (Test-Path ${'$'}env:KSHARE_INIT_DIR)) {
                ${'$'}d.InitialDirectory = ${'$'}env:KSHARE_INIT_DIR
            }
            if (${'$'}d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) {
                [Console]::Write((Split-Path -Parent ${'$'}d.FileName))
            }
        """.trimIndent()

        val pb = ProcessBuilder(
            "powershell.exe",
            "-NoProfile",
            "-NonInteractive",
            "-STA",
            "-Command",
            script,
        )
        pb.environment()["KSHARE_PICKER_TITLE"] = title
        pb.environment()["KSHARE_PICKER_LABEL"] = DesktopI18n.t("Klasörü Seç", "Select Folder")
        if (current.isDirectory) {
            pb.environment()["KSHARE_INIT_DIR"] = current.absolutePath
        }
        val proc = pb.start()
        val selectedPath = proc.inputStream.readBytes().toString(StandardCharsets.UTF_8).trim()
        val exit = proc.waitFor()
        if (exit == 0) {
            selectedPath.takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.isDirectory }
        } else {
            null
        }
    }.getOrNull()

    private fun pickFolderSwingFallback(current: File, title: String): File? = onEdt<File?> {
        runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
        val chooser = JFileChooser(current).apply {
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            dialogTitle = title
        }
        if (chooser.showOpenDialog(activeParentFrame()) == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile
        } else {
            null
        }
    }

    fun readClipboardFiles(): List<File> {
        return try {
            val clipboard = Toolkit.getDefaultToolkit().systemClipboard
            val contents = clipboard.getContents(null) ?: return emptyList()

            if (contents.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                val list = contents.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>
                val files = list?.filterIsInstance<File>()?.filter { it.isFile }.orEmpty()
                if (files.isNotEmpty()) return files
            }

            val clipDir = File(DesktopStorage.configDir, "clipboard").apply { mkdirs() }
            if (contents.isDataFlavorSupported(DataFlavor.imageFlavor)) {
                val img = contents.getTransferData(DataFlavor.imageFlavor) as? Image
                if (img != null) {
                    val w = img.getWidth(null)
                    val h = img.getHeight(null)
                    if (w > 0 && h > 0) {
                        val bi = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
                        val g = bi.createGraphics()
                        g.drawImage(img, 0, 0, null)
                        g.dispose()
                        val out = File(clipDir, "clipboard_${System.currentTimeMillis()}.png")
                        ImageIO.write(bi, "png", out)
                        return listOf(out)
                    }
                }
            }

            if (contents.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                val text = (contents.getTransferData(DataFlavor.stringFlavor) as? String)?.trim()
                if (!text.isNullOrEmpty()) {
                    val out = File(clipDir, "note_${System.currentTimeMillis()}.txt")
                    out.writeText(text)
                    return listOf(out)
                }
            }
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}

@Composable
internal fun FloatingExpandablePillNavBar(
    selectedTab: DesktopTab,
    deviceName: String,
    badgeSpin: Float,
    forceExpanded: Boolean,
    onSelect: (DesktopTab) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val expanded = forceExpanded || isHovered

    val railWidth by animateDpAsState(
        targetValue = if (expanded) 206.dp else 72.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "desktopRailWidth",
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "desktopRailLabelAlpha",
    )

    val railShape = RoundedCornerShape(34.dp)
    Surface(
        shape = railShape,
        color = scheme.surfaceContainerLow,
        modifier = Modifier
            .width(railWidth)
            .clip(railShape)
            .clipToBounds()
            .hoverable(hoverSource),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = badgeSpin
                                shape = Cookie9SidedShape
                                clip = true
                            }
                            .background(scheme.primaryContainer),
                    )
                    KShareLogoGlyph(24.dp, scheme.onPrimaryContainer)
                }

                Column(
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .graphicsLayer { alpha = labelAlpha },
                ) {
                    Text(
                        text = "K-Share",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                    Text(
                        text = deviceName,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            DesktopTab.entries.forEach { tab ->
                DesktopNavPillItem(
                    tab = tab,
                    selected = tab == selectedTab,
                    labelAlpha = labelAlpha,
                    onClick = { onSelect(tab) },
                )
            }
        }
    }
}

@Composable
private fun DesktopNavPillItem(
    tab: DesktopTab,
    selected: Boolean,
    labelAlpha: Float,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val itemHoverSource = remember { MutableInteractionSource() }
    val itemHovered by itemHoverSource.collectIsHoveredAsState()

    val bg by animateColorAsState(
        targetValue = when {
            selected && itemHovered -> scheme.primary
            selected -> scheme.primaryContainer
            itemHovered -> scheme.primaryContainer.copy(alpha = 0.55f)
            else -> Color.Transparent
        },
        label = "navItemBg",
    )
    val tint by animateColorAsState(
        targetValue = when {
            selected && itemHovered -> scheme.onPrimary
            selected || itemHovered -> scheme.onPrimaryContainer
            else -> scheme.onSurfaceVariant
        },
        label = "navItemTint",
    )

    Surface(
        shape = CircleShape,
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .hoverable(itemHoverSource)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (tab) {
                DesktopTab.Receive -> DesktopReceiveGlyph(20.dp, tint)
                DesktopTab.Send -> DesktopSendGlyph(20.dp, tint)
                DesktopTab.Stats -> StatsBarGlyph(20.dp, tint)
                DesktopTab.Settings -> Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = tab.localizedLabel(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected || itemHovered) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .padding(start = 14.dp)
                    .graphicsLayer { alpha = labelAlpha },
            )
        }
    }
}

@Composable
internal fun PeerCookieBadge(
    type: PeerDeviceType,
    size: Dp,
    badgeSpin: Float,
    badgeBg: Color,
    glyphTint: Color,
) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = badgeSpin
                    shape = Cookie9SidedShape
                    clip = true
                }
                .background(badgeBg),
        )
        when (type) {
            PeerDeviceType.Watch -> WatchGlyph(size * 0.76f, glyphTint, badgeBg)
            PeerDeviceType.Tv -> TvGlyph(size * 0.56f, glyphTint, badgeBg)
            PeerDeviceType.Desktop -> DesktopGlyph(size * 0.52f, glyphTint, badgeBg)
            PeerDeviceType.Phone -> PhoneGlyph(size * 0.68f, glyphTint, badgeBg)
        }
    }
}

@Composable
internal fun FileTypeBadge(
    fileName: String,
    containerColor: Color,
    iconTint: Color,
    size: Dp = 44.dp,
    file: File? = null,
) {
    val canThumb = file != null && isImageFile(fileName)
    val thumb by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = file?.absolutePath,
        key2 = file?.lastModified(),
        key3 = canThumb,
    ) {
        value = if (canThumb && file != null) {
            withContext(Dispatchers.IO) { DesktopThumbCache.load(file, targetPx = 96) }
        } else {
            null
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = thumb
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = when {
                    isApkFile(fileName) -> Icons.Rounded.Android
                    isImageFile(fileName) -> Icons.Rounded.Image
                    else -> Icons.Rounded.InsertDriveFile
                },
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
internal fun ExpressiveCheckBadge(badgeSpin: Float, size: Dp = 48.dp) {
    val pop = remember { Animatable(0.7f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1.14f, spring(dampingRatio = 0.42f, stiffness = 520f))
        pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 420f))
    }
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = badgeSpin
                    shape = Cookie9SidedShape
                    clip = true
                }
                .background(ExpressiveGreenContainer),
        )
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = dt("Tamamlandı", "Completed"),
            tint = ExpressiveOnGreen,
            modifier = Modifier.size(size * 0.54f),
        )
    }
}

@Composable
internal fun MaterialCancelIconButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()

    val bg by animateColorAsState(
        targetValue = if (hovered) scheme.error else scheme.errorContainer,
        label = "cancelBtnBg",
    )
    val fg by animateColorAsState(
        targetValue = if (hovered) scheme.onError else scheme.onErrorContainer,
        label = "cancelBtnFg",
    )

    Surface(
        shape = CircleShape,
        color = bg,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = dt("Kaldır", "Remove"),
                tint = fg,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun ExpressiveIndeterminateWavyRing(
    activeColor: Color,
    trackColor: Color,
    strokeWidth: Dp = 6.dp,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "expressiveIndeterminateWavy")

    val baseRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2_400, easing = LinearEasing)),
        label = "baseRot",
    )

    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_100, easing = LinearEasing)),
        label = "wavePhase",
    )

    val headAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 1_600
                0f at 0 using FastOutSlowInEasing
                290f at 800 using FastOutSlowInEasing
                360f at 1_600
            },
        ),
        label = "headAngle",
    )
    val tailAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 1_600
                0f at 0
                35f at 650 using FastOutSlowInEasing
                360f at 1_600
            },
        ),
        label = "tailAngle",
    )

    Canvas(modifier = modifier) {
        val strokePx = strokeWidth.toPx()
        val amp = strokePx * 0.52f
        val radius = (size.minDimension / 2f) - strokePx - amp
        if (radius <= 0f) return@Canvas

        val cx = size.width / 2f
        val cy = size.height / 2f

        val startDeg = baseRotation + tailAngle - 90f
        val sweepDeg = (headAngle - tailAngle).coerceIn(22f, 295f)
        val gapDeg = 12f

        val trackSweep = (360f - sweepDeg - gapDeg * 2f).coerceAtLeast(0f)
        if (trackSweep > 2f) {
            drawArc(
                color = trackColor,
                startAngle = startDeg + sweepDeg + gapDeg,
                sweepAngle = trackSweep,
                useCenter = false,
                topLeft = Offset(cx - radius, cy - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokePx * 0.72f, cap = StrokeCap.Round),
            )
        }

        val path = Path()
        val steps = (sweepDeg * 1.4f).toInt().coerceIn(28, 320)
        val waveCount = 24f
        for (i in 0..steps) {
            val frac = i.toFloat() / steps.toFloat()
            val deg = startDeg + sweepDeg * frac
            val rad = Math.toRadians(deg.toDouble())
            val edgeFade = sin(frac * PI).toFloat().coerceIn(0f, 1f)
            val r = radius + sin(rad * waveCount + wavePhase).toFloat() * amp * edgeFade
            val x = cx + cos(rad).toFloat() * r
            val y = cy + sin(rad).toFloat() * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = activeColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun ExpressiveDeterminateWavyRing(
    progress: Float,
    wavePhase: Float,
    activeColor: Color,
    trackColor: Color,
    strokeWidth: Dp = 6.dp,
    modifier: Modifier = Modifier,
) {
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "detWavyProgress",
    )

    Canvas(modifier = modifier) {
        val strokePx = strokeWidth.toPx()
        val amp = strokePx * 0.52f
        val radius = (size.minDimension / 2f) - strokePx - amp
        if (radius <= 0f) return@Canvas

        val cx = size.width / 2f
        val cy = size.height / 2f

        if (smoothProgress <= 0.005f) {
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(cx - radius, cy - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokePx * 0.72f, cap = StrokeCap.Round),
            )
            return@Canvas
        }

        val startDeg = -90f
        val sweepDeg = smoothProgress * 360f
        val gapDeg = minOf(12f, (360f - sweepDeg) / 2f)

        val trackSweep = (360f - sweepDeg - gapDeg * 2f).coerceAtLeast(0f)
        if (trackSweep > 2f) {
            drawArc(
                color = trackColor,
                startAngle = startDeg + sweepDeg + gapDeg,
                sweepAngle = trackSweep,
                useCenter = false,
                topLeft = Offset(cx - radius, cy - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokePx * 0.72f, cap = StrokeCap.Round),
            )
        }

        val isClosed = smoothProgress >= 0.995f
        val path = Path()
        val steps = (sweepDeg * 1.4f).toInt().coerceIn(28, 360)
        val waveCount = 24f
        for (i in 0..steps) {
            val frac = i.toFloat() / steps.toFloat()
            val deg = startDeg + sweepDeg * frac
            val rad = Math.toRadians(deg.toDouble())
            val edgeFade = if (isClosed) 1f else minOf(frac * 8f, (1f - frac) * 8f, 1f)
            val r = radius + sin(rad * waveCount + wavePhase).toFloat() * amp * edgeFade
            val x = cx + cos(rad).toFloat() * r
            val y = cy + sin(rad).toFloat() * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = activeColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun DesktopIncomingOverlay(
    request: IncomingRequest?,
    onAccept: () -> Unit,
    onTrustAndAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var lastRequest by remember { mutableStateOf(request) }
    if (request != null) lastRequest = request

    AnimatedVisibility(
        visible = request != null,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
    ) {
        val current = lastRequest ?: return@AnimatedVisibility
        val formattedCode = current.code.chunked(3).joinToString(" ")

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f))
                .clickable(enabled = false) {},
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier
                    .width(460.dp)
                    .animateEnterExit(
                        enter = scaleIn(
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                            initialScale = 0.86f,
                        ),
                        exit = scaleOut(tween(140), targetScale = 0.92f),
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = dt("Gelen Aktarım İsteği", "Incoming Transfer Request"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = current.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = formattedCode,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 5.sp,
                            ),
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onDecline,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(dt("Reddet", "Decline"))
                        }
                        Button(
                            onClick = onAccept,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(dt("Kabul Et", "Accept"))
                        }
                    }

                    FilledTonalButton(
                        onClick = onTrustAndAccept,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(dt("Bu Cihaza Güven ve Kabul Et", "Trust Device & Accept"))
                    }
                }
            }
        }
    }
}
