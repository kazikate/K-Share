package com.kshare.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDropEvent
import java.io.File

fun main() = application {
    val windowState = rememberWindowState(size = DpSize(1280.dp, 720.dp))
    val droppedFiles = remember { mutableStateListOf<String>() }

    Window(
        onCloseRequest = ::exitApplication,
        title = "K-Share Desktop",
        state = windowState,
    ) {
        LaunchedEffect(window) {
            window.contentPane.dropTarget = object : DropTarget() {
                @Suppress("UNCHECKED_CAST")
                override fun drop(evt: DropTargetDropEvent) {
                    try {
                        evt.acceptDrop(DnDConstants.ACTION_COPY)
                        val files = evt.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                        if (!files.isNullOrEmpty()) {
                            droppedFiles.clear()
                            droppedFiles.addAll(files.map { it.name })
                        }
                        evt.dropComplete(true)
                    } catch (_: Exception) {
                        evt.dropComplete(false)
                    }
                }
            }
        }

        DesktopPreviewHost(
            initialTab = if (droppedFiles.isNotEmpty()) DesktopTab.Send else DesktopTab.Receive,
            droppedFileNames = droppedFiles.toList(),
        )
    }
}
