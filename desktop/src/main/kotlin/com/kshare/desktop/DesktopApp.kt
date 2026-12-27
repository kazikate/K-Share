package com.kshare.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI

enum class DesktopTab(val label: String) {
    Receive("Receive"),
    Send("Send"),
    Stats("Stats"),
    Settings("Settings"),
}

enum class SendDemoState {
    Empty,
    FilesSelected,
    Scanning,
    Connecting,
    Transferring,
}

enum class DesktopSettingsTab(val label: String, val icon: ImageVector) {
    Appearance("Appearance", Icons.Filled.Star),
    Transfer("Transfer", Icons.Filled.Settings),
    Security("Security", Icons.Filled.Lock),
    Identity("Device Identity", Icons.Filled.Edit),
    Updates("Updates & About", Icons.Filled.Info),
}

enum class DeviceKind { Phone, Watch, Tv }

data class DemoPeer(
    val id: String,
    val name: String,
    val subtitle: String,
    val kind: DeviceKind,
)

data class DemoFile(
    val name: String,
    val size: String,
    val isApk: Boolean = false,
    val isImage: Boolean = false,
    val progress: Float = 1f,
)

private enum class SegmentPos { Single, Top, Middle, Bottom }

private val KShareAmoledDarkScheme = darkColorScheme().copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
)

private val ExpressiveGreenContainer = Color(0xFF0B5128)
private val ExpressiveOnGreen = Color(0xFFB7F5C0)

private val samplePeers = listOf(
    DemoPeer("watch7", "Kazikate's Watch7", "Wear OS", DeviceKind.Watch),
    DemoPeer("s25fe", "Kazikate's Galaxy", "Android Phone", DeviceKind.Phone),
    DemoPeer("tv", "Living Room TV", "Android TV", DeviceKind.Tv),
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
    DemoFile("app-tv-release.apk", "18.6 MB", isApk = true, progress = 0.74f),
    DemoFile("HybridTheory_Cover.png", "3.2 MB", isImage = true, progress = 0.42f),
    DemoFile("kshare_backup.zip", "142 MB", progress = 0.18f),
)

@Composable
fun DesktopPreviewHost(
    initialTab: DesktopTab = DesktopTab.Receive,
    sendDemo: SendDemoState = SendDemoState.Empty,
    initialSettingsTab: DesktopSettingsTab = DesktopSettingsTab.Appearance,
    droppedFileNames: List<String> = emptyList(),
    forceNavExpanded: Boolean = false,
) {
    MaterialTheme(colorScheme = KShareAmoledDarkScheme) {
        KShareDesktopApp(
            initialTab = initialTab,
            initialSendState = if (droppedFileNames.isNotEmpty()) SendDemoState.FilesSelected else sendDemo,
            initialSettingsTab = initialSettingsTab,
            droppedFileNames = droppedFileNames,
            forceNavExpanded = forceNavExpanded,
        )
    }
}

