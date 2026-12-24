@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kshare.core.FileStore
import java.util.Locale
import kotlinx.coroutines.launch

private enum class TvSettingsTab { Appearance, Transfer, Security, Identity, Updates }

@Composable
internal fun TvSettingsScreen(
    settings: AppSettings,
    deviceName: String,
    parallelEnabled: Boolean,
    permissionsGranted: Boolean,
    isRealTv: Boolean,
    appVersion: String,
    onParallelChange: (Boolean) -> Unit,
    onEditName: () -> Unit,
    onOpenPrivilegeSheet: () -> Unit,
    onCheckUpdates: () -> Unit,
    onExitTvPreview: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    var activeTab by remember { mutableStateOf(TvSettingsTab.Appearance) }
    var autoUpdate by remember { mutableStateOf(UpdatePrefs.isAutoCheckEnabled(ctx)) }
    var cacheBytes by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(activeTab) {
        if (activeTab == TvSettingsTab.Transfer) {
            cacheBytes = KShareCacheManager.totalSizeBytes(ctx)
        }
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Sol Kategori Başlıkları
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .width(230.dp)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = tvUiTr("Ayarlar", "Settings"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )

                TvSettingsTabItem(
                    label = tvUiTr("Görünüm", "Appearance"),
                    icon = Icons.Filled.Star,
                    selected = activeTab == TvSettingsTab.Appearance,
                    onClick = { activeTab = TvSettingsTab.Appearance },
                )
                TvSettingsTabItem(
                    label = tvUiTr("Aktarım", "Transfer"),
                    icon = Icons.Filled.Settings,
                    selected = activeTab == TvSettingsTab.Transfer,
                    onClick = { activeTab = TvSettingsTab.Transfer },
                )
                TvSettingsTabItem(
                    label = tvUiTr("Güvenlik & Yükleyici", "Security & Installer"),
                    icon = Icons.Filled.Lock,
                    selected = activeTab == TvSettingsTab.Security,
                    onClick = { activeTab = TvSettingsTab.Security },
                )
                TvSettingsTabItem(
                    label = tvUiTr("Cihaz Kimliği", "Device Identity"),
                    icon = Icons.Filled.Edit,
                    selected = activeTab == TvSettingsTab.Identity,
                    onClick = { activeTab = TvSettingsTab.Identity },
                )
                TvSettingsTabItem(
                    label = tvUiTr("Güncelleme", "Updates & About"),
                    icon = Icons.Filled.Info,
                    selected = activeTab == TvSettingsTab.Updates,
                    onClick = { activeTab = TvSettingsTab.Updates },
                )
            }
        }

        // Sağ Seçili Kategori İçeriği (M3 Expressive geçiş + her tab sıfırdan scroll + kenar karartması)
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                val slideSpec = spring<IntOffset>(dampingRatio = 0.80f, stiffness = 400f)
                (slideInVertically(slideSpec) { it / 8 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                    (slideOutVertically(slideSpec) { -it / 8 } + fadeOut(motion.fastEffectsSpec()))
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            label = "tvSettingsTabSwitch",
        ) { tab ->
            val scrollState = rememberScrollState()
            SheetScrollFadeBox(
                scrollState = scrollState,
                fadeColor = scheme.background,
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (tab) {
                        TvSettingsTab.Appearance -> {
                            Text(
                                text = tvUiTr("Görünüm", "Appearance"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = scheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_theme),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        listOf(
                                            AppSettings.THEME_SYSTEM to stringResource(R.string.theme_system),
                                            AppSettings.THEME_LIGHT to stringResource(R.string.theme_light),
                                            AppSettings.THEME_DARK to stringResource(R.string.theme_dark),
                                        ).forEach { (mode, label) ->
                                            val selected = settings.themeMode == mode
                                            TvActionPill(
                                                label = label,
                                                icon = if (selected) Icons.Filled.Check else null,
                                                containerColor = if (selected) scheme.primary else scheme.surfaceContainerHigh,
                                                contentColor = if (selected) scheme.onPrimary else scheme.onSurface,
                                                onClick = { settings.updateThemeMode(mode) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }

                            if (Build.VERSION.SDK_INT >= 31) {
                                TvToggleRow(
                                    title = stringResource(R.string.settings_dynamic_color),
                                    subtitle = stringResource(R.string.settings_dynamic_color_summary),
                                    checked = settings.dynamicColor,
                                    onToggle = { settings.updateDynamicColor(!settings.dynamicColor) },
                                )
                            }

                            TvToggleRow(
                                title = stringResource(R.string.settings_amoled_black),
                                subtitle = stringResource(R.string.settings_amoled_black_summary),
                                checked = settings.amoledBlack,
                                onToggle = { settings.updateAmoledBlack(!settings.amoledBlack) },
                            )
                        }

                        TvSettingsTab.Transfer -> {
                            Text(
                                text = tvUiTr("Aktarım ve Performans", "Transfer & Performance"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            TvToggleRow(
                                title = tvUiTr("Paralel LAN aktarımı", "Parallel LAN transfers"),
                                subtitle = tvUiTr("3 TCP akışı ile maksimum Wi-Fi hızı", "Maximum Wi-Fi speed with 3 TCP streams"),
                                checked = parallelEnabled,
                                onToggle = { onParallelChange(!parallelEnabled) },
                            )
                            TvToggleRow(
                                title = stringResource(R.string.settings_keep_screen_on),
                                subtitle = stringResource(R.string.settings_keep_screen_on_summary),
                                checked = settings.keepScreenOn,
                                onToggle = { settings.updateKeepScreenOn(!settings.keepScreenOn) },
                            )
                            TvToggleRow(
                                title = tvUiTr("Aktarım İstatistikleri", "Transfer Statistics"),
                                subtitle = tvUiTr("Veri miktarı, hız ve başarı oranını kaydet", "Track data volume, speed & success rate"),
                                checked = settings.statsEnabled,
                                onToggle = { settings.updateStatsEnabled(!settings.statsEnabled) },
                            )
                            TvActionRow(
                                title = tvUiTr("Önbelleği Temizle", "Clear Cache"),
                                subtitle = when {
                                    cacheBytes < 0L -> tvUiTr("Hesaplanıyor…", "Calculating…")
                                    cacheBytes == 0L -> tvUiTr("Önbellek temiz", "Cache is clean")
                                    else -> "${FileStore.sizeText(cacheBytes)} · ${tvUiTr("Temizlemek için tıkla", "Click to clear")}"
                                },
                                icon = Icons.Filled.Delete,
                                onClick = {
                                    scope.launch {
                                        val freed = KShareCacheManager.clearAll(ctx)
                                        cacheBytes = KShareCacheManager.totalSizeBytes(ctx)
                                        Toast.makeText(
                                            ctx,
                                            if (freed > 0L) tvUiTr("${FileStore.sizeText(freed)} temizlendi", "Freed ${FileStore.sizeText(freed)}")
                                            else tvUiTr("Önbellek zaten temiz", "Cache is already clean"),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                            )
                        }

                        TvSettingsTab.Security -> {
                            Text(
                                text = tvUiTr("Güvenlik ve Yükleyici", "Security & Installer"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            TvToggleRow(
                                title = stringResource(R.string.settings_auto_accept),
                                subtitle = stringResource(R.string.settings_auto_accept_summary),
                                checked = settings.autoAccept,
                                onToggle = { settings.updateAutoAccept(!settings.autoAccept) },
                            )

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = scheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = tvUiTr("Güvenilir Cihazlar", "Trusted Devices"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                    )
                                    val trusted = settings.trustedDevices.sorted()
                                    if (trusted.isEmpty()) {
                                        Text(
                                            text = tvUiTr("Henüz güvenilir cihaz yok.", "No trusted devices yet."),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    } else {
                                        trusted.forEach { label ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                                                TvActionPill(
                                                    label = tvUiTr("Kaldır", "Remove"),
                                                    icon = Icons.Filled.Delete,
                                                    containerColor = scheme.errorContainer,
                                                    contentColor = scheme.onErrorContainer,
                                                    onClick = { settings.removeTrustedDevice(label) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = scheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = tvUiTr("Paket Yükleyici Modu", "Package Installer Mode"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                    )
                                    val modes = listOf(
                                        AppSettings.INSTALLER_DEFAULT to tvUiTr("Varsayılan", "Default"),
                                        AppSettings.INSTALLER_KSHARE to "K-Share",
                                        AppSettings.INSTALLER_SYSTEM to tvUiTr("Sistem", "System"),
                                        AppSettings.INSTALLER_ROOT to "Root",
                                        AppSettings.INSTALLER_SHIZUKU to "Shizuku",
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        modes.forEach { (mode, label) ->
                                            val sel = settings.installerMode == mode
                                            TvActionPill(
                                                label = label,
                                                containerColor = if (sel) scheme.primary else scheme.surfaceContainerHigh,
                                                contentColor = if (sel) scheme.onPrimary else scheme.onSurface,
                                                onClick = { settings.updateInstallerMode(mode) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }

                            val bypassSummary = when (settings.bypassBackend) {
                                AppSettings.BYPASS_ROOT -> tvUiTr("Root (su) aktif", "Root (su) active")
                                AppSettings.BYPASS_SHIZUKU -> tvUiTr("Shizuku aktif", "Shizuku active")
                                else -> tvUiTr("Kapalı · Root veya Shizuku yetkisi ver", "Off · Grant Root or Shizuku access")
                            }
                            TvActionRow(
                                title = tvUiTr("Sessiz Kurulum Yetkisi (Root / Shizuku)", "Silent Install Access (Root / Shizuku)"),
                                subtitle = bypassSummary,
                                icon = Icons.Filled.Build,
                                onClick = onOpenPrivilegeSheet,
                            )

                            TvActionRow(
                                title = stringResource(R.string.settings_permissions),
                                subtitle = stringResource(
                                    if (permissionsGranted) R.string.settings_permissions_granted
                                    else R.string.settings_permissions_missing,
                                ),
                                icon = if (permissionsGranted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                onClick = { openAppDetails(ctx) },
                            )
                        }

                        TvSettingsTab.Identity -> {
                            Text(
                                text = tvUiTr("Cihaz Kimliği", "Device Identity"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            TvActionRow(
                                title = stringResource(R.string.settings_device_name),
                                subtitle = deviceName,
                                icon = Icons.Filled.Edit,
                                onClick = onEditName,
                            )
                        }

                        TvSettingsTab.Updates -> {
                            Text(
                                text = tvUiTr("Güncelleme ve Hakkında", "Updates & About"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            TvActionRow(
                                title = tvUiTr("Güncellemeleri Denetle", "Check for Updates"),
                                subtitle = if (appVersion.isNotEmpty()) "v$appVersion" else "GitHub Releases",
                                icon = Icons.Filled.Refresh,
                                onClick = onCheckUpdates,
                            )
                            TvToggleRow(
                                title = tvUiTr("Otomatik Güncelleme Kontrolü", "Automatic Update Checks"),
                                subtitle = tvUiTr("Günde bir kez yeni sürüm bildirimi göster", "Check once a day for new releases"),
                                checked = autoUpdate,
                                onToggle = {
                                    val next = !autoUpdate
                                    autoUpdate = next
                                    UpdatePrefs.setAutoCheckEnabled(ctx, next)
                                },
                            )
                            if (!isRealTv) {
                                TvFocusableCard(
                                    onClick = onExitTvPreview,
                                    shape = RoundedCornerShape(20.dp),
                                    containerColor = scheme.primaryContainer,
                                    focusedContainerColor = scheme.primary,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { focused ->
                                    val tint = if (focused) scheme.onPrimary else scheme.onPrimaryContainer
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        TvPhoneGlyph(22.dp, tint)
                                        Column {
                                            Text(
                                                text = tvUiTr("Telefon Moduna Dön", "Return to Phone Mode"),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = tint,
                                            )
                                            Text(
                                                text = tvUiTr("TV arayüzü önizlemesinden çık", "Exit TV UI preview mode"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tint.copy(alpha = 0.85f),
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
    }
}

@Composable
private fun TvSettingsTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    TvFocusableCard(
        onClick = onClick,
        shape = CircleShape,
        containerColor = if (selected) scheme.primaryContainer else Color.Transparent,
        focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth(),
    ) { focused ->
        val tint = when {
            focused && selected -> scheme.onPrimary
            focused -> scheme.onPrimaryContainer
            selected -> scheme.onPrimaryContainer
            else -> scheme.onSurfaceVariant
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TvActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    TvFocusableCard(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        containerColor = scheme.surfaceContainerLow,
        focusedContainerColor = scheme.primaryContainer.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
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

/**
 * TV için tam ekran, tek ekrana sığan Aktarım İstatistikleri.
 */
@Composable
internal fun TvStatsScreen(
    store: TransferStatsStore,
    statsEnabled: Boolean,
    onEnableStats: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val days = remember(store.snapshot) { store.last7Days() }
    var selectedDayIndex by remember(days) { mutableIntStateOf(days.lastIndex.coerceAtLeast(0)) }
    var showDaily by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val bucket = if (showDaily) {
        days.getOrNull(selectedDayIndex)?.bucket ?: store.todayBucket()
    } else {
        store.snapshot.overall
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = tvUiTr("Aktarım İstatistikleri", "Transfer Statistics"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = if (showDaily) {
                        tvUiTr("Günlük detay · ${days.getOrNull(selectedDayIndex)?.shortLabel.orEmpty()}", "Daily detail · ${days.getOrNull(selectedDayIndex)?.shortLabel.orEmpty()}")
                    } else {
                        tvUiTr("Tüm zamanların özeti", "All-time summary")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvActionPill(
                    label = tvUiTr("Genel", "All"),
                    containerColor = if (!showDaily) scheme.primary else scheme.surfaceContainerHigh,
                    contentColor = if (!showDaily) scheme.onPrimary else scheme.onSurface,
                    onClick = { showDaily = false },
                )
                TvActionPill(
                    label = tvUiTr("Günlük", "Daily"),
                    containerColor = if (showDaily) scheme.primary else scheme.surfaceContainerHigh,
                    contentColor = if (showDaily) scheme.onPrimary else scheme.onSurface,
                    onClick = { showDaily = true },
                )
                if (store.snapshot.overall.totalCount > 0) {
                    TvActionPill(
                        label = if (confirmClear) tvUiTr("Emin misin?", "Confirm?") else tvUiTr("Sıfırla", "Reset"),
                        icon = Icons.Filled.Delete,
                        containerColor = if (confirmClear) scheme.error else scheme.errorContainer,
                        contentColor = if (confirmClear) scheme.onError else scheme.onErrorContainer,
                        onClick = {
                            if (!confirmClear) confirmClear = true
                            else {
                                store.clear()
                                confirmClear = false
                            }
                        },
                    )
                }
            }
        }

        if (!statsEnabled) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = scheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = tvUiTr("İstatistik kaydı şu an kapalı.", "Statistics tracking is currently off."),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSecondaryContainer,
                    )
                    TvActionPill(
                        label = tvUiTr("Aç", "Enable"),
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        onClick = onEnableStats,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TvMetricCard(
                title = tvUiTr("Aktarılan Veri", "Data Transferred"),
                value = tvFormatBytes(bucket.totalBytes),
                subtitle = tvUiTr("${bucket.totalCount} aktarım", "${bucket.totalCount} transfers"),
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            TvMetricCard(
                title = tvUiTr("Ortalama Hız", "Average Speed"),
                value = tvFormatSpeed(bucket.avgSpeedBps),
                subtitle = tvUiTr("Maks: ${tvFormatSpeed(bucket.maxSpeedBps)}", "Peak: ${tvFormatSpeed(bucket.maxSpeedBps)}"),
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TvMetricCard(
                title = tvUiTr("Başarı Oranı", "Success Rate"),
                value = if (bucket.totalCount > 0) "%${(bucket.successRate * 100f).toInt()}" else "—",
                subtitle = "${bucket.successCount} ✓ · ${bucket.failedCount} ✕",
                containerColor = scheme.tertiaryContainer,
                contentColor = scheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
        }

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val maxBytes = remember(days) { days.maxOfOrNull { it.bucket.totalBytes }?.coerceAtLeast(1L) ?: 1L }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = tvUiTr("Son 7 Gün (Detay için gün seç)", "Last 7 Days (Select a day for details)"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    days.forEachIndexed { idx, point ->
                        val isSel = showDaily && idx == selectedDayIndex
                        val frac = if (point.bucket.totalBytes > 0L) {
                            (point.bucket.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.14f, 1f)
                        } else {
                            0.08f
                        }
                        TvFocusableCard(
                            onClick = {
                                selectedDayIndex = idx
                                showDaily = true
                            },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = Color.Transparent,
                            focusedContainerColor = scheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.68f)
                                            .fillMaxHeight(frac)
                                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                                            .background(
                                                when {
                                                    isSel -> scheme.primary
                                                    point.bucket.totalBytes > 0L -> scheme.primary.copy(alpha = 0.42f)
                                                    else -> scheme.surfaceContainerHighest
                                                },
                                            ),
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = point.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) scheme.primary else scheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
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
private fun TvMetricCard(
    title: String,
    value: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.85f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun tvFormatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format(Locale.getDefault(), "%.2f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> "${bytes / 1_000L} KB"
    else -> "$bytes B"
}

private fun tvFormatSpeed(bps: Long): String = when {
    bps <= 0L -> "0 KB/s"
    bps >= 1_000_000L -> String.format(Locale.getDefault(), "%.1f MB/s", bps / 1_000_000.0)
    bps >= 1_000L -> "${bps / 1_000L} KB/s"
    else -> "$bps B/s"
}
