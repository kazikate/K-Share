package com.kshare.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import com.kshare.desktop.net.DesktopEngine
import com.kshare.desktop.net.DesktopSettings
import com.kshare.desktop.net.DesktopStatsStore
import com.kshare.desktop.net.DesktopWebServer
import com.kshare.desktop.ui.DesktopOsActions
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetListener
import java.awt.event.ContainerAdapter
import java.awt.event.ContainerEvent
import java.io.File
import java.io.InputStream
import java.io.Reader
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import javax.swing.SwingUtilities

private object KShareAppIconPainter : Painter() {
    override val intrinsicSize = Size(128f, 128f)

    override fun DrawScope.onDraw() {
        val minDim = size.minDimension
        val iconSize = minDim * 0.92f
        val left = (size.width - iconSize) / 2f
        val top = (size.height - iconSize) / 2f
        val corner = iconSize * 0.225f

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF5B9BFF), Color(0xFF1B4FD8)),
                start = Offset(left, top),
                end = Offset(left + iconSize, top + iconSize),
            ),
            topLeft = Offset(left, top),
            size = Size(iconSize, iconSize),
            cornerRadius = CornerRadius(corner, corner),
        )

        val cx = size.width / 2f
        val cy = size.height / 2f
        val arcR = iconSize * (22f / 72f)
        val arcTopLeft = Offset(cx - arcR, cy - arcR)
        val arcSize = Size(arcR * 2f, arcR * 2f)
        val stroke = Stroke(width = iconSize * (8f / 72f), cap = StrokeCap.Round)

        drawArc(Color.White, 200f, 100f, false, arcTopLeft, arcSize, style = stroke)
        drawArc(Color.White, 20f, 100f, false, arcTopLeft, arcSize, style = stroke)
        drawCircle(Color.White, radius = iconSize * (6f / 72f), center = Offset(cx, cy))
    }
}

private fun isSupportedFileDrag(flavors: Array<DataFlavor>): Boolean =
    flavors.any { f ->
        f == DataFlavor.javaFileListFlavor ||
            (f.primaryType.equals("text", ignoreCase = true) && f.subType.equals("uri-list", ignoreCase = true)) ||
            f == DataFlavor.stringFlavor
    }

private fun parseUriListToFiles(raw: String): List<File> {
    val out = ArrayList<File>()
    for (line in raw.lineSequence()) {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
        val file = when {
            trimmed.startsWith("file:", ignoreCase = true) -> {
                runCatching { File(URI(trimmed)) }.getOrNull()
                    ?: runCatching {
                        val path = trimmed
                            .removePrefix("file://localhost")
                            .removePrefix("file://")
                            .removePrefix("file:")
                        File(URLDecoder.decode(path, StandardCharsets.UTF_8.name()))
                    }.getOrNull()
            }
            else -> runCatching { File(trimmed) }.getOrNull()?.takeIf { it.isAbsolute }
        }
        if (file != null && file.exists() && file.isFile) {
            out += file
        }
    }
    return out
}

private fun extractDroppedFiles(transferable: Transferable): List<File> {
    if (transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
        val list = runCatching { transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*> }.getOrNull()
        val files = list?.filterIsInstance<File>()?.filter { it.exists() && it.isFile }.orEmpty()
        if (files.isNotEmpty()) return files
    }

    val uriFlavors = transferable.transferDataFlavors.filter { f ->
        f.primaryType.equals("text", ignoreCase = true) && f.subType.equals("uri-list", ignoreCase = true)
    }
    for (flavor in uriFlavors) {
        val text = runCatching {
            when (val data = transferable.getTransferData(flavor)) {
                is String -> data
                is Reader -> data.use { it.readText() }
                is InputStream -> data.use { it.readBytes().toString(StandardCharsets.UTF_8) }
                else -> null
            }
        }.getOrNull()
        if (!text.isNullOrBlank()) {
            val files = parseUriListToFiles(text)
            if (files.isNotEmpty()) return files
        }
    }

    if (transferable.isDataFlavorSupported(DataFlavor.stringFlavor)) {
        val text = runCatching { transferable.getTransferData(DataFlavor.stringFlavor) as? String }.getOrNull()
        if (!text.isNullOrBlank()) {
            val files = parseUriListToFiles(text)
            if (files.isNotEmpty()) return files
        }
    }

    return emptyList()
}

private fun installDropTargetRecursive(component: Component, listener: DropTargetListener) {
    runCatching {
        component.dropTarget = DropTarget(component, DnDConstants.ACTION_COPY_OR_MOVE, listener, true)
    }
    if (component is Container) {
        for (child in component.components) {
            installDropTargetRecursive(child, listener)
        }
    }
}

private fun clearDropTargetRecursive(component: Component) {
    runCatching { component.dropTarget = null }
    if (component is Container) {
        for (child in component.components) {
            clearDropTargetRecursive(child)
        }
    }
}