@Composable
fun KShareDesktopApp(
    initialTab: DesktopTab = DesktopTab.Receive,
    initialSendState: SendDemoState = SendDemoState.Empty,
    initialSettingsTab: DesktopSettingsTab = DesktopSettingsTab.Appearance,
    droppedFileNames: List<String> = emptyList(),
    forceNavExpanded: Boolean = false,
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var sendState by remember(initialSendState) { mutableStateOf(initialSendState) }
    var selectedPeer by remember { mutableStateOf(samplePeers.first()) }
    var paused by remember { mutableStateOf(false) }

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

    val spinTransition = rememberInfiniteTransition(label = "globalSpin")
    val badgeSpin by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 22_000, easing = LinearEasing)),
        label = "badgeSpin",
    )
    val wavePhase by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 1400, easing = LinearEasing)),
        label = "wavePhase",
    )
    val ringRotation by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2200, easing = LinearEasing)),
        label = "ringRotation",
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingExpandablePillNavBar(
                selectedTab = selectedTab,
                deviceName = "Kazikate's PC",
                badgeSpin = badgeSpin,
                forceExpanded = forceNavExpanded,
                onSelect = { selectedTab = it },
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                when (selectedTab) {
                    DesktopTab.Receive -> ReceiveScreen(badgeSpin = badgeSpin)
                    DesktopTab.Send -> SendScreen(
                        sendState = sendState,
                        selectedPeer = selectedPeer,
                        files = activeFiles,
                        badgeSpin = badgeSpin,
                        wavePhase = wavePhase,
                        ringRotation = ringRotation,
                        paused = paused,
                        onTogglePause = { paused = !paused },
                        onSelectPeer = { selectedPeer = it },
                        onChangeState = { sendState = it },
                    )
                    DesktopTab.Stats -> StatsScreen()
                    DesktopTab.Settings -> SettingsScreen(
                        initialTab = initialSettingsTab,
                        badgeSpin = badgeSpin,
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingExpandablePillNavBar(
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

    Surface(
        shape = RoundedCornerShape(34.dp),
        color = scheme.surfaceContainerLow,
        modifier = Modifier
            .width(railWidth)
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
            selected -> scheme.onPrimaryContainer
            itemHovered -> scheme.onPrimaryContainer
            else -> scheme.onSurfaceVariant
        },
        label = "navItemTint",
    )

    Surface(
        shape = CircleShape,
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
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
                DesktopTab.Settings -> Icon(Icons.Filled.Settings, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Text(
                text = tab.label,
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
private fun ReceiveScreen(badgeSpin: Float) {
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Box(Modifier.size(82.dp), contentAlignment = Alignment.Center) {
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
                    DesktopGlyph(48.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Ready to Receive",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "Visible as: Kazikate's PC  •  LAN 192.168.1.42",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = {},
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Refresh")
                    }
                    FilledTonalButton(
                        onClick = {},
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    ) {
                        QrCodeGlyph(18.dp, scheme.onPrimaryContainer)
                        Spacer(Modifier.width(8.dp))
                        Text("Web / Browser QR")
                    }
                    OutlinedButton(
                        onClick = {},
                        shape = CircleShape,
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Recently Received",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
            )
            Text(
                text = "${sampleReceivedFiles.size} files in Downloads/K-Share",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(sampleReceivedFiles) { file ->
                ReceivedFileCard(file)
            }
        }
    }
}

@Composable
private fun ReceivedFileCard(file: DemoFile) {
    val scheme = MaterialTheme.colorScheme
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()

    val cardBg by animateColorAsState(
        targetValue = if (hovered) scheme.primaryContainer else scheme.surfaceContainerLow,
        label = "recvCardBg",
    )
    val tint = if (hovered) scheme.onPrimaryContainer else scheme.onSurface

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        modifier = Modifier
            .hoverable(hoverSource)
            .clickable {},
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
                    .background(if (hovered) scheme.primary else scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        file.isApk -> Icons.Rounded.Android
                        file.isImage -> Icons.Rounded.Image
                        else -> Icons.Rounded.InsertDriveFile
                    },
                    contentDescription = null,
                    tint = if (hovered) scheme.onPrimary else scheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = file.size,
                    style = MaterialTheme.typography.bodySmall,
                    color = tint.copy(alpha = 0.75f),
                )
            }

            Surface(
                shape = CircleShape,
                color = if (hovered) scheme.primary else scheme.secondaryContainer,
            ) {
                Text(
                    text = "Open",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (hovered) scheme.onPrimary else scheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SendScreen(
    sendState: SendDemoState,
    selectedPeer: DemoPeer,
    files: List<DemoFile>,
    badgeSpin: Float,
    wavePhase: Float,
    ringRotation: Float,
    paused: Boolean,
    onTogglePause: () -> Unit,
    onSelectPeer: (DemoPeer) -> Unit,
    onChangeState: (SendDemoState) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
        ) {
            AnimatedContent(
                targetState = sendState,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.78f, stiffness = 360f), initialScale = 0.94f)) togetherWith
                        (fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.96f))
                },
                label = "send_stage",
            ) { stage ->
                when (stage) {
                    SendDemoState.Empty -> SendEmptyDropZone(
                        badgeSpin = badgeSpin,
                        onPickFiles = { onChangeState(SendDemoState.FilesSelected) },
                    )
                    SendDemoState.FilesSelected -> SendFilesSelectedPane(
                        files = files,
                        selectedPeer = selectedPeer,
                        onClear = { onChangeState(SendDemoState.Empty) },
                        onSend = { onChangeState(SendDemoState.Connecting) },
                    )
                    SendDemoState.Scanning -> SendScanningPane(
                        wavePhase = wavePhase,
                        ringRotation = ringRotation,
                        onStop = { onChangeState(SendDemoState.Empty) },
                    )
                    SendDemoState.Connecting,
                    SendDemoState.Transferring,
                    -> SendActiveTransferPane(
                        peer = selectedPeer,
                        files = files,
                        isTransferring = stage == SendDemoState.Transferring,
                        badgeSpin = badgeSpin,
                        wavePhase = wavePhase,
                        ringRotation = ringRotation,
                        paused = paused,
                        onTogglePause = onTogglePause,
                        onCancel = { onChangeState(SendDemoState.FilesSelected) },
                    )
                }
            }
        }

        NearbyDevicesBottomBar(
            peers = samplePeers,
            selectedPeer = selectedPeer,
            scanning = sendState == SendDemoState.Scanning,
            badgeSpin = badgeSpin,
            wavePhase = wavePhase,
            ringRotation = ringRotation,
            onScanToggle = {
                onChangeState(
                    if (sendState == SendDemoState.Scanning) SendDemoState.Empty else SendDemoState.Scanning,
                )
            },
            onSelectPeer = onSelectPeer,
        )
    }
}

