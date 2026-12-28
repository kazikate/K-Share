package com.kshare.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kshare.desktop.Cookie9SidedShape
import com.kshare.desktop.DesktopSettingsTab
import com.kshare.desktop.KShareLogoGlyph
import com.kshare.desktop.net.DesktopSettingsState
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SegmentPos { Single, Top, Middle, Bottom }

private const val APP_VERSION = "v1.0.0"
private const val GITHUB_DEV_URL = "https://github.com/kazikate"
private const val GITHUB_REPO_URL = "https://github.com/kazikate/K-Share"
private const val GITHUB_RELEASES_URL = "https://github.com/kazikate/K-Share/releases"
private const val GITHUB_ISSUES_URL = "https://github.com/kazikate/K-Share/issues"
private const val GITHUB_LICENSE_URL = "https://github.com/kazikate/K-Share/blob/main/LICENSE"
private const val GITHUB_LATEST_API = "https://api.github.com/repos/kazikate/K-Share/releases/latest"

@Composable
internal fun SettingsScreen(
    initialTab: DesktopSettingsTab,
    settingsState: DesktopSettingsState,
    badgeSpin: Float,
    onThemeModeChange: (Int) -> Unit,
    onAmoledBlackChange: (Boolean) -> Unit,
    onParallelChange: (Boolean) -> Unit,
    onMinimizeToTrayChange: (Boolean) -> Unit,
    onStatsEnabledChange: (Boolean) -> Unit,
    onAutoAcceptChange: (Boolean) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onPickDownloadFolder: () -> Unit,
    onUpdateDeviceName: (String) -> Unit,
    onResetDeviceName: () -> Unit,
    onRemoveTrustedPeer: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember(settingsState.deviceName) { mutableStateOf(settingsState.deviceName) }

    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf("Current version: $APP_VERSION · Click to check GitHub Releases") }
    var checkingUpdate by remember { mutableStateOf(false) }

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
                    SettingsNavTabRow(
                        tab = tab,
                        selected = tab == activeTab,
                        onClick = { activeTab = tab },
                    )
                }
            }
        }

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                (slideInVertically(
                    animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                    initialOffsetY = { (it * 0.08f * dir).toInt() },
                ) + fadeIn(tween(durationMillis = 210, easing = FastOutSlowInEasing))) togetherWith
                    (slideOutVertically(
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        targetOffsetY = { (-it * 0.05f * dir).toInt() },
                    ) + fadeOut(tween(durationMillis = 140)))
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            label = "settingsTabTransition",
        ) { currentTab ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                when (currentTab) {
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
                                    selectedIndex = settingsState.themeMode,
                                    onSelect = onThemeModeChange,
                                )
                            }
                        }
                        DesktopStackToggleRow(
                            pos = SegmentPos.Bottom,
                            title = "AMOLED Black",
                            subtitle = "Use pure black background in dark theme",
                            checked = settingsState.amoledBlack,
                            onToggle = { onAmoledBlackChange(!settingsState.amoledBlack) },
                        )
                    }

                    DesktopSettingsTab.Transfer -> {
                        DesktopStackToggleRow(
                            pos = SegmentPos.Top,
                            title = "Parallel LAN transfers",
                            subtitle = "Maximum Wi-Fi / Ethernet speed with 3 TCP streams",
                            checked = settingsState.parallelEnabled,
                            onToggle = { onParallelChange(!settingsState.parallelEnabled) },
                        )
                        DesktopStackToggleRow(
                            pos = SegmentPos.Middle,
                            title = "Keep running in System Tray",
                            subtitle = "Stay discoverable on LAN when the window is closed",
                            checked = settingsState.minimizeToTray,
                            onToggle = { onMinimizeToTrayChange(!settingsState.minimizeToTray) },
                        )
                        DesktopStackToggleRow(
                            pos = SegmentPos.Middle,
                            title = "Transfer Statistics",
                            subtitle = "Track data volume, speed & success rate",
                            checked = settingsState.statsEnabled,
                            onToggle = { onStatsEnabledChange(!settingsState.statsEnabled) },
                        )
                        DesktopStackActionRow(
                            pos = SegmentPos.Bottom,
                            title = "Download Folder",
                            subtitle = settingsState.downloadDir.absolutePath,
                            icon = Icons.Rounded.FolderOpen,
                            onClick = onPickDownloadFolder,
                        )
                    }

                    DesktopSettingsTab.Security -> {
                        DesktopStackToggleRow(
                            pos = SegmentPos.Top,
                            title = "Auto-accept incoming transfers",
                            subtitle = "Accept files from paired devices without asking",
                            checked = settingsState.autoAccept,
                            onToggle = { onAutoAcceptChange(!settingsState.autoAccept) },
                        )
                        Surface(
                            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                            color = scheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "Trusted Devices",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                )
                                if (settingsState.trustedPeers.isEmpty()) {
                                    Text(
                                        text = "No trusted devices yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                } else {
                                    settingsState.trustedPeers.forEach { peer ->
                                        val shortId = peer.deviceId.substringAfter(':', peer.deviceId).takeLast(4)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "${peer.name} · $shortId",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = scheme.onSurface,
                                            )
                                            FilledTonalButton(
                                                onClick = { onRemoveTrustedPeer(peer.deviceId) },
                                                shape = CircleShape,
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = scheme.errorContainer,
                                                    contentColor = scheme.onErrorContainer,
                                                ),
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Remove")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DesktopSettingsTab.Identity -> {
                        DesktopStackActionRow(
                            pos = if (editingName) SegmentPos.Top else SegmentPos.Single,
                            title = "Device Name",
                            subtitle = settingsState.deviceName,
                            icon = Icons.Filled.Edit,
                            onClick = {
                                nameDraft = settingsState.deviceName
                                editingName = !editingName
                            },
                        )
                        if (editingName) {
                            Surface(
                                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                                color = scheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    OutlinedTextField(
                                        value = nameDraft,
                                        onValueChange = { nameDraft = it.take(32) },
                                        singleLine = true,
                                        label = { Text("Visible name on LAN") },
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        FilledTonalButton(
                                            onClick = {
                                                onResetDeviceName()
                                                editingName = false
                                            },
                                            shape = CircleShape,
                                        ) {
                                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Reset")
                                        }
                                        FilledTonalButton(
                                            onClick = { editingName = false },
                                            shape = CircleShape,
                                        ) {
                                            Text("Cancel")
                                        }
                                        Button(
                                            onClick = {
                                                onUpdateDeviceName(nameDraft)
                                                editingName = false
                                            },
                                            shape = CircleShape,
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Save")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DesktopSettingsTab.Updates -> {
                        DesktopAboutHeroCard(badgeSpin = badgeSpin)

                        Spacer(Modifier.height(8.dp))

                        DesktopStackToggleRow(
                            pos = SegmentPos.Top,
                            title = "Automatic Update Checks",
                            subtitle = "Check once a day for new K-Share Desktop releases",
                            checked = settingsState.autoUpdate,
                            onToggle = { onAutoUpdateChange(!settingsState.autoUpdate) },
                        )
                        DesktopStackActionRow(
                            pos = SegmentPos.Bottom,
                            title = if (checkingUpdate) "Checking for Updates…" else "Check for Updates",
                            subtitle = updateStatus,
                            icon = Icons.Rounded.SystemUpdate,
                            onClick = {
                                if (!checkingUpdate) {
                                    checkingUpdate = true
                                    updateStatus = "Contacting GitHub Releases…"
                                    scope.launch {
                                        val latestTag = fetchLatestReleaseTag()
                                        checkingUpdate = false
                                        if (latestTag == null) {
                                            updateStatus = "Could not reach GitHub · Opening Releases page…"
                                            DesktopOsActions.openUrl(GITHUB_RELEASES_URL)
                                        } else if (latestTag.equals(APP_VERSION, ignoreCase = true)) {
                                            updateStatus = "You are up to date ($latestTag)"
                                        } else {
                                            updateStatus = "Latest release: $latestTag · Click Releases below to download"
                                            DesktopOsActions.openUrl(GITHUB_RELEASES_URL)
                                        }
                                    }
                                }
                            },
                        )

                        Spacer(Modifier.height(8.dp))

                        DesktopStackActionRow(
                            pos = SegmentPos.Top,
                            title = "Developer",
                            subtitle = "kazikate · github.com/kazikate",
                            icon = Icons.Rounded.Person,
                            onClick = { DesktopOsActions.openUrl(GITHUB_DEV_URL) },
                        )
                        DesktopStackActionRow(
                            pos = SegmentPos.Middle,
                            title = "Source Code (GitHub)",
                            subtitle = "github.com/kazikate/K-Share",
                            icon = Icons.Rounded.Code,
                            onClick = { DesktopOsActions.openUrl(GITHUB_REPO_URL) },
                        )
                        DesktopStackActionRow(
                            pos = SegmentPos.Middle,
                            title = "Releases & Changelog",
                            subtitle = "Download Android, Wear OS, TV & Desktop builds",
                            icon = Icons.Rounded.NewReleases,
                            onClick = { DesktopOsActions.openUrl(GITHUB_RELEASES_URL) },
                        )
                        DesktopStackActionRow(
                            pos = SegmentPos.Bottom,
                            title = "Report an Issue / Feedback",
                            subtitle = "Submit bugs or feature requests on GitHub Issues",
                            icon = Icons.Rounded.BugReport,
                            onClick = { DesktopOsActions.openUrl(GITHUB_ISSUES_URL) },
                        )

                        Spacer(Modifier.height(8.dp))

                        DesktopStackActionRow(
                            pos = SegmentPos.Top,
                            title = "Privacy Policy",
                            subtitle = "100% local LAN transfers · No servers, no analytics",
                            icon = Icons.Rounded.PrivacyTip,
                            onClick = { showPrivacyDialog = true },
                        )
                        DesktopStackActionRow(
                            pos = SegmentPos.Middle,
                            title = "Open Source Licenses",
                            subtitle = "Kotlin, Compose Multiplatform, ZXing, Material Icons",
                            icon = Icons.Rounded.Description,
                            onClick = { showLicensesDialog = true },
                        )
                        DesktopStackActionRow(
                            pos = SegmentPos.Bottom,
                            title = "License",
                            subtitle = "GNU General Public License v3.0 (GPLv3)",
                            icon = Icons.Rounded.Gavel,
                            onClick = { DesktopOsActions.openUrl(GITHUB_LICENSE_URL) },
                        )
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "K-Share transfers files directly over your local Wi-Fi / Ethernet network using ephemeral ECDH (secp256r1) key exchange, ECDSA device identity pinning, and chunked AES-256-GCM encryption.\n\n" +
                        "• Zero cloud relays or third-party servers\n" +
                        "• Zero telemetry, ads, or analytics\n" +
                        "• Settings, trusted device keys, and transfer statistics are stored strictly locally in ~/.kshare\n" +
                        "• Internet access is only used when you check GitHub Releases for updates.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            },
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open Source Licenses", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "• K-Share — GNU General Public License v3.0 (GPLv3)\n" +
                        "• Kotlin & kotlinx.coroutines — Apache License 2.0\n" +
                        "• JetBrains Compose Multiplatform & Skiko — Apache License 2.0\n" +
                        "• AndroidX Graphics Shapes — Apache License 2.0\n" +
                        "• Google ZXing Core — Apache License 2.0\n" +
                        "• Material Design Icons — Apache License 2.0",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            },
        )
    }
}

private suspend fun fetchLatestReleaseTag(): String? = withContext(Dispatchers.IO) {
    runCatching {
        val conn = (URL(GITHUB_LATEST_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 5_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "K-Share-Desktop")
        }
        try {
            if (conn.responseCode != 200) return@runCatching null
            val body = conn.inputStream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
            Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.getOrNull(1)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

@Composable
private fun SettingsNavTabRow(
    tab: DesktopSettingsTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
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
            .clip(CircleShape)
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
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
                    .clip(shape)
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
            .clip(shape)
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
            .clip(shape)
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
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                            text = APP_VERSION,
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
