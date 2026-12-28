package com.kshare.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import com.kshare.desktop.net.DesktopEngine
import com.kshare.desktop.net.DesktopListenEndpoint
import com.kshare.desktop.net.DesktopSettings
import com.kshare.desktop.net.DesktopSettingsState
import com.kshare.desktop.net.DesktopStatsSnapshot
import com.kshare.desktop.net.DesktopStatsStore
import com.kshare.desktop.net.DesktopWebServer
import com.kshare.desktop.net.LanPeer
import com.kshare.desktop.net.PeerDeviceType
import com.kshare.desktop.net.RecentTransferLog
import com.kshare.desktop.net.ReceivedFile
import com.kshare.desktop.net.ShareStage
import com.kshare.desktop.net.ShareState
import com.kshare.desktop.net.StatsBucket
import com.kshare.desktop.net.TransferItem
import com.kshare.desktop.net.WebAccessClient
import com.kshare.desktop.net.WebAccessStatus
import com.kshare.desktop.net.WebQrConfig
import com.kshare.desktop.net.WebQrState
import com.kshare.desktop.net.WebReceivedItem
import com.kshare.desktop.ui.DesktopIncomingOverlay
import com.kshare.desktop.ui.DesktopOsActions
import com.kshare.desktop.ui.FloatingExpandablePillNavBar
import com.kshare.desktop.ui.ReceiveScreen
import com.kshare.desktop.ui.SendScreen
import com.kshare.desktop.ui.SettingsScreen
import com.kshare.desktop.ui.StatsScreen
import com.kshare.desktop.ui.WebQrScreen
import java.io.File
import java.time.LocalDate
import kotlin.math.PI

enum class DesktopTab(val label: String) {
    Receive("Receive"),
    Send("Send"),
    Stats("Stats"),
    Settings("Settings"),
    ;

    @Composable
    fun localizedLabel(): String = when (this) {
        Receive -> dt("Al", "Receive")
        Send -> dt("Gönder", "Send")
        Stats -> dt("İstatistikler", "Stats")
        Settings -> dt("Ayarlar", "Settings")
    }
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
    ;

    @Composable
    fun localizedLabel(): String = when (this) {
        Appearance -> dt("Görünüm", "Appearance")
        Transfer -> dt("Aktarım", "Transfer")
        Security -> dt("Güvenlik", "Security")
        Identity -> dt("Cihaz Kimliği", "Device Identity")
        Updates -> dt("Güncellemeler ve Hakkında", "Updates & About")
    }
}

