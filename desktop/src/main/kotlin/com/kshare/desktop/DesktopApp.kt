package com.kshare.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class DesktopTab(val label: String, val icon: ImageVector) {
    Receive("Receive", Icons.Rounded.Download),
    Send("Send", Icons.Rounded.Upload),
    Stats("Stats", Icons.Rounded.BarChart),
    Settings("Settings", Icons.Rounded.Settings),
}

enum class SendDemoState {
    Empty,
    FilesSelected,
    Connecting,
    Transferring,
}

enum class DeviceKind { Phone, Watch, Tv }

data class DemoPeer(
    val id: String,
    val name: String,
    val subtitle: String,
    val kind: DeviceKind,
    val trusted: Boolean = true,
)

data class DemoFile(
    val name: String,
    val size: String,
    val isApk: Boolean = false,
    val isImage: Boolean = false,
    val progress: Float = 1f,
)

private val KShareDarkColors = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF2E1F52),
    primaryContainer = Color(0xFF47376E),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFF6B7D4),
    onSecondary = Color(0xFF471C32),
    secondaryContainer = Color(0xFF342D3F),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFF9B8D8),
    onTertiary = Color(0xFF471931),
    background = Color(0xFF0A090E),
    onBackground = Color(0xFFE8E2EE),
    surface = Color(0xFF14121A),
    onSurface = Color(0xFFE8E2EE),
    surfaceVariant = Color(0xFF211E2B),
    onSurfaceVariant = Color(0xFFB8B0C4),
    outline = Color(0xFF3B3548),
    error = Color(0xFFF2B8B5),
)

private val SurfaceCard = Color(0xFF16131D)
private val SurfaceCardElevated = Color(0xFF201C2A)

private val samplePeers = listOf(
    DemoPeer("watch7", "Kazikate's Watch7", "Wear OS • LAN", DeviceKind.Watch, trusted = true),
    DemoPeer("s25fe", "Kazikate's Galaxy", "Android Phone • LAN", DeviceKind.Phone, trusted = true),
    DemoPeer("tv", "Living Room TV", "Google TV • LAN", DeviceKind.Tv, trusted = true),
)

private val sampleReceivedFiles = listOf(
    DemoFile("wear-release.apk", "6.3 MB", isApk = true),
    DemoFile("IMG-20261222-WA0005.jpg", "109 KB", isImage = true),
    DemoFile("IMG-20261222-WA0002.jpg", "333 KB", isImage = true),
    DemoFile("KShare-Core-Logs.txt", "48 KB"),
    DemoFile("tv-debug-v2.apk", "14.2 MB", isApk = true),
    DemoFile("Screenshot_20261227.png", "1.4 MB", isImage = true),
)

private val sampleSelectedFiles = listOf(
    DemoFile("wear-debug-universal.apk", "8.4 MB", isApk = true, progress = 1f),
    DemoFile("app-tv-release.apk", "18.6 MB", isApk = true, progress = 0.72f),
    DemoFile("HybridTheory_Cover.png", "3.2 MB", isImage = true, progress = 0.25f),
    DemoFile("kshare_backup.zip", "142 MB", progress = 0f),
)

@Composable
fun DesktopPreviewHost(
    initialTab: DesktopTab = DesktopTab.Receive,
    sendDemo: SendDemoState = SendDemoState.Empty,
    droppedFileNames: List<String> = emptyList(),
) {
    MaterialTheme(colorScheme = KShareDarkColors) {
        KShareDesktopApp(
            initialTab = initialTab,
            initialSendState = if (droppedFileNames.isNotEmpty()) SendDemoState.FilesSelected else sendDemo,
            droppedFileNames = droppedFileNames,
        )
    }
}