@Composable
private fun SendEmptyDropZone(
    badgeSpin: Float,
    onPickFiles: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dashColor = scheme.primary.copy(alpha = 0.42f)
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
            Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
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
                Icon(
                    imageVector = Icons.Rounded.CloudUpload,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp),
                )
            }

            Text(
                text = "Drag & Drop files here",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Text(
                text = "Or drop directly onto a device in the bar below for instant transfer",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPickFiles,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pick Files")
                }
                FilledTonalButton(
                    onClick = {},
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.tertiaryContainer,
                        contentColor = scheme.onTertiaryContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Paste Clipboard (Ctrl+V)")
                }
                FilledTonalButton(
                    onClick = {},
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    QrCodeGlyph(18.dp, scheme.onSecondaryContainer)
                    Spacer(Modifier.width(8.dp))
                    Text("Web QR")
                }
            }
        }
    }
}

@Composable
private fun SendScanningPane(
    wavePhase: Float,
    ringRotation: Float,
    onStop: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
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
            MorphingLoadingIndicator(
                color = scheme.primary,
                containerColor = scheme.primaryContainer,
                phase = wavePhase,
                rotationDeg = ringRotation,
                modifier = Modifier.size(152.dp),
            )
            Text(
                text = "Searching devices…",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Text(
                text = "Listening for K-Share peers on local network (LAN / Ethernet)",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            FilledTonalButton(
                onClick = onStop,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                ),
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Stop Scanning")
            }
        }
    }
}