fun main() = application {
    val settings = remember { DesktopSettings() }
    val statsStore = remember { DesktopStatsStore() }
    val engine = remember { DesktopEngine(settings, statsStore) }
    val webServer = remember {
        DesktopWebServer(
            deviceNameProvider = { settings.state.value.deviceName },
            downloadDirProvider = { settings.state.value.downloadDir },
            onFileReceived = { engine.refreshSavedFiles() },
        )
    }
    val settingsState by settings.state.collectAsState()
    val isTr = DesktopI18n.isTurkish(settingsState.languageMode)
    val appIcon: Painter = KShareAppIconPainter

    var windowVisible by remember { mutableStateOf(true) }
    var droppedFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    val keyHandlerRef = remember { arrayOf<((Key) -> Boolean)?>(null) }

    fun exitCompletely() {
        webServer.dispose()
        engine.stopAll()
        settings.dispose()
        exitApplication()
    }

    DisposableEffect(Unit) {
        onDispose {
            webServer.dispose()
            engine.stopAll()
            settings.dispose()
        }
    }

    if (isTraySupported) {
        Tray(
            icon = appIcon,
            tooltip = "K-Share · ${settingsState.deviceName}",
            onAction = { windowVisible = true },
            menu = {
                Item(
                    text = if (isTr) "K-Share'i Aç" else "Open K-Share",
                    onClick = { windowVisible = true },
                )
                Item(
                    text = if (isTr) "İndirilenler Klasörünü Aç" else "Open Downloads Folder",
                    onClick = { DesktopOsActions.openFolder(settingsState.downloadDir) },
                )
                Separator()
                Item(
                    text = if (isTr) "Çıkış" else "Exit",
                    onClick = ::exitCompletely,
                )
            },
        )
    }

    val windowState = rememberWindowState(width = 1280.dp, height = 740.dp)

    Window(
        onCloseRequest = {
            if (settingsState.minimizeToTray && isTraySupported) {
                windowVisible = false
            } else {
                exitCompletely()
            }
        },
        visible = windowVisible,
        title = "K-Share",
        icon = appIcon,
        state = windowState,
        onPreviewKeyEvent = { ev ->
            if (ev.type != KeyEventType.KeyDown) {
                false
            } else if (ev.isCtrlPressed && !ev.isAltPressed && !ev.isMetaPressed && ev.key == Key.V) {
                val pasted = DesktopOsActions.readClipboardFiles()
                if (pasted.isNotEmpty()) {
                    droppedFiles = pasted
                    true
                } else {
                    false
                }
            } else if (!ev.isCtrlPressed && !ev.isAltPressed && !ev.isMetaPressed && !ev.isShiftPressed) {
                keyHandlerRef[0]?.invoke(ev.key) == true
            } else {
                false
            }
        },
    ) {
        DisposableEffect(window) {
            window.minimumSize = Dimension(960, 620)

            val listener = object : DropTargetAdapter() {
                private fun acceptIfFiles(dtde: DropTargetDragEvent) {
                    if (isSupportedFileDrag(dtde.currentDataFlavors)) {
                        val action = if ((dtde.sourceActions and DnDConstants.ACTION_COPY) != 0) {
                            DnDConstants.ACTION_COPY
                        } else {
                            dtde.dropAction
                        }
                        dtde.acceptDrag(action)
                    } else {
                        dtde.rejectDrag()
                    }
                }

                override fun dragEnter(dtde: DropTargetDragEvent) = acceptIfFiles(dtde)
                override fun dragOver(dtde: DropTargetDragEvent) = acceptIfFiles(dtde)
                override fun dropActionChanged(dtde: DropTargetDragEvent) = acceptIfFiles(dtde)

                override fun drop(dtde: DropTargetDropEvent) {
                    runCatching {
                        val action = if ((dtde.sourceActions and DnDConstants.ACTION_COPY) != 0) {
                            DnDConstants.ACTION_COPY
                        } else {
                            dtde.dropAction
                        }
                        dtde.acceptDrop(action)
                        val files = extractDroppedFiles(dtde.transferable)
                        if (files.isNotEmpty()) {
                            droppedFiles = (droppedFiles + files).distinctBy { it.absolutePath }
                            dtde.dropComplete(true)
                        } else {
                            dtde.dropComplete(false)
                        }
                    }.onFailure {
                        runCatching { dtde.dropComplete(false) }
                    }
                }
            }

            val childListener = object : ContainerAdapter() {
                override fun componentAdded(e: ContainerEvent) {
                    e.child?.let { installDropTargetRecursive(it, listener) }
                }
            }

            window.contentPane.addContainerListener(childListener)
            installDropTargetRecursive(window, listener)
            SwingUtilities.invokeLater { installDropTargetRecursive(window, listener) }

            onDispose {
                window.contentPane.removeContainerListener(childListener)
                clearDropTargetRecursive(window)
            }
        }

        KShareLiveDesktopApp(
            settings = settings,
            statsStore = statsStore,
            engine = engine,
            webServer = webServer,
            externalDroppedFiles = droppedFiles,
            onConsumeExternalDrop = { droppedFiles = emptyList() },
            onRegisterKeyHandler = { handler -> keyHandlerRef[0] = handler },
        )
    }
}