@Composable
fun KShareDesktopApp(
    initialTab: DesktopTab = DesktopTab.Receive,
    initialSendState: SendDemoState = SendDemoState.Empty,
    droppedFileNames: List<String> = emptyList(),
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var sendState by remember(initialSendState) { mutableStateOf(initialSendState) }
    var selectedPeer by remember { mutableStateOf(samplePeers.first()) }
    var sendAndInstall by remember { mutableStateOf(true) }

    val activeFiles = remember(droppedFileNames) {
        if (droppedFileNames.isEmpty()) {
            sampleSelectedFiles
        } else {
            droppedFileNames.map {
                DemoFile(
                    name = it,
                    size = "Local file",
                    isApk = it.endsWith(".apk", ignoreCase = true),
                    isImage = it.endsWith(".png", true) || it.endsWith(".jpg", true),
                )
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingPillNavBar(
                selectedTab = selectedTab,
                onSelect = { selectedTab = it },
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                when (selectedTab) {
                    DesktopTab.Receive -> ReceiveScreen()
                    DesktopTab.Send -> SendScreen(
                        sendState = sendState,
                        selectedPeer = selectedPeer,
                        files = activeFiles,
                        sendAndInstall = sendAndInstall,
                        onToggleSendAndInstall = { sendAndInstall = it },
                        onSelectPeer = { selectedPeer = it },
                        onChangeState = { sendState = it },
                    )
                    DesktopTab.Stats -> StatsScreen()
                    DesktopTab.Settings -> SettingsScreen()
                }
            }
        }
    }
}

@Composable
private fun FloatingPillNavBar(
    selectedTab: DesktopTab,
    onSelect: (DesktopTab) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(36.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        tonalElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "K-Share",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            DesktopTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val bgColor = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Transparent
                }
                val iconTint = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(bgColor)
                        .clickable { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceiveScreen() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                ExpressiveDeviceBadge(
                    icon = Icons.Rounded.Computer,
                    size = 76.dp,
                    iconSize = 34.dp,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Ready to Receive",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Visible as: Kazikate's PC  •  LAN 192.168.1.42",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = {},
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Refresh")
                    }
                    FilledTonalButton(
                        onClick = {},
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Web / QR")
                    }
                    OutlinedButton(
                        onClick = {},
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Folder")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Recently Received",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${sampleReceivedFiles.size} files in Downloads/K-Share",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(sampleReceivedFiles) { file ->
                ReceivedFileCard(file)
            }
        }
    }
}

@Composable
private fun ReceivedFileCard(file: DemoFile) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceCardElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        file.isApk -> Icons.Rounded.Android
                        file.isImage -> Icons.Rounded.Image
                        else -> Icons.Rounded.InsertDriveFile
                    },
                    contentDescription = null,
                    tint = if (file.isApk) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = file.size,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FilledTonalButton(
                onClick = {},
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text("Open", fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun SendScreen(
    sendState: SendDemoState,
    selectedPeer: DemoPeer,
    files: List<DemoFile>,
    sendAndInstall: Boolean,
    onToggleSendAndInstall: (Boolean) -> Unit,
    onSelectPeer: (DemoPeer) -> Unit,
    onChangeState: (SendDemoState) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(28.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        ) {
            AnimatedContent(
                targetState = sendState,
                label = "send_stage",
            ) { stage ->
                when (stage) {
                    SendDemoState.Empty -> SendEmptyDropZone(
                        onPickFiles = { onChangeState(SendDemoState.FilesSelected) },
                    )
                    SendDemoState.FilesSelected -> SendFilesSelectedPane(
                        files = files,
                        selectedPeer = selectedPeer,
                        sendAndInstall = sendAndInstall,
                        onToggleSendAndInstall = onToggleSendAndInstall,
                        onClear = { onChangeState(SendDemoState.Empty) },
                        onSend = { onChangeState(SendDemoState.Connecting) },
                    )
                    SendDemoState.Connecting,
                    SendDemoState.Transferring,
                    -> SendActiveTransferPane(
                        peer = selectedPeer,
                        files = files,
                        isTransferring = stage == SendDemoState.Transferring,
                        onCancel = { onChangeState(SendDemoState.FilesSelected) },
                    )
                }
            }
        }

        NearbyDevicesBottomBar(
            peers = samplePeers,
            selectedPeer = selectedPeer,
            onSelectPeer = onSelectPeer,
        )
    }
}

@Composable
private fun SendEmptyDropZone(
    onPickFiles: () -> Unit,
) {
    val dashColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = dashColor,
                cornerRadius = CornerRadius(26.dp.toPx(), 26.dp.toPx()),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f),
                ),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
            }

            Text(
                text = "Drag and drop files or APKs here",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Or drop directly onto a device in the bar below for instant transfer",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPickFiles,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pick Files")
                }
                FilledTonalButton(
                    onClick = {},
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Paste Clipboard (Ctrl+V)")
                }
                OutlinedButton(
                    onClick = {},
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Web QR")
                }
            }
        }
    }
}