@Composable
private fun KShareDesktopTheme(
    themeMode: Int,
    amoledBlack: Boolean,
    languageMode: Int = DesktopSettings.LANG_SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        DesktopSettings.THEME_LIGHT -> false
        DesktopSettings.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = if (dark && amoledBlack) {
        base.copy(background = Color.Black, surface = Color.Black, surfaceDim = Color.Black)
    } else {
        base
    }
    val isTr = DesktopI18n.isTurkish(languageMode)
    CompositionLocalProvider(LocalDesktopIsTr provides isTr) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

@Composable
fun KShareLiveDesktopApp(
    settings: DesktopSettings,
    statsStore: DesktopStatsStore,
    engine: DesktopEngine,
    webServer: DesktopWebServer,
    externalDroppedFiles: List<File>,
    onConsumeExternalDrop: () -> Unit,
    onRegisterKeyHandler: (((Key) -> Boolean)?) -> Unit = {},
) {
    val settingsState by settings.state.collectAsState()
    val statsSnapshot by statsStore.snapshot.collectAsState()
    val shareState by engine.state.collectAsState()
    val endpoint by engine.listenEndpoint.collectAsState()
    val savedFiles by engine.savedFiles.collectAsState()
    val webState by webServer.state.collectAsState()

    var selectedTab by remember { mutableStateOf(DesktopTab.Receive) }
    var showWebQr by remember { mutableStateOf(false) }
    var selectedFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var selectedPeerId by remember { mutableStateOf<String?>(null) }
    var scanningOverlay by remember { mutableStateOf(false) }

    SideEffect {
        onRegisterKeyHandler { key ->
            when {
                shareState.incoming != null -> when (key) {
                    Key.Enter, Key.NumPadEnter -> {
                        engine.accept()
                        true
                    }
                    Key.Escape -> {
                        engine.decline()
                        true
                    }
                    else -> false
                }

                showWebQr -> false

                selectedTab == DesktopTab.Send -> when (shareState.stage) {
                    ShareStage.Connecting -> if (key == Key.Escape) {
                        engine.cancelTransfer()
                        true
                    } else {
                        false
                    }

                    ShareStage.Done -> if (key == Key.Enter || key == Key.NumPadEnter || key == Key.Escape) {
                        selectedFiles = emptyList()
                        engine.startDiscovery()
                        true
                    } else {
                        false
                    }

                    ShareStage.Idle, ShareStage.Discovering -> when {
                        scanningOverlay && key == Key.Escape -> {
                            scanningOverlay = false
                            true
                        }
                        !scanningOverlay && selectedFiles.isNotEmpty() && (key == Key.Enter || key == Key.NumPadEnter) -> {
                            val target = shareState.peers.firstOrNull { it.deviceId == selectedPeerId }
                                ?: shareState.peers.firstOrNull()
                            if (target != null) {
                                selectedPeerId = target.deviceId
                                engine.sendTo(target.deviceId, selectedFiles)
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }

                    else -> false
                }

                else -> false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { onRegisterKeyHandler(null) }
    }

    LaunchedEffect(externalDroppedFiles, showWebQr) {
        if (externalDroppedFiles.isNotEmpty()) {
            if (showWebQr) {
                webServer.addSharedFiles(externalDroppedFiles)
            } else {
                selectedFiles = (selectedFiles + externalDroppedFiles).distinctBy { it.absolutePath }
                selectedTab = DesktopTab.Send
                scanningOverlay = false
            }
            onConsumeExternalDrop()
        }
    }

    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            DesktopTab.Receive -> {
                scanningOverlay = false
                if (shareState.stage != ShareStage.Transferring && shareState.stage != ShareStage.Advertising) {
                    engine.startReceiving()
                }
                engine.refreshSavedFiles()
            }
            DesktopTab.Send -> {
                if (shareState.stage != ShareStage.Transferring && shareState.stage != ShareStage.Connecting) {
                    engine.startDiscovery()
                }
            }
            else -> Unit
        }
    }

    LaunchedEffect(shareState.peers) {
        if (shareState.peers.isNotEmpty()) {
            scanningOverlay = false
            if (selectedPeerId == null || shareState.peers.none { it.deviceId == selectedPeerId }) {
                selectedPeerId = shareState.peers.first().deviceId
            }
        }
    }

    val spinTransition = rememberInfiniteTransition(label = "liveSpin")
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

    KShareDesktopTheme(
        themeMode = settingsState.themeMode,
        amoledBlack = settingsState.amoledBlack,
        languageMode = settingsState.languageMode,
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = showWebQr,
                    transitionSpec = {
                        if (targetState) {
                            (slideInHorizontally(
                                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                                initialOffsetX = { fullWidth -> fullWidth / 4 },
                            ) + fadeIn(tween(durationMillis = 240, easing = FastOutSlowInEasing))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                    targetOffsetX = { fullWidth -> -fullWidth / 5 },
                                ) + fadeOut(tween(durationMillis = 180)))
                        } else {
                            (slideInHorizontally(
                                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                                initialOffsetX = { fullWidth -> -fullWidth / 5 },
                            ) + fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                    targetOffsetX = { fullWidth -> fullWidth / 4 },
                                ) + fadeOut(tween(durationMillis = 180)))
                        }
                    },
                    label = "rootWebQrTransition",
                ) { inWebQr ->
                    if (inWebQr) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                        ) {
                            WebQrScreen(
                                state = webState,
                                onAddFiles = {
                                    val picked = DesktopOsActions.pickFiles()
                                    if (picked.isNotEmpty()) webServer.addSharedFiles(picked)
                                },
                                onRemoveFile = webServer::removeSharedFile,
                                onClearFiles = webServer::clearSharedFiles,
                                onOpenFile = DesktopOsActions::openFile,
                                onUpdateConfig = webServer::updateConfig,
                                onApproveClient = webServer::approveClient,
                                onDenyClient = webServer::denyClient,
                                onStartServer = { webServer.start() },
                                onStopServer = {
                                    webServer.stop()
                                    showWebQr = false
                                },
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FloatingExpandablePillNavBar(
                                selectedTab = selectedTab,
                                deviceName = settingsState.deviceName,
                                badgeSpin = badgeSpin,
                                forceExpanded = false,
                                onSelect = { tab -> selectedTab = tab },
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            ) {
                                AnimatedContent(
                                    targetState = selectedTab,
                                    transitionSpec = {
                                        val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                        (slideInVertically(
                                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                                            initialOffsetY = { (it * 0.08f * dir).toInt() },
                                        ) + fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing))) togetherWith
                                            (slideOutVertically(
                                                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                                                targetOffsetY = { (-it * 0.05f * dir).toInt() },
                                            ) + fadeOut(tween(durationMillis = 150)))
                                    },
                                    label = "desktopTabTransition",
                                ) { tab ->
                                    when (tab) {
                                        DesktopTab.Receive -> ReceiveScreen(
                                            state = shareState,
                                            deviceName = settingsState.deviceName,
                                            endpoint = endpoint,
                                            downloadDir = settingsState.downloadDir,
                                            savedFiles = savedFiles,
                                            badgeSpin = badgeSpin,
                                            wavePhase = wavePhase,
                                            onRefresh = {
                                                engine.startReceiving()
                                                engine.refreshSavedFiles()
                                            },
                                            onOpenWebQr = {
                                                webServer.start()
                                                showWebQr = true
                                            },
                                            onOpenFolder = { DesktopOsActions.openFolder(settingsState.downloadDir) },
                                            onOpenFile = DesktopOsActions::openFile,
                                            onTogglePause = engine::togglePause,
                                            onCancelTransfer = engine::cancelTransfer,
                                            onCancelItem = engine::cancelItem,
                                        )

                                        DesktopTab.Send -> SendScreen(
                                            state = shareState,
                                            selectedFiles = selectedFiles,
                                            selectedPeerId = selectedPeerId,
                                            scanningOverlay = scanningOverlay,
                                            badgeSpin = badgeSpin,
                                            wavePhase = wavePhase,
                                            ringRotation = ringRotation,
                                            onPickFiles = {
                                                val picked = DesktopOsActions.pickFiles()
                                                if (picked.isNotEmpty()) {
                                                    selectedFiles = (selectedFiles + picked).distinctBy { it.absolutePath }
                                                    scanningOverlay = false
                                                }
                                            },
                                            onPasteClipboard = {
                                                val pasted = DesktopOsActions.readClipboardFiles()
                                                if (pasted.isNotEmpty()) {
                                                    selectedFiles = (selectedFiles + pasted).distinctBy { it.absolutePath }
                                                    scanningOverlay = false
                                                }
                                            },
                                            onOpenWebQr = {
                                                webServer.start(selectedFiles)
                                                showWebQr = true
                                            },
                                            onRemoveFile = { file ->
                                                selectedFiles = selectedFiles.filterNot { it.absolutePath == file.absolutePath }
                                            },
                                            onClearFiles = { selectedFiles = emptyList() },
                                            onSelectPeer = { peer -> selectedPeerId = peer.deviceId },
                                            onSendToPeer = { peer ->
                                                selectedPeerId = peer.deviceId
                                                if (selectedFiles.isNotEmpty()) {
                                                    engine.sendTo(peer.deviceId, selectedFiles)
                                                }
                                            },
                                            onScanToggle = {
                                                scanningOverlay = !scanningOverlay
                                                if (scanningOverlay) engine.startDiscovery()
                                            },
                                            onTogglePause = engine::togglePause,
                                            onCancelTransfer = engine::cancelTransfer,
                                            onCancelItem = engine::cancelItem,
                                            onDoneDismiss = {
                                                selectedFiles = emptyList()
                                                engine.startDiscovery()
                                            },
                                        )

                                        DesktopTab.Stats -> StatsScreen(
                                            snapshot = statsSnapshot,
                                            statsEnabled = settingsState.statsEnabled,
                                            onEnableStats = { settings.updateStatsEnabled(true) },
                                            onClearStats = statsStore::clear,
                                        )

                                        DesktopTab.Settings -> SettingsScreen(
                                            initialTab = DesktopSettingsTab.Appearance,
                                            settingsState = settingsState,
                                            badgeSpin = badgeSpin,
                                            onThemeModeChange = settings::updateThemeMode,
                                            onLanguageModeChange = settings::updateLanguageMode,
                                            onAmoledBlackChange = settings::updateAmoledBlack,
                                            onParallelChange = settings::updateParallelEnabled,
                                            onMinimizeToTrayChange = settings::updateMinimizeToTray,
                                            onStatsEnabledChange = settings::updateStatsEnabled,
                                            onAutoAcceptChange = settings::updateAutoAccept,
                                            onAutoUpdateChange = settings::updateAutoUpdate,
                                            onPickDownloadFolder = {
                                                DesktopOsActions.pickFolder(settingsState.downloadDir)?.let { dir ->
                                                    settings.updateDownloadDir(dir)
                                                    engine.refreshSavedFiles()
                                                }
                                            },
                                            onUpdateDeviceName = { name ->
                                                settings.updateDeviceName(name)
                                                if (selectedTab == DesktopTab.Receive) engine.startReceiving()
                                            },
                                            onResetDeviceName = {
                                                settings.resetDeviceName()
                                                if (selectedTab == DesktopTab.Receive) engine.startReceiving()
                                            },
                                            onRemoveTrustedPeer = settings::removeTrustedDevice,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                DesktopIncomingOverlay(
                    request = shareState.incoming,
                    onAccept = engine::accept,
                    onTrustAndAccept = engine::trustAndAccept,
                    onDecline = engine::decline,
                )
            }
        }
    }
}

@Composable
fun DesktopPreviewHost(
    initialTab: DesktopTab = DesktopTab.Receive,
    sendDemo: SendDemoState = SendDemoState.Empty,
    initialSettingsTab: DesktopSettingsTab = DesktopSettingsTab.Appearance,
    droppedFileNames: List<String> = emptyList(),
    forceNavExpanded: Boolean = false,
    showWebQr: Boolean = false,
) {
    val previewPeers = remember {
        listOf(
            LanPeer("W:watch7", "Kazikate's Watch7", PeerDeviceType.Watch, "192.168.1.21", 40001),
            LanPeer("P:s25fe", "Kazikate's Galaxy", PeerDeviceType.Phone, "192.168.1.22", 40002),
            LanPeer("T:tv01", "Living Room TV", PeerDeviceType.Tv, "192.168.1.23", 40003),
        )
    }
    val previewSaved = remember {
        listOf(
            ReceivedFile("wear-release.apk", File("wear-release.apk"), 6_300_000L, 1L),
            ReceivedFile("IMG-20261222-WA0005.jpg", File("IMG-20261222-WA0005.jpg"), 109_000L, 2L),
            ReceivedFile("IMG-20261222-WA0002.jpg", File("IMG-20261222-WA0002.jpg"), 333_000L, 3L),
            ReceivedFile("KShare-Core-Logs.txt", File("KShare-Core-Logs.txt"), 48_000L, 4L),
            ReceivedFile("tv-debug-v2.apk", File("tv-debug-v2.apk"), 14_200_000L, 5L),
            ReceivedFile("Screenshot_20261227.png", File("Screenshot_20261227.png"), 1_400_000L, 6L),
        )
    }
    val previewTransfers = remember {
        listOf(
            TransferItem(-1L, "wear-debug-universal.apk", sending = true, done = 8_400_000L, total = 8_400_000L, finished = true),
            TransferItem(-2L, "app-tv-release.apk", sending = true, done = 13_764_000L, total = 18_600_000L, finished = false),
            TransferItem(-3L, "HybridTheory_Cover.png", sending = true, done = 1_344_000L, total = 3_200_000L, finished = false),
            TransferItem(-4L, "kshare_backup.zip", sending = true, done = 25_560_000L, total = 142_000_000L, finished = false),
        )
    }
    val previewFiles = remember(droppedFileNames) {
        val names = droppedFileNames.ifEmpty { previewTransfers.map { it.name } }
        names.map(::File)
    }
    val previewShareState = remember(sendDemo) {
        when (sendDemo) {
            SendDemoState.Connecting -> ShareState(stage = ShareStage.Connecting, peers = previewPeers, outgoingCode = "482910")
            SendDemoState.Transferring -> ShareState(stage = ShareStage.Transferring, peers = previewPeers, transfers = previewTransfers)
            else -> ShareState(stage = ShareStage.Discovering, peers = previewPeers)
        }
    }
    val previewWebState = remember {
        WebQrState(
            running = true,
            url = "https://192.168.1.42:48291/k7x9m2p4q8",
            port = 48291,
            token = "k7x9m2p4q8",
            pinCode = "482910",
            sha256Fingerprint = "A4:7F:12:9C:E3:08:5B:D1:64:2A:8F:0E:91:C3:47:B2:55:19:DE:6A:0C:84:F1:33:7E:2B:90:4D:A8:11:6C:5F",
            remainingSeconds = 542,
            config = WebQrConfig(
                requireApproval = true,
                allowUploads = true,
                pinEnabled = true,
                oneTimeShare = false,
                httpsEnabled = true,
            ),
            sharedFiles = listOf(
                File("K-Share-4.0.0.apk"),
                File("HybridTheory_Cover.png"),
                File("kshare_backup.zip"),
            ),
            receivedItems = listOf(
                WebReceivedItem(
                    id = "1",
                    name = "IMG_20261228_1420.jpg",
                    file = File("IMG_20261228_1420.jpg"),
                    noteText = null,
                    size = 2_450_000L,
                    timestampMs = 1L,
                    fromLabel = "Android · Chrome · 192.168.1.22",
                ),
                WebReceivedItem(
                    id = "2",
                    name = "https://github.com/kazikate/K-Share",
                    file = null,
                    noteText = "https://github.com/kazikate/K-Share",
                    size = 35L,
                    timestampMs = 2L,
                    fromLabel = "iOS · Safari · 192.168.1.35",
                ),
            ),
            accessClients = listOf(
                WebAccessClient("192.168.1.22", "Android · Chrome", "192.168.1.22", WebAccessStatus.Approved, 1L),
                WebAccessClient("192.168.1.35", "iOS · Safari", "192.168.1.35", WebAccessStatus.Pending, 2L),
            ),
        )
    }
    val previewStats = remember {
        val today = LocalDate.now()
        val ratios = listOf(140_000_000L, 780_000_000L, 280_000_000L, 200_000_000L, 420_000_000L, 940_000_000L, 160_000_000L)
        val daily = ratios.mapIndexed { i, bytes ->
            today.minusDays((6 - i).toLong()).toString() to StatsBucket(bytes, 12, 0, 18_000L, 92_400_000L)
        }.toMap()
        DesktopStatsSnapshot(
            overall = StatsBucket(2_840_000_000L, 110, 4, 58_900L, 92_400_000L),
            daily = daily,
            byDevice = linkedMapOf(
                "Kazikate's Galaxy" to 1_620_000_000L,
                "Living Room TV" to 940_000_000L,
                "Kazikate's Watch7" to 280_000_000L,
            ),
            recentLogs = listOf(
                RecentTransferLog(today.toString(), "wear-release.apk → Watch7"),
                RecentTransferLog(today.toString(), "app-tv-debug.apk → Living Room TV"),
            ),
        )
    }
    val previewSettings = remember {
        DesktopSettingsState(
            deviceName = "Kazikate's PC",
            downloadDir = File("C:\\Users\\Kazikate\\Downloads\\K-Share"),
            themeMode = DesktopSettings.THEME_DARK,
            languageMode = DesktopSettings.LANG_SYSTEM,
            amoledBlack = true,
        )
    }

    val spinTransition = rememberInfiniteTransition(label = "previewSpin")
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

    KShareDesktopTheme(
        themeMode = DesktopSettings.THEME_DARK,
        amoledBlack = true,
        languageMode = DesktopSettings.LANG_SYSTEM,
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (showWebQr) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    WebQrScreen(
                        state = previewWebState,
                        onAddFiles = {},
                        onRemoveFile = {},
                        onClearFiles = {},
                        onOpenFile = {},
                        onUpdateConfig = {},
                        onApproveClient = {},
                        onDenyClient = {},
                        onStartServer = {},
                        onStopServer = {},
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FloatingExpandablePillNavBar(
                        selectedTab = initialTab,
                        deviceName = previewSettings.deviceName,
                        badgeSpin = badgeSpin,
                        forceExpanded = forceNavExpanded,
                        onSelect = {},
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (initialTab) {
                            DesktopTab.Receive -> ReceiveScreen(
                                state = ShareState(stage = ShareStage.Advertising),
                                deviceName = previewSettings.deviceName,
                                endpoint = DesktopListenEndpoint("192.168.1.42", 45001, "D:preview"),
                                downloadDir = previewSettings.downloadDir,
                                savedFiles = previewSaved,
                                badgeSpin = badgeSpin,
                                wavePhase = wavePhase,
                                onRefresh = {},
                                onOpenWebQr = {},
                                onOpenFolder = {},
                                onOpenFile = {},
                                onTogglePause = {},
                                onCancelTransfer = {},
                                onCancelItem = {},
                            )
                            DesktopTab.Send -> SendScreen(
                                state = previewShareState,
                                selectedFiles = if (sendDemo == SendDemoState.FilesSelected) previewFiles else emptyList(),
                                selectedPeerId = previewPeers.first().deviceId,
                                scanningOverlay = sendDemo == SendDemoState.Scanning,
                                badgeSpin = badgeSpin,
                                wavePhase = wavePhase,
                                ringRotation = ringRotation,
                                onPickFiles = {},
                                onPasteClipboard = {},
                                onOpenWebQr = {},
                                onRemoveFile = {},
                                onClearFiles = {},
                                onSelectPeer = {},
                                onSendToPeer = {},
                                onScanToggle = {},
                                onTogglePause = {},
                                onCancelTransfer = {},
                                onCancelItem = {},
                                onDoneDismiss = {},
                            )
                            DesktopTab.Stats -> StatsScreen(
                                snapshot = previewStats,
                                statsEnabled = true,
                                onEnableStats = {},
                                onClearStats = {},
                            )
                            DesktopTab.Settings -> SettingsScreen(
                                initialTab = initialSettingsTab,
                                settingsState = previewSettings,
                                badgeSpin = badgeSpin,
                                onThemeModeChange = {},
                                onLanguageModeChange = {},
                                onAmoledBlackChange = {},
                                onParallelChange = {},
                                onMinimizeToTrayChange = {},
                                onStatsEnabledChange = {},
                                onAutoAcceptChange = {},
                                onAutoUpdateChange = {},
                                onPickDownloadFolder = {},
                                onUpdateDeviceName = {},
                                onResetDeviceName = {},
                                onRemoveTrustedPeer = {},
                            )
                        }
                    }
                }
            }
        }
    }
}
