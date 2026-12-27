@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.kshare.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

private data class ShotSpec(
    val fileName: String,
    val content: @Composable () -> Unit,
)

fun main(args: Array<String>) {
    val outDir = File(args.firstOrNull() ?: "build/screenshots").apply { mkdirs() }

    val shots = listOf(
        ShotSpec("01_receive.png") { DesktopPreviewHost(DesktopTab.Receive) },
        ShotSpec("02_send_empty.png") { DesktopPreviewHost(DesktopTab.Send, sendDemo = SendDemoState.Empty) },
        ShotSpec("03_send_selected.png") { DesktopPreviewHost(DesktopTab.Send, sendDemo = SendDemoState.FilesSelected) },
        ShotSpec("04_send_connecting.png") { DesktopPreviewHost(DesktopTab.Send, sendDemo = SendDemoState.Connecting) },
        ShotSpec("05_send_transferring.png") { DesktopPreviewHost(DesktopTab.Send, sendDemo = SendDemoState.Transferring) },
        ShotSpec("06_stats.png") { DesktopPreviewHost(DesktopTab.Stats) },
        ShotSpec("07_settings.png") { DesktopPreviewHost(DesktopTab.Settings) },
        ShotSpec("08_nav_expanded.png") { DesktopPreviewHost(DesktopTab.Receive, forceNavExpanded = true) },
    )

    shots.forEach { spec ->
        val scene = ImageComposeScene(
            width = 1280,
            height = 720,
            density = Density(1f),
            content = spec.content,
        )
        try {
            scene.render(nanoTime = 0L)
            val image = scene.render(nanoTime = 600_000_000L)
            val pngBytes = image.encodeToData(EncodedImageFormat.PNG)?.bytes
                ?: error("PNG encode failed: ${spec.fileName}")
            File(outDir, spec.fileName).writeBytes(pngBytes)
            println("Saved: ${spec.fileName}")
        } finally {
            scene.close()
        }
    }
}
