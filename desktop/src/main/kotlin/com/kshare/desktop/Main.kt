package com.kshare.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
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
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import javax.imageio.ImageIO

private object KShareAppIconPainter : Painter() {
    override val intrinsicSize = Size(128f, 128f)

    override fun DrawScope.onDraw() {
        val s = size.minDimension
        drawCircle(color = Color(0xFF4F378B), radius = s * 0.48f, center = Offset(size.width / 2f, size.height / 2f))
        val inset = s * 0.24f
        val arcSize = Size(s - inset * 2f, s - inset * 2f)
        val stroke = Stroke(width = s * 0.095f, cap = StrokeCap.Round)
        drawArc(Color(0xFFEADDFF), 200f, 100f, false, Offset(inset, inset), arcSize, style = stroke)
        drawArc(Color(0xFFEADDFF), 20f, 100f, false, Offset(inset, inset), arcSize, style = stroke)
        drawCircle(Color(0xFFEADDFF), radius = s * 0.075f, center = Offset(size.width / 2f, size.height / 2f))
    }
}

private fun loadKShareAppIconPainter(): Painter {
    val bmp = runCatching {
        KShareAppIconPainter::class.java
            .getResourceAsStream("/installer/kshare.png")
            ?.use { ImageIO.read(it) }
            ?.toComposeImageBitmap()
    }.getOrNull()
    return if (bmp != null) BitmapPainter(bmp) else KShareAppIconPainter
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
    val appIcon = remember { loadKShareAppIconPainter() }

    var windowVisible by remember { mutableStateOf(true) }
    var droppedFiles by remember { mutableStateOf<List<File>>(emptyList()) }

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
                Item("Open K-Share", onClick = { windowVisible = true })
                Item("Open Downloads Folder", onClick = { DesktopOsActions.openFolder(settingsState.downloadDir) })
                Separator()
                Item("Exit", onClick = ::exitCompletely)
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
            if (ev.type == KeyEventType.KeyDown && ev.isCtrlPressed && ev.key == Key.V) {
                val pasted = DesktopOsActions.readClipboardFiles()
                if (pasted.isNotEmpty()) {
                    droppedFiles = pasted
                    true
                } else {
                    false
                }
            } else {
                false
            }
        },
    ) {
        DisposableEffect(window) {
            window.minimumSize = Dimension(960, 620)
            val listener = object : DropTargetAdapter() {
                override fun drop(dtde: DropTargetDropEvent) {
                    runCatching {
                        dtde.acceptDrop(DnDConstants.ACTION_COPY)
                        val transferable = dtde.transferable
                        if (transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                            val list = transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>
                            val files = list?.filterIsInstance<File>()?.filter { it.isFile }.orEmpty()
                            if (files.isNotEmpty()) {
                                droppedFiles = files
                            }
                            dtde.dropComplete(true)
                        } else {
                            dtde.dropComplete(false)
                        }
                    }.onFailure {
                        runCatching { dtde.dropComplete(false) }
                    }
                }
            }
            val target = DropTarget(window.contentPane, DnDConstants.ACTION_COPY, listener, true)
            window.contentPane.dropTarget = target
            onDispose {
                window.contentPane.dropTarget = null
            }
        }

        KShareLiveDesktopApp(
            settings = settings,
            statsStore = statsStore,
            engine = engine,
            webServer = webServer,
            externalDroppedFiles = droppedFiles,
            onConsumeExternalDrop = { droppedFiles = emptyList() },
        )
    }
}