@Composable
private fun SendFilesSelectedPane(
    files: List<DemoFile>,
    selectedPeer: DemoPeer,
    onClear: () -> Unit,
    onSend: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Selected Files (${files.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = "Target: ${selectedPeer.name} (${selectedPeer.subtitle})",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            FilledTonalButton(
                onClick = onClear,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                ),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear")
            }

            Button(
                onClick = onSend,
                shape = CircleShape,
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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(files) { file ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = scheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = when {
                                    file.isApk -> Icons.Rounded.Android
                                    file.isImage -> Icons.Rounded.Image
                                    else -> Icons.Rounded.InsertDriveFile
                                },
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = file.size,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        MaterialCancelIconButton(onClick = {})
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
    badgeSpin: Float,
    wavePhase: Float,
    ringRotation: Float,
    paused: Boolean,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val overallProgress = remember(files) {
        if (files.isEmpty()) 0f else (files.sumOf { it.progress.toDouble() } / files.size).toFloat().coerceIn(0f, 1f)
    }

    if (!isTransferring) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier.size(196.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularWavyProgressRing(
                        progress = null,
                        wavePhase = wavePhase,
                        rotationDeg = ringRotation,
                        activeColor = scheme.primary,
                        trackColor = scheme.secondaryContainer,
                        strokeWidth = 6.dp,
                        modifier = Modifier.size(192.dp),
                    )
                    PeerCookieBadge(
                        kind = peer.kind,
                        size = 136.dp,
                        badgeSpin = badgeSpin,
                        badgeBg = scheme.primaryContainer,
                        glyphTint = scheme.onPrimaryContainer,
                    )
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = peer.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Connecting…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = CircleShape,
                    color = scheme.secondaryContainer,
                ) {
                    Text(
                        text = "482 910",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 3.sp,
                        ),
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Verify this code matches the other device",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(18.dp))

                FilledTonalButton(
                    onClick = onCancel,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                    ),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cancel")
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(22.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .width(310.dp)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier.size(172.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularWavyProgressRing(
                            progress = overallProgress,
                            wavePhase = wavePhase,
                            rotationDeg = 0f,
                            activeColor = scheme.primary,
                            trackColor = scheme.secondaryContainer,
                            strokeWidth = 6.dp,
                            modifier = Modifier.size(168.dp),
                        )
                        PeerCookieBadge(
                            kind = peer.kind,
                            size = 118.dp,
                            badgeSpin = badgeSpin,
                            badgeBg = scheme.primaryContainer,
                            glyphTint = scheme.onPrimaryContainer,
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = peer.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Overall Progress · %${(overallProgress * 100).toInt()}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "64.8 MB/s  •  V3E (3 streams)",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(18.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = onTogglePause,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.primaryContainer,
                                contentColor = scheme.onPrimaryContainer,
                            ),
                        ) {
                            if (paused) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            } else {
                                PauseGlyph(16.dp, scheme.onPrimaryContainer)
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (paused) "Resume" else "Pause")
                        }
                        FilledTonalButton(
                            onClick = onCancel,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                            ),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val doneCount = files.count { it.progress >= 1f }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (paused) "Transfer Paused" else "Sending Files",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "$doneCount / ${files.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(files) { file ->
                        val finished = file.progress >= 1f
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = scheme.surfaceContainerHigh,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (finished) {
                                        ExpressiveCheckBadge(badgeSpin = badgeSpin)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (finished) "${file.size} · Completed" else "${file.size} · %${(file.progress * 100).toInt()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (finished) ExpressiveOnGreen.copy(alpha = 0.85f) else scheme.onSurfaceVariant,
                                        )
                                    }
                                    if (!finished) {
                                        MaterialCancelIconButton(onClick = {})
                                    }
                                }
                                if (!finished) {
                                    LinearWavyProgressBar(
                                        progress = file.progress,
                                        wavePhase = wavePhase,
                                        activeColor = scheme.primary,
                                        trackColor = scheme.secondaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveCheckBadge(badgeSpin: Float) {
    val pop = remember { Animatable(0.7f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1.12f, spring(dampingRatio = 0.42f, stiffness = 520f))
        pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 420f))
    }
    Box(
        modifier = Modifier
            .size(38.dp)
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
            contentDescription = "Completed",
            tint = ExpressiveOnGreen,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun MaterialCancelIconButton(onClick: () -> Unit) {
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
            .size(36.dp)
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Remove",
                tint = fg,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun NearbyDevicesBottomBar(
    peers: List<DemoPeer>,
    selectedPeer: DemoPeer,
    scanning: Boolean,
    badgeSpin: Float,
    wavePhase: Float,
    ringRotation: Float,
    onScanToggle: () -> Unit,
    onSelectPeer: (DemoPeer) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(102.dp),
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalButton(
                onClick = onScanToggle,
                modifier = Modifier.fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (scanning) scheme.primaryContainer else scheme.secondaryContainer,
                    contentColor = if (scanning) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = 18.dp),
            ) {
                if (scanning) {
                    MorphingLoadingIndicator(
                        color = scheme.primary,
                        containerColor = scheme.primary.copy(alpha = 0.18f),
                        phase = wavePhase,
                        rotationDeg = ringRotation,
                        modifier = Modifier.size(26.dp),
                    )
                } else {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (scanning) "Scanning…" else "Scan")
            }

            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(peers) { peer ->
                    DesktopPeerCard(
                        peer = peer,
                        selected = peer.id == selectedPeer.id,
                        badgeSpin = badgeSpin,
                        onClick = { onSelectPeer(peer) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopPeerCard(
    peer: DemoPeer,
    selected: Boolean,
    badgeSpin: Float,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val highlighted = selected || hovered

    val cardBg by animateColorAsState(
        targetValue = if (highlighted) scheme.primaryContainer else scheme.surfaceContainerHigh,
        label = "peerCardBg",
    )
    val badgeBg by animateColorAsState(
        targetValue = if (highlighted) scheme.primary else scheme.primaryContainer,
        label = "peerBadgeBg",
    )
    val glyphTint by animateColorAsState(
        targetValue = if (highlighted) scheme.onPrimary else scheme.onPrimaryContainer,
        label = "peerGlyphTint",
    )
    val textTint = if (highlighted) scheme.onPrimaryContainer else scheme.onSurface

    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        border = if (selected) BorderStroke(1.5.dp, scheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PeerCookieBadge(
                kind = peer.kind,
                size = 50.dp,
                badgeSpin = badgeSpin,
                badgeBg = badgeBg,
                glyphTint = glyphTint,
            )
            Column {
                Text(
                    text = peer.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = textTint,
                )
                Text(
                    text = peer.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = textTint.copy(alpha = 0.78f),
                )
            }
        }
    }
}

@Composable
private fun PeerCookieBadge(
    kind: DeviceKind,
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
        when (kind) {
            DeviceKind.Watch -> WatchGlyph(size * 0.76f, glyphTint, badgeBg)
            DeviceKind.Tv -> TvGlyph(size * 0.56f, glyphTint, badgeBg)
            DeviceKind.Phone -> PhoneGlyph(size * 0.68f, glyphTint, badgeBg)
        }
    }
}

@Composable
private fun StatsScreen() {
    val scheme = MaterialTheme.colorScheme
    val days = listOf("Mon" to 0.14f, "Tue" to 0.78f, "Wed" to 0.28f, "Thu" to 0.20f, "Fri" to 0.42f, "Sat" to 0.94f, "Sun" to 0.16f)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Transfer Statistics",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = "All-time summary",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {}, shape = CircleShape) { Text("All") }
                FilledTonalButton(
                    onClick = {},
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.surfaceContainerHigh,
                        contentColor = scheme.onSurface,
                    ),
                ) { Text("Daily") }
                FilledTonalButton(
                    onClick = {},
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                    ),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatMetricCard(
                title = "Data Transferred",
                value = "2.84 GB",
                subtitle = "114 transfers",
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            StatMetricCard(
                title = "Average Speed",
                value = "48.2 MB/s",
                subtitle = "Peak: 92.4 MB/s (Ethernet)",
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            StatMetricCard(
                title = "Success Rate",
                value = "%96",
                subtitle = "110 ✓ · 4 ✕",
                containerColor = scheme.tertiaryContainer,
                contentColor = scheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(0.6f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(26.dp),
                color = scheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Last 7 Days (Select a day for details)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        days.forEach { (day, ratio) ->
                            val barColor = lerp(scheme.primaryContainer.copy(alpha = 0.55f), scheme.primary, ratio)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.72f)
                                        .fillMaxHeight(ratio)
                                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                                        .background(barColor),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = day,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurfaceVariant,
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Device Breakdown",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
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
                    color = scheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Saturday Summary",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "18 transfers · 920 MB total · 100% success",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Text("• wear-release.apk → Watch7", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                        Text("• app-tv-debug.apk → Living Room TV", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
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
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.labelMedium, color = contentColor.copy(alpha = 0.85f))
            Text(text = value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = contentColor)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = contentColor.copy(alpha = 0.78f))
        }
    }
}

@Composable
private fun DeviceStatRow(name: String, amount: String, progress: Float) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(name, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
            Text(amount, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape),
        )
    }
}

@Composable
private fun SettingsScreen(
    initialTab: DesktopSettingsTab,
    badgeSpin: Float,
) {
    val scheme = MaterialTheme.colorScheme
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var themeMode by remember { mutableIntStateOf(2) }
    var amoledBlack by remember { mutableStateOf(true) }
    var parallelEnabled by remember { mutableStateOf(true) }
    var statsEnabled by remember { mutableStateOf(true) }
    var minimizeToTray by remember { mutableStateOf(true) }
    var autoAccept by remember { mutableStateOf(false) }
    var autoUpdate by remember { mutableStateOf(true) }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .width(220.dp)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )

                DesktopSettingsTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val hoverSource = remember { MutableInteractionSource() }
                    val hovered by hoverSource.collectIsHoveredAsState()
                    val bg = when {
                        selected && hovered -> scheme.primary
                        selected -> scheme.primaryContainer
                        hovered -> scheme.primaryContainer.copy(alpha = 0.55f)
                        else -> Color.Transparent
                    }
                    val tint = when {
                        selected && hovered -> scheme.onPrimary
                        selected || hovered -> scheme.onPrimaryContainer
                        else -> scheme.onSurfaceVariant
                    }
                    Surface(
                        shape = CircleShape,
                        color = bg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .hoverable(hoverSource)
                            .clickable { activeTab = tab },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected || hovered) FontWeight.SemiBold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            when (activeTab) {
                DesktopSettingsTab.Appearance -> {
                    Surface(
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Theme",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            DesktopExpressiveThemePicker(
                                labels = listOf("System", "Light", "Dark"),
                                selectedIndex = themeMode,
                                onSelect = { themeMode = it },
                            )
                        }
                    }
                    DesktopStackToggleRow(
                        pos = SegmentPos.Bottom,
                        title = "AMOLED Black",
                        subtitle = "Use pure black background in dark theme",
                        checked = amoledBlack,
                        onToggle = { amoledBlack = !amoledBlack },
                    )
                }

                DesktopSettingsTab.Transfer -> {
                    DesktopStackToggleRow(
                        pos = SegmentPos.Top,
                        title = "Parallel LAN transfers",
                        subtitle = "Maximum Wi-Fi / Ethernet speed with 3 TCP streams",
                        checked = parallelEnabled,
                        onToggle = { parallelEnabled = !parallelEnabled },
                    )
                    DesktopStackToggleRow(
                        pos = SegmentPos.Middle,
                        title = "Keep running in System Tray",
                        subtitle = "Stay discoverable on LAN when the window is closed",
                        checked = minimizeToTray,
                        onToggle = { minimizeToTray = !minimizeToTray },
                    )
                    DesktopStackToggleRow(
                        pos = SegmentPos.Middle,
                        title = "Transfer Statistics",
                        subtitle = "Track data volume, speed & success rate",
                        checked = statsEnabled,
                        onToggle = { statsEnabled = !statsEnabled },
                    )
                    DesktopStackActionRow(
                        pos = SegmentPos.Bottom,
                        title = "Download Folder",
                        subtitle = "C:\\Users\\Kazikate\\Downloads\\K-Share",
                        icon = Icons.Rounded.FolderOpen,
                        onClick = {},
                    )
                }

                DesktopSettingsTab.Security -> {
                    DesktopStackToggleRow(
                        pos = SegmentPos.Top,
                        title = "Auto-accept incoming transfers",
                        subtitle = "Accept files from paired devices without asking",
                        checked = autoAccept,
                        onToggle = { autoAccept = !autoAccept },
                    )
                    Surface(
                        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Trusted Devices",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = "No trusted devices yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                DesktopSettingsTab.Identity -> {
                    DesktopStackActionRow(
                        pos = SegmentPos.Single,
                        title = "Device Name",
                        subtitle = "Kazikate's PC",
                        icon = Icons.Filled.Edit,
                        onClick = {},
                    )
                }

                DesktopSettingsTab.Updates -> {
                    DesktopAboutHeroCard(badgeSpin = badgeSpin)
                    Spacer(Modifier.height(6.dp))
                    DesktopStackToggleRow(
                        pos = SegmentPos.Single,
                        title = "Automatic Update Checks",
                        subtitle = "Check once a day for new K-Share Desktop releases",
                        checked = autoUpdate,
                        onToggle = { autoUpdate = !autoUpdate },
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopExpressiveThemePicker(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = selectedIndex == index
            val startR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == 0 -> 20.dp
                    else -> 8.dp
                },
                label = "themeStartR",
            )
            val endR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == labels.lastIndex -> 20.dp
                    else -> 8.dp
                },
                label = "themeEndR",
            )
            val shape = RoundedCornerShape(
                topStart = startR,
                bottomStart = startR,
                topEnd = endR,
                bottomEnd = endR,
            )
            val fg = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
            Surface(
                shape = shape,
                color = if (selected) scheme.primary else scheme.surfaceContainerHighest,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clickable { onSelect(index) },
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedVisibility(
                        visible = selected,
                        enter = fadeIn() + expandHorizontally(),
                        exit = fadeOut() + shrinkHorizontally(),
                    ) {
                        Row {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = fg,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopStackToggleRow(
    pos: SegmentPos,
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val topR by animateDpAsState(
        targetValue = if (checked || pos == SegmentPos.Single || pos == SegmentPos.Top) 24.dp else 6.dp,
        label = "stackTopR",
    )
    val botR by animateDpAsState(
        targetValue = if (checked || pos == SegmentPos.Single || pos == SegmentPos.Bottom) 24.dp else 6.dp,
        label = "stackBotR",
    )
    val shape = RoundedCornerShape(topStart = topR, topEnd = topR, bottomStart = botR, bottomEnd = botR)

    Surface(
        shape = shape,
        color = scheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                thumbContent = {
                    Icon(
                        imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        }
    }
}

@Composable
private fun DesktopStackActionRow(
    pos: SegmentPos,
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val topR = if (pos == SegmentPos.Single || pos == SegmentPos.Top) 24.dp else 6.dp
    val botR = if (pos == SegmentPos.Single || pos == SegmentPos.Bottom) 24.dp else 6.dp
    val shape = RoundedCornerShape(topStart = topR, topEnd = topR, bottomStart = botR, bottomEnd = botR)

    Surface(
        shape = shape,
        color = scheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Icon(icon, contentDescription = null, tint = scheme.primary)
        }
    }
}

@Composable
private fun DesktopAboutHeroCard(badgeSpin: Float) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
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
                KShareLogoGlyph(38.dp, scheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "K-Share Desktop",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                        Text(
                            text = "v1.0.0",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    text = "Fast, encrypted local file sharing across Phone, Watch, TV and PC",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = "© 2026 kazikate",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                )
            }
        }
    }
}
