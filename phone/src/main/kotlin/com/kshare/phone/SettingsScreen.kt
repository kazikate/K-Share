@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kshare.core.FileStore
import com.kshare.core.WifiHelper
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

private const val REPO_URL = "https://github.com/kazikate/K-Share"
private const val PROFILE_URL = "https://github.com/kazikate"
private const val ISSUES_URL = "https://github.com/kazikate/K-Share/issues"
private const val LICENSE_URL = "https://github.com/kazikate/K-Share/blob/main/LICENSE"

private enum class InfoDialog { Privacy, Licenses }

@Composable
fun SettingsScreen(
    settings: AppSettings,
    statsStore: TransferStatsStore,
    deviceName: String,
    permissionsGranted: Boolean,
    onEditName: () -> Unit,
    onSendWearApk: (Uri) -> Unit = {},
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    var dialog by remember { mutableStateOf<InfoDialog?>(null) }
    var showTrustedSheet by remember { mutableStateOf(false) }
    var showInstallerSheet by remember { mutableStateOf(false) }
    var showPrivilegeSheet by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }
    var showStatsSheet by remember { mutableStateOf(false) }
    var autoUpdateCheck by remember { mutableStateOf(UpdatePrefs.isAutoCheckEnabled(ctx)) }

    // Gizli TV önizleme kilidi: Hakkında logosuna efekt olmadan 7 kez basınca açılır
    var logoTapCount by remember { mutableIntStateOf(0) }
    var lastLogoTapMs by remember { mutableLongStateOf(0L) }
    var tvPreviewUnlocked by remember { mutableStateOf(settings.forceTvMode) }

    var cacheBytes by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(Unit) {
        cacheBytes = KShareCacheManager.totalSizeBytes(ctx)
    }

    var liveUpdatesAllowed by remember { mutableStateOf(checkLiveUpdatesAllowed(ctx)) }
    LifecycleResumeEffect(Unit) {
        liveUpdatesAllowed = checkLiveUpdatesAllowed(ctx)
        onPauseOrDispose { }
    }

    val pkg = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        } catch (_: Exception) {
            null
        }
    }
    val versionName = pkg?.versionName ?: "?"
    val versionCode = pkg?.longVersionCode ?: 0L

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SettingsCollapsingTopBar(
                title = stringResource(R.string.settings_title),
                scrollBehavior = scrollBehavior,
                hazeState = hazeState,
                onBack = onBack,
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = pad.calculateTopPadding() + 4.dp,
                    bottom = pad.calculateBottomPadding() + 36.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // ---------- 1. Görünüm ----------
                item { SectionTitle(stringResource(R.string.settings_section_appearance)) }
                item {
                    val labels = listOf(
                        stringResource(R.string.theme_system),
                        stringResource(R.string.theme_light),
                        stringResource(R.string.theme_dark),
                    )
                    SegmentCard(pos = SegmentPos.Top) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBadge(
                                    icon = Icons.Filled.Star,
                                    container = scheme.primaryContainer,
                                    content = scheme.onPrimaryContainer,
                                )
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    text = stringResource(R.string.settings_theme),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onSurface,
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            ExpressiveThemePicker(
                                labels = labels,
                                selectedIndex = settings.themeMode,
                                onSelect = settings::updateThemeMode,
                            )
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    item {
                        SwitchRow(
                            pos = SegmentPos.Middle,
                            icon = Icons.Filled.Settings,
                            iconContainer = scheme.secondaryContainer,
                            iconContent = scheme.onSecondaryContainer,
                            title = stringResource(R.string.settings_dynamic_color),
                            summary = stringResource(R.string.settings_dynamic_color_summary),
                            checked = settings.dynamicColor,
                            onChange = settings::updateDynamicColor,
                        )
                    }
                }
                item {
                    SwitchRow(
                        pos = SegmentPos.Bottom,
                        iconContainer = scheme.tertiaryContainer,
                        iconContent = scheme.onTertiaryContainer,
                        customGlyph = { color -> ContrastGlyph(20.dp, color) },
                        title = stringResource(R.string.settings_amoled_black),
                        summary = stringResource(R.string.settings_amoled_black_summary),
                        checked = settings.amoledBlack,
                        onChange = settings::updateAmoledBlack,
                    )
                }

                // ---------- 2. Aktarım ve Performans ----------
                item { SectionTitle(setTr("Aktarım ve Performans", "Transfer & Performance")) }
                item {
                    SwitchRow(
                        pos = SegmentPos.Top,
                        iconContainer = scheme.tertiaryContainer,
                        iconContent = scheme.onTertiaryContainer,
                        customGlyph = { color -> LightbulbGlyph(20.dp, color) },
                        title = stringResource(R.string.settings_keep_screen_on),
                        summary = stringResource(R.string.settings_keep_screen_on_summary),
                        checked = settings.keepScreenOn,
                        onChange = settings::updateKeepScreenOn,
                    )
                }
                item {
                    SwitchRow(
                        pos = SegmentPos.Middle,
                        iconContainer = scheme.primaryContainer,
                        iconContent = scheme.onPrimaryContainer,
                        customGlyph = { color -> StatsBarGlyph(20.dp, color) },
                        title = setTr("Aktarım İstatistikleri", "Transfer Statistics"),
                        summary = setTr(
                            "Veri miktarı, hız ve başarı grafiğini kaydet",
                            "Track data volume, speed & success charts",
                        ),
                        checked = settings.statsEnabled,
                        onChange = settings::updateStatsEnabled,
                    )
                }
                if (settings.statsEnabled) {
                    item {
                        val overall = statsStore.snapshot.overall
                        val statsSummary = if (overall.totalCount == 0) {
                            setTr("Henüz kayıt yok · Grafikleri aç", "No records yet · Open charts")
                        } else {
                            setTr(
                                "${FileStore.sizeText(overall.totalBytes)} · ${overall.totalCount} aktarım",
                                "${FileStore.sizeText(overall.totalBytes)} · ${overall.totalCount} transfers",
                            )
                        }
                        SettingRow(
                            pos = SegmentPos.Middle,
                            iconContainer = scheme.secondaryContainer,
                            iconContent = scheme.onSecondaryContainer,
                            customGlyph = { color -> StatsBarGlyph(20.dp, color) },
                            title = setTr("İstatistikleri Görüntüle", "View Statistics"),
                            summary = statsSummary,
                            onClick = { showStatsSheet = true },
                        )
                    }
                }
                if (Build.VERSION.SDK_INT >= 36) {
                    item {
                        SettingRow(
                            pos = SegmentPos.Middle,
                            icon = Icons.Filled.Notifications,
                            iconContainer = if (liveUpdatesAllowed) scheme.secondaryContainer else scheme.errorContainer,
                            iconContent = if (liveUpdatesAllowed) scheme.onSecondaryContainer else scheme.onErrorContainer,
                            title = setTr("Now Bar / Canlı Güncellemeler", "Now Bar / Live Updates"),
                            summary = if (liveUpdatesAllowed) {
                                setTr("Aktif · Aktarımlar Now Bar'da gösterilir", "Active · Transfers appear in Now Bar")
                            } else {
                                setTr("Kapalı · İzin vermek için dokun", "Off · Tap to allow live notifications")
                            },
                            onClick = { openLiveUpdatesSettings(ctx) },
                        )
                    }
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Share,
                        iconContainer = scheme.primaryContainer,
                        iconContent = scheme.onPrimaryContainer,
                        title = stringResource(R.string.settings_wifi),
                        summary = stringResource(R.string.settings_wifi_summary),
                        onClick = { WifiHelper.openSettings(ctx) },
                    )
                }
                item {
                    val cacheSummary = when {
                        cacheBytes < 0L -> setTr("Hesaplanıyor…", "Calculating…")
                        cacheBytes == 0L -> setTr("Önbellek temiz · 24 saatte bir otomatik temizlenir", "Cache is clean · Auto-cleaned every 24h")
                        else -> setTr(
                            "${FileStore.sizeText(cacheBytes)} · Temizlemek için dokun",
                            "${FileStore.sizeText(cacheBytes)} · Tap to clear",
                        )
                    }
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Delete,
                        iconContainer = scheme.tertiaryContainer,
                        iconContent = scheme.onTertiaryContainer,
                        title = setTr("Önbelleği Temizle", "Clear Cache"),
                        summary = cacheSummary,
                        onClick = {
                            scope.launch {
                                val freed = KShareCacheManager.clearAll(ctx)
                                cacheBytes = KShareCacheManager.totalSizeBytes(ctx)
                                Toast.makeText(
                                    ctx,
                                    if (freed > 0L) setTr("${FileStore.sizeText(freed)} temizlendi", "Freed ${FileStore.sizeText(freed)}")
                                    else setTr("Önbellek zaten temiz", "Cache is already clean"),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Bottom,
                        icon = Icons.Filled.Menu,
                        iconContainer = scheme.surfaceContainerHighest,
                        iconContent = scheme.onSurfaceVariant,
                        title = stringResource(R.string.settings_save_location),
                        summary = stringResource(R.string.settings_save_location_summary),
                    )
                }

                // ---------- 3. Güvenlik ve Web Paylaşımı ----------
                item { SectionTitle(setTr("Güvenlik ve Web Paylaşımı", "Security & Web Sharing")) }
                item {
                    SwitchRow(
                        pos = SegmentPos.Top,
                        icon = Icons.Filled.CheckCircle,
                        iconContainer = scheme.secondaryContainer,
                        iconContent = scheme.onSecondaryContainer,
                        title = stringResource(R.string.settings_auto_accept),
                        summary = stringResource(R.string.settings_auto_accept_summary),
                        checked = settings.autoAccept,
                        onChange = settings::updateAutoAccept,
                    )
                }
                item {
                    val count = settings.trustedDevices.size
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Lock,
                        iconContainer = scheme.primaryContainer,
                        iconContent = scheme.onPrimaryContainer,
                        title = setTr("Güvenilir Cihazlar", "Trusted Devices"),
                        summary = if (count == 0) {
                            setTr("Onaysız kabul edilen cihaz yok", "No trusted devices yet")
                        } else {
                            setTr("$count cihaz onaysız kabul edilir", "$count device(s) auto-accepted")
                        },
                        onClick = { showTrustedSheet = true },
                    )
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Build,
                        iconContainer = scheme.secondaryContainer,
                        iconContent = scheme.onSecondaryContainer,
                        title = setTr("Paket Yükleyici", "Package Installer"),
                        summary = installerModeLabel(settings.installerMode),
                        onClick = { showInstallerSheet = true },
                    )
                }
                item {
                    val bypassSummary = when (settings.bypassBackend) {
                        AppSettings.BYPASS_ROOT -> setTr("Root (su) · Sistem penceresi atlanır", "Root (su) · Bypass system dialog")
                        AppSettings.BYPASS_SHIZUKU -> setTr("Shizuku · Sistem penceresi atlanır", "Shizuku · Bypass system dialog")
                        else -> setTr("Kapalı · Root veya Shizuku yetkisi ver", "Off · Grant Root or Shizuku access")
                    }
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Lock,
                        iconContainer = scheme.tertiaryContainer,
                        iconContent = scheme.onTertiaryContainer,
                        title = setTr("Sessiz Kurulum Yetkisi (Root / Shizuku)", "Silent Install Access (Root / Shizuku)"),
                        summary = bypassSummary,
                        onClick = { showPrivilegeSheet = true },
                    )
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Bottom,
                        icon = if (permissionsGranted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        iconContainer = if (permissionsGranted) scheme.secondaryContainer else scheme.errorContainer,
                        iconContent = if (permissionsGranted) scheme.onSecondaryContainer else scheme.onErrorContainer,
                        title = stringResource(R.string.settings_permissions),
                        summary = stringResource(
                            if (permissionsGranted) R.string.settings_permissions_granted
                            else R.string.settings_permissions_missing,
                        ),
                        onClick = { openAppDetails(ctx) },
                    )
                }

                // ---------- 4. Cihaz Kimliği ----------
                item { SectionTitle(setTr("Cihaz Kimliği", "Device Identity")) }
                item {
                    SettingRow(
                        pos = SegmentPos.Single,
                        icon = Icons.Filled.Edit,
                        iconContainer = scheme.primaryContainer,
                        iconContent = scheme.onPrimaryContainer,
                        title = stringResource(R.string.settings_device_name),
                        summary = deviceName,
                        onClick = onEditName,
                    )
                }

                // ---------- 5. Güncelleme ve Hakkında ----------
                item { SectionTitle(setTr("Güncelleme ve Hakkında", "Updates & About")) }
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                val now = System.currentTimeMillis()
                                if (now - lastLogoTapMs > 2500L) {
                                    logoTapCount = 1
                                } else {
                                    logoTapCount++
                                }
                                lastLogoTapMs = now
                                if (logoTapCount >= 7) {
                                    logoTapCount = 0
                                    tvPreviewUnlocked = true
                                }
                            },
                    ) {
                        AboutHeroCard(versionName = versionName, versionCode = versionCode)
                    }
                    Spacer(Modifier.height(10.dp))
                }
                item {
                    AnimatedVisibility(
                        visible = tvPreviewUnlocked || settings.forceTvMode,
                        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                        exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                    ) {
                        Column {
                            SwitchRow(
                                pos = SegmentPos.Single,
                                icon = Icons.Filled.Build,
                                iconContainer = scheme.primaryContainer,
                                iconContent = scheme.onPrimaryContainer,
                                title = setTr("TV Arayüzü Önizleme", "TV UI Preview"),
                                summary = setTr(
                                    "Android TV arayüzünü telefonda test et",
                                    "Preview Android TV interface on phone",
                                ),
                                checked = settings.forceTvMode,
                                onChange = settings::updateForceTvMode,
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Top,
                        icon = Icons.Filled.Refresh,
                        iconContainer = scheme.primaryContainer,
                        iconContent = scheme.onPrimaryContainer,
                        title = setTr("Güncellemeleri Denetle", "Check for Updates"),
                        summary = setTr("Uygulama ve Wear OS sürümünü kontrol et", "Check App & Wear OS updates"),
                        onClick = { showUpdateSheet = true },
                    )
                }
                item {
                    SwitchRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Notifications,
                        iconContainer = scheme.secondaryContainer,
                        iconContent = scheme.onSecondaryContainer,
                        title = setTr("Otomatik Güncelleme Kontrolü", "Automatic Update Checks"),
                        summary = setTr("Günde bir kez yeni sürüm bildirimi göster", "Check once a day for new releases"),
                        checked = autoUpdateCheck,
                        onChange = { enabled ->
                            autoUpdateCheck = enabled
                            UpdatePrefs.setAutoCheckEnabled(ctx, enabled)
                        },
                    )
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Person,
                        iconContainer = scheme.secondaryContainer,
                        iconContent = scheme.onSecondaryContainer,
                        title = stringResource(R.string.about_developer),
                        summary = "kazikate",
                        onClick = { openUrl(ctx, PROFILE_URL) },
                    )
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Build,
                        iconContainer = scheme.tertiaryContainer,
                        iconContent = scheme.onTertiaryContainer,
                        title = stringResource(R.string.about_source_code),
                        summary = stringResource(R.string.about_view_github),
                        onClick = { openUrl(ctx, REPO_URL) },
                    )
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Warning,
                        iconContainer = scheme.primaryContainer,
                        iconContent = scheme.onPrimaryContainer,
                        title = stringResource(R.string.about_issues),
                        summary = "GitHub Issues",
                        onClick = { openUrl(ctx, ISSUES_URL) },
                    )
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Lock,
                        iconContainer = scheme.secondaryContainer,
                        iconContent = scheme.onSecondaryContainer,
                        title = stringResource(R.string.about_privacy),
                        summary = stringResource(R.string.about_privacy_summary),
                        onClick = { dialog = InfoDialog.Privacy },
                    )
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Middle,
                        icon = Icons.Filled.Info,
                        iconContainer = scheme.tertiaryContainer,
                        iconContent = scheme.onTertiaryContainer,
                        title = stringResource(R.string.about_open_source_licenses),
                        onClick = { dialog = InfoDialog.Licenses },
                    )
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Bottom,
                        icon = Icons.Filled.CheckCircle,
                        iconContainer = scheme.primaryContainer,
                        iconContent = scheme.onPrimaryContainer,
                        title = stringResource(R.string.about_license),
                        summary = stringResource(R.string.about_license_value),
                        onClick = { openUrl(ctx, LICENSE_URL) },
                    )
                }
                item {
                    Text(
                        "© 2026 kazikate",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp),
                    )
                }
            }

            BottomFadeScrim(
                modifier = Modifier.align(Alignment.BottomCenter),
                height = 64.dp,
            )
        }
    }

    if (showStatsSheet) {
        TransferStatsSheet(
            store = statsStore,
            onDismiss = { showStatsSheet = false },
        )
    }

    if (showInstallerSheet) {
        InstallerPickerSheet(
            current = settings.installerMode,
            onSelect = {
                settings.updateInstallerMode(it)
                showInstallerSheet = false
            },
            onDismiss = { showInstallerSheet = false },
        )
    }

    if (showPrivilegeSheet) {
        PrivilegeAccessSheet(
            settings = settings,
            onDismiss = { showPrivilegeSheet = false },
        )
    }

    if (showUpdateSheet) {
        UpdateSheet(
            currentVersion = versionName,
            onSendWearApk = { uri ->
                showUpdateSheet = false
                onSendWearApk(uri)
            },
            onDismiss = { showUpdateSheet = false },
        )
    }

    if (showTrustedSheet) {
        TrustedDevicesSheet(
            devices = settings.trustedDevices.sorted(),
            onRemove = settings::removeTrustedDevice,
            onDismiss = { showTrustedSheet = false },
        )
    }

    when (dialog) {
        InfoDialog.Privacy -> InfoAlert(
            title = stringResource(R.string.about_privacy),
            text = stringResource(R.string.privacy_dialog_text),
            onDismiss = { dialog = null },
        )
        InfoDialog.Licenses -> InfoAlert(
            title = stringResource(R.string.about_open_source_licenses),
            text = stringResource(R.string.licenses_dialog_text),
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}
