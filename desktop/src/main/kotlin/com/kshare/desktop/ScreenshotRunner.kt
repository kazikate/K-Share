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
        ShotSpec("06_send_scanning.png") { DesktopPreviewHost(DesktopTab.Send, sendDemo = SendDemoState.Scanning) },
        ShotSpec("07_stats.png") { DesktopPreviewHost(DesktopTab.Stats) },
        ShotSpec("08_settings_appearance.png") {
            DesktopPreviewHost(DesktopTab.Settings, initialSettingsTab = DesktopSettingsTab.Appearance)
        },
        ShotSpec("09_settings_transfer.png") {
            DesktopPreviewHost(DesktopTab.Settings, initialSettingsTab = DesktopSettingsTab.Transfer)
        },
        ShotSpec("10_settings_security.png") {
            DesktopPreviewHost(DesktopTab.Settings, initialSettingsTab = DesktopSettingsTab.Security)
        },
        ShotSpec("11_settings_identity.png") {
            DesktopPreviewHost(DesktopTab.Settings, initialSettingsTab = DesktopSettingsTab.Identity)
        },
        ShotSpec("12_settings_updates.png") {
            DesktopPreviewHost(DesktopTab.Settings, initialSettingsTab = DesktopSettingsTab.Updates)
        },
        ShotSpec("13_nav_expanded.png") { DesktopPreviewHost(DesktopTab.Receive, forceNavExpanded = true) },
        ShotSpec("14_web_qr.png") { DesktopPreviewHost(showWebQr = true) },
    )

    // Promo video mode: only the screens the video uses, rendered at 1920x1080.
    val promo = System.getenv("KSHARE_PROMO") == "1"
    val promoShots = setOf("01_receive.png", "03_send_selected.png", "05_send_transferring.png", "14_web_qr.png")
    val selected = if (promo) shots.filter { it.fileName in promoShots } else shots

    selected.forEach { spec ->
        val scene = ImageComposeScene(
            width = if (promo) 1920 else 1280,
            height = if (promo) 1080 else 720,
            density = Density(if (promo) 1.5f else 1f),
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