@Composable
private fun SendFilesSelectedPane(
    files: List<DemoFile>,
    selectedPeer: DemoPeer,
    sendAndInstall: Boolean,
    onToggleSendAndInstall: (Boolean) -> Unit,
    onClear: () -> Unit,
    onSend: () -> Unit,
) {
    val hasApk = files.any { it.isApk }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${files.size} items ready to send",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Target: ${selectedPeer.name} (${selectedPeer.subtitle})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (hasApk) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = SurfaceCardElevated,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Android,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text("Send & Install APK", style = MaterialTheme.typography.labelLarge)
                        Switch(checked = sendAndInstall, onCheckedChange = onToggleSendAndInstall)
                    }
                }
            }

            OutlinedButton(onClick = onClear, shape = RoundedCornerShape(50)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear")
            }

            Button(
                onClick = onSend,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Send Now")
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(files) { file ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceCardElevated,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                file.isApk -> Icons.Rounded.Android
                                file.isImage -> Icons.Rounded.Image
                                else -> Icons.Rounded.InsertDriveFile
                            },
                            contentDescription = null,
                            tint = if (file.isApk) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = file.size,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = {}) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SendActiveTransferPane(
    peer: DemoPeer,
    files: List<DemoFile>,
    isTransferring: Boolean,
    onCancel: () -> Unit,
) {
    val badgeSize by animateDpAsState(
        targetValue = if (isTransferring) 118.dp else 156.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "badge_size",
    )

    if (!isTransferring) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    ConnectingSpringRings(ringSize = 230.dp)
                    ExpressiveDeviceBadge(
                        icon = peer.kind.toIcon(),
                        size = badgeSize,
                        iconSize = 58.dp,
                    )
                }

                Text(
                    text = "Connecting to ${peer.name}...",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "KSL2 Handshake • Verification Code: 482 910",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )

                OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(50)) {
                    Text("Cancel")
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .width(300.dp)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(24.dp),
                color = SurfaceCardElevated,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    ExpressiveDeviceBadge(
                        icon = peer.kind.toIcon(),
                        size = badgeSize,
                        iconSize = 46.dp,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = peer.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Sending via V3E (3 streams)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "64.8 MB/s  •  4s left",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(50)) {
                        Text("Cancel Transfer")
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Sending Files (${files.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(files) { file ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceCardElevated,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    if (file.progress >= 1f) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Done",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    } else {
                                        Text(
                                            text = "${(file.progress * 100).toInt()}% • ${file.size}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { file.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyDevicesBottomBar(
    peers: List<DemoPeer>,
    selectedPeer: DemoPeer,
    onSelectPeer: (DemoPeer) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp),
        shape = RoundedCornerShape(26.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FilledTonalButton(
                onClick = {},
                modifier = Modifier.fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
            ) {
                Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Scan LAN")
            }

            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(peers) { peer ->
                    val selected = peer.id == selectedPeer.id
                    Surface(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clickable { onSelectPeer(peer) },
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else SurfaceCardElevated,
                        border = if (selected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExpressiveDeviceBadge(
                                icon = peer.kind.toIcon(),
                                size = 48.dp,
                                iconSize = 22.dp,
                            )
                            Column {
                                Text(
                                    text = peer.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = peer.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsScreen() {
    val days = listOf("Mon" to 0.14f, "Tue" to 0.78f, "Wed" to 0.28f, "Thu" to 0.20f, "Fri" to 0.42f, "Sat" to 0.94f, "Sun" to 0.16f)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Transfer Statistics",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "All-time desktop bridge summary",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {}, shape = RoundedCornerShape(50)) { Text("All") }
                FilledTonalButton(onClick = {}, shape = RoundedCornerShape(50)) { Text("Daily") }
                FilledTonalButton(
                    onClick = {},
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xFF4A1E24),
                        contentColor = Color(0xFFFFB4AB),
                    ),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StatMetricCard(
                title = "Data Transferred",
                value = "2.84 GB",
                subtitle = "114 transfers",
                containerColor = Color(0xFF3E3554),
                contentColor = Color(0xFFF3ECFF),
                modifier = Modifier.weight(1f),
            )
            StatMetricCard(
                title = "Average Speed",
                value = "48.2 MB/s",
                subtitle = "Peak: 92.4 MB/s (Ethernet)",
                containerColor = Color(0xFF2E293A),
                contentColor = Color(0xFFE8E2EE),
                modifier = Modifier.weight(1f),
            )
            StatMetricCard(
                title = "Success Rate",
                value = "%96",
                subtitle = "110 ✓  •  4 ✗",
                containerColor = Color(0xFFF6B7D4),
                contentColor = Color(0xFF3D1428),
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(0.6f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(26.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Last 7 Days",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        days.forEach { (day, ratio) ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(ratio)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (ratio > 0.7f) MaterialTheme.colorScheme.primary
                                            else SurfaceCardElevated,
                                        ),
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = day,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(0.4f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = RoundedCornerShape(26.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Device Breakdown",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        DeviceStatRow("Kazikate's Galaxy", "1.62 GB", 0.72f)
                        DeviceStatRow("Living Room TV", "940 MB", 0.48f)
                        DeviceStatRow("Kazikate's Watch7", "280 MB", 0.22f)
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.85f),
                    shape = RoundedCornerShape(26.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Saturday Summary",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "18 transfers • 920 MB total • 100% success",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "• wear-release.apk → Watch7",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "• app-tv-debug.apk → Living Room TV",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    title: String,
    value: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = contentColor.copy(alpha = 0.8f))
            Text(text = value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = contentColor)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = contentColor.copy(alpha = 0.75f))
        }
    }
}

@Composable
private fun DeviceStatRow(name: String, amount: String, progress: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(name, style = MaterialTheme.typography.bodyMedium)
            Text(amount, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(50)),
        )
    }
}

@Composable
private fun SettingsScreen() {
    var autoAcceptTrusted by remember { mutableStateOf(true) }
    var minimizeToTray by remember { mutableStateOf(true) }
    var sendAndInstallDefault by remember { mutableStateOf(true) }
    var fixedWebPort by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Desktop Settings",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(26.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Identity & Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    SettingInfoTile("Device Name", "Kazikate's PC")
                    SettingInfoTile("Download Folder", "C:\\Users\\Kazikate\\Downloads\\K-Share")
                    SettingToggleTile(
                        title = "Keep running in System Tray",
                        subtitle = "Stay discoverable on LAN when window is closed",
                        checked = minimizeToTray,
                        onCheckedChange = { minimizeToTray = it },
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(26.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Bridge & Protocol (V3E / KSL2)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    SettingToggleTile(
                        title = "Auto-accept from Trusted Devices",
                        subtitle = "Skip approval dialog for paired Watch, Phone, and TV",
                        checked = autoAcceptTrusted,
                        onCheckedChange = { autoAcceptTrusted = it },
                    )
                    SettingToggleTile(
                        title = "Send & Install APKs by default",
                        subtitle = "Trigger package installer on target Android / Wear / TV",
                        checked = sendAndInstallDefault,
                        onCheckedChange = { sendAndInstallDefault = it },
                    )
                    SettingToggleTile(
                        title = "Fixed Web Share Port (8080)",
                        subtitle = "Use a bookmarkable local URL for browser transfers",
                        checked = fixedWebPort,
                        onCheckedChange = { fixedWebPort = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingInfoTile(title: String, value: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceCardElevated,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SettingToggleTile(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceCardElevated,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun ExpressiveDeviceBadge(
    icon: ImageVector,
    size: Dp,
    iconSize: Dp,
) {
    val badgeColor = Color(0xFF4C3F69)
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val baseR = this.size.minDimension * 0.44f
            val amp = this.size.minDimension * 0.055f
            val lobes = 10
            val steps = 120
            val path = Path()
            for (i in 0..steps) {
                val theta = (2.0 * PI * i) / steps
                val r = baseR + amp * cos(lobes * theta).toFloat()
                val x = cx + r * cos(theta).toFloat()
                val y = cy + r * sin(theta).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = badgeColor)
        }

        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFFE6DCFA),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun ConnectingSpringRings(ringSize: Dp) {
    val ringColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.size(ringSize)) {
        drawCircle(
            color = ringColor.copy(alpha = 0.24f),
            radius = size.minDimension * 0.48f,
            style = Stroke(width = 3.dp.toPx()),
        )
        drawCircle(
            color = ringColor.copy(alpha = 0.42f),
            radius = size.minDimension * 0.39f,
            style = Stroke(
                width = 3.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(24f, 16f), 0f),
            ),
        )
    }
}

private fun DeviceKind.toIcon(): ImageVector = when (this) {
    DeviceKind.Phone -> Icons.Rounded.Smartphone
    DeviceKind.Watch -> Icons.Rounded.Watch
    DeviceKind.Tv -> Icons.Rounded.Tv
}
