@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package com.kshare.phone

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TvSettingsTab { Appearance, Transfer, Security, Identity, Updates }

private sealed interface TvUpdateUiState {
    data object Idle : TvUpdateUiState
    data object Checking : TvUpdateUiState
    data class Loaded(val release: ReleaseInfo, val hasUpdate: Boolean) : TvUpdateUiState
    data class Error(val message: String) : TvUpdateUiState
}

@Composable
internal fun TvSettingsScreen(
    settings: AppSettings,
    deviceName: String,
    parallelEnabled: Boolean,
    permissionsGranted: Boolean,
    isRealTv: Boolean,
    appVersion: String,
    appVersionCode: Long,
    onParallelChange: (Boolean) -> Unit,
    onRememberFocus: (FocusRequester) -> Unit,
    onEditName: () -> Unit,
    onOpenPrivilegeSheet: () -> Unit,
    onExitTvPreview: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    var activeTab by remember { mutableStateOf(TvSettingsTab.Appearance) }
    var autoUpdate by remember { mutableStateOf(UpdatePrefs.isAutoCheckEnabled(ctx)) }
    var cacheBytes by remember { mutableLongStateOf(-1L) }

    var updateUiState by remember { mutableStateOf<TvUpdateUiState>(TvUpdateUiState.Idle) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    val allTabs = TvSettingsTab.entries
    val tabFocusMap = remember { allTabs.associateWith { FocusRequester() } }
    val activeTabFocus = tabFocusMap[activeTab] ?: FocusRequester.Default

    fun runUpdateCheck() {
        if (updateUiState is TvUpdateUiState.Checking || downloadingUpdate) return
        updateUiState = TvUpdateUiState.Checking
        scope.launch {
            val res = fetchLatestRelease()
            updateUiState = res.fold(
                onSuccess = { rel ->
                    UpdatePrefs.markCheckedNow(ctx)
                    val newer = appVersion.isNotEmpty() && UpdateVerifier.isNewerVersion(rel.tag, appVersion)
                    TvUpdateUiState.Loaded(rel, newer)
                },
                onFailure = { err ->
                    TvUpdateUiState.Error(
                        err.localizedMessage ?: tvUiTr("GitHub bağlantısı kurulamadı.", "Could not reach GitHub."),
                    )
                },
            )
        }
    }

    LaunchedEffect(activeTab) {
        if (activeTab == TvSettingsTab.Transfer) {
            cacheBytes = KShareCacheManager.totalSizeBytes(ctx)
        } else if (activeTab == TvSettingsTab.Updates && updateUiState is TvUpdateUiState.Idle) {
            runUpdateCheck()
        }
    }

    fun tabNavMod(tab: TvSettingsTab): Modifier {
        val idx = allTabs.indexOf(tab)
        return Modifier
            .focusRequester(tabFocusMap.getValue(tab))
            .focusProperties {
                up = if (idx == 0) FocusRequester.Cancel else tabFocusMap.getValue(allTabs[idx - 1])
                down = if (idx == allTabs.lastIndex) FocusRequester.Cancel else tabFocusMap.getValue(allTabs[idx + 1])
            }
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Sol Kategori Başlıkları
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
                    modifier = tabNavMod(TvSettingsTab.Appearance),
                    onClick = { activeTab = TvSettingsTab.Appearance },
                )
                TvSettingsTabItem(
                    label = tvUiTr("Aktarım", "Transfer"),
                    icon = Icons.Filled.Settings,
                    selected = activeTab == TvSettingsTab.Transfer,
                    modifier = tabNavMod(TvSettingsTab.Transfer),
                    onClick = { activeTab = TvSettingsTab.Transfer },
                )
                TvSettingsTabItem(
                    label = tvUiTr("Güvenlik", "Security"),
                    icon = Icons.Filled.Lock,
                    selected = activeTab == TvSettingsTab.Security,
                    modifier = tabNavMod(TvSettingsTab.Security),
                    onClick = { activeTab = TvSettingsTab.Security },
                )
                TvSettingsTabItem(
                    label = tvUiTr("Cihaz Kimliği", "Device Identity"),
                    icon = Icons.Filled.Edit,
                    selected = activeTab == TvSettingsTab.Identity,
                    modifier = tabNavMod(TvSettingsTab.Identity),
                    onClick = { activeTab = TvSettingsTab.Identity },
                )
                TvSettingsTabItem(
                    label = tvUiTr("Hakkında", "Updates & About"),
                    icon = Icons.Filled.Info,
                    selected = activeTab == TvSettingsTab.Updates,
                    modifier = tabNavMod(TvSettingsTab.Updates),
                    onClick = { activeTab = TvSettingsTab.Updates },
                )
            }
        }

        // Sağ Seçili Kategori İçeriği
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                val slideSpec = motion.defaultSpatialSpec<IntOffset>()
                ((slideInVertically(slideSpec) { it / 8 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                    (slideOutVertically(slideSpec) { -it / 8 } + fadeOut(motion.fastEffectsSpec())))
                    .using(null)
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            label = "tvSettingsTabSwitch",
        ) { tab ->
            val scrollState = rememberScrollState()
            val rowBounds = Modifier.focusProperties {
                left = activeTabFocus
                right = FocusRequester.Cancel
            }
            val topRowBounds = Modifier.focusProperties {
                left = activeTabFocus
                right = FocusRequester.Cancel
                up = FocusRequester.Cancel
            }
            val bottomRowBounds = Modifier.focusProperties {
                left = activeTabFocus
                right = FocusRequester.Cancel
                down = FocusRequester.Cancel
            }
            val singleRowBounds = Modifier.focusProperties {
                left = activeTabFocus
                right = FocusRequester.Cancel
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (tab != activeTab) Modifier.focusProperties { canFocus = false }
                        else Modifier,
                    ),
            ) {
                SheetScrollFadeBox(
                    scrollState = scrollState,
                    fadeColor = scheme.background,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        when (tab) {
                            TvSettingsTab.Appearance -> {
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
                                            text = stringResource(R.string.settings_theme),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.onSurface,
                                        )
                                        TvExpressiveThemePicker(
                                            labels = listOf(
                                                stringResource(R.string.theme_system),
                                                stringResource(R.string.theme_light),
                                                stringResource(R.string.theme_dark),
                                            ),
                                            selectedIndex = settings.themeMode,
                                            leftFocus = activeTabFocus,
                                            onSelect = settings::updateThemeMode,
                                        )
                                    }
                                }

                                if (Build.VERSION.SDK_INT >= 31) {
                                    TvStackToggleRow(
                                        pos = SegmentPos.Middle,
                                        title = stringResource(R.string.settings_dynamic_color),
                                        subtitle = stringResource(R.string.settings_dynamic_color_summary),
                                        checked = settings.dynamicColor,
                                        modifier = rowBounds,
                                        onToggle = { settings.updateDynamicColor(!settings.dynamicColor) },
                                    )
                                }

                                TvStackToggleRow(
                                    pos = SegmentPos.Bottom,
                                    title = stringResource(R.string.settings_amoled_black),
                                    subtitle = stringResource(R.string.settings_amoled_black_summary),
                                    checked = settings.amoledBlack,
                                    modifier = bottomRowBounds,
                                    onToggle = { settings.updateAmoledBlack(!settings.amoledBlack) },
                                )
                            }

                            TvSettingsTab.Transfer -> {
                                TvStackToggleRow(
                                    pos = SegmentPos.Top,
                                    title = tvUiTr("Paralel LAN aktarımı", "Parallel LAN transfers"),
                                    subtitle = tvUiTr("3 TCP akışı ile maksimum Wi-Fi hızı", "Maximum Wi-Fi speed with 3 TCP streams"),
                                    checked = parallelEnabled,
                                    modifier = topRowBounds,
                                    onToggle = { onParallelChange(!parallelEnabled) },
                                )
                                TvStackToggleRow(
                                    pos = SegmentPos.Middle,
                                    title = stringResource(R.string.settings_keep_screen_on),
                                    subtitle = stringResource(R.string.settings_keep_screen_on_summary),
                                    checked = settings.keepScreenOn,
                                    modifier = rowBounds,
                                    onToggle = { settings.updateKeepScreenOn(!settings.keepScreenOn) },
                                )
                                TvStackToggleRow(
                                    pos = SegmentPos.Middle,
                                    title = tvUiTr("Aktarım İstatistikleri", "Transfer Statistics"),
                                    subtitle = tvUiTr("Veri miktarı, hız ve başarı oranını kaydet", "Track data volume, speed & success rate"),
                                    checked = settings.statsEnabled,
                                    modifier = rowBounds,
                                    onToggle = { settings.updateStatsEnabled(!settings.statsEnabled) },
                                )
                                TvStackActionRow(
                                    pos = SegmentPos.Bottom,
                                    title = tvUiTr("Önbelleği Temizle", "Clear Cache"),
                                    subtitle = when {
                                        cacheBytes < 0L -> tvUiTr("Hesaplanıyor…", "Calculating…")
                                        cacheBytes == 0L -> tvUiTr("Önbellek temiz", "Cache is clean")
                                        else -> "${FileStore.sizeText(cacheBytes)} · ${tvUiTr("Temizlemek için tıkla", "Click to clear")}"
                                    },
                                    icon = Icons.Filled.Delete,
                                    modifier = bottomRowBounds,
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
                                TvStackToggleRow(
                                    pos = SegmentPos.Top,
                                    title = stringResource(R.string.settings_auto_accept),
                                    subtitle = stringResource(R.string.settings_auto_accept_summary),
                                    checked = settings.autoAccept,
                                    modifier = topRowBounds,
                                    onToggle = { settings.updateAutoAccept(!settings.autoAccept) },
                                )

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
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
                                                        modifier = rowBounds,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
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
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            modes.forEachIndexed { idx, (mode, label) ->
                                                val sel = settings.installerMode == mode
                                                TvActionPill(
                                                    label = label,
                                                    containerColor = if (sel) scheme.primary else scheme.surfaceContainerHigh,
                                                    contentColor = if (sel) scheme.onPrimary else scheme.onSurface,
                                                    onClick = { settings.updateInstallerMode(mode) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .focusProperties {
                                                            if (idx == 0) left = activeTabFocus
                                                            if (idx == modes.lastIndex) right = FocusRequester.Cancel
                                                        },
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
                                TvStackActionRow(
                                    pos = SegmentPos.Middle,
                                    title = tvUiTr("Sessiz Kurulum Yetkisi (Root / Shizuku)", "Silent Install Access (Root / Shizuku)"),
                                    subtitle = bypassSummary,
                                    icon = Icons.Filled.Build,
                                    modifier = rowBounds,
                                    onClick = onOpenPrivilegeSheet,
                                )

                                TvStackActionRow(
                                    pos = SegmentPos.Bottom,
                                    title = stringResource(R.string.settings_permissions),
                                    subtitle = stringResource(
                                        if (permissionsGranted) R.string.settings_permissions_granted
                                        else R.string.settings_permissions_missing,
                                    ),
                                    icon = if (permissionsGranted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                    modifier = bottomRowBounds,
                                    onClick = { openAppDetails(ctx) },
                                )
                            }

                            TvSettingsTab.Identity -> {
                                val editNameFocus = remember { FocusRequester() }
                                TvStackActionRow(
                                    pos = SegmentPos.Single,
                                    title = stringResource(R.string.settings_device_name),
                                    subtitle = deviceName,
                                    icon = Icons.Filled.Edit,
                                    modifier = Modifier
                                        .focusRequester(editNameFocus)
                                        .then(singleRowBounds),
                                    onClick = {
                                        onRememberFocus(editNameFocus)
                                        onEditName()
                                    },
                                )
                            }

                            TvSettingsTab.Updates -> {
                                TvAboutHeroCard(versionName = appVersion, versionCode = appVersionCode)
                                Spacer(Modifier.height(6.dp))

                                TvInlineUpdateCard(
                                    appVersion = appVersion,
                                    state = updateUiState,
                                    downloading = downloadingUpdate,
                                    progress = downloadProgress,
                                    leftFocus = activeTabFocus,
                                    onRememberFocus = onRememberFocus,
                                    onCheck = ::runUpdateCheck,
                                    onDownloadInstall = { rel ->
                                        val url = rel.phoneApkUrl
                                        if (url == null) {
                                            runCatching {
                                                ctx.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(rel.htmlUrl))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                )
                                            }
                                            return@TvInlineUpdateCard
                                        }
                                        if (downloadingUpdate) return@TvInlineUpdateCard
                                        downloadingUpdate = true
                                        downloadProgress = 0f
                                        scope.launch {
                                            val outcome = downloadVerifiedApk(
                                                ctx = ctx,
                                                url = url,
                                                tag = rel.tag,
                                                assetName = rel.phoneApkName,
                                                directSha256 = rel.phoneApkSha256,
                                                checksumsUrl = rel.checksumsUrl,
                                                onProgress = { downloadProgress = it },
                                            )
                                            downloadingUpdate = false
                                            when (outcome) {
                                                is DownloadOutcome.Success -> {
                                                    ApkBundleInstaller.installFile(ctx, outcome.file)?.let { err ->
                                                        Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                                DownloadOutcome.MissingManifest -> {
                                                    Toast.makeText(
                                                        ctx,
                                                        tvUiTr(
                                                            "Sürümde SHA-256 doğrulama özeti bulunamadı. Kurulum engellendi.",
                                                            "Missing SHA-256 manifest. Installation blocked.",
                                                        ),
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                }
                                                DownloadOutcome.IntegrityFailed -> {
                                                    Toast.makeText(
                                                        ctx,
                                                        tvUiTr(
                                                            "SHA-256 bütünlük doğrulaması başarısız. Kurulum iptal edildi.",
                                                            "SHA-256 verification failed. Installation aborted.",
                                                        ),
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                }
                                                DownloadOutcome.SignatureFailed -> {
                                                    Toast.makeText(
                                                        ctx,
                                                        tvUiTr(
                                                            "APK geliştirici imzası eşleşmiyor. Kurulum engellendi.",
                                                            "APK signing certificate mismatch. Installation blocked.",
                                                        ),
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                }
                                                DownloadOutcome.NetworkFailed -> {
                                                    Toast.makeText(
                                                        ctx,
                                                        tvUiTr("Güncelleme indirilemedi.", "Failed to download update."),
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                )

                                val loadedRel = (updateUiState as? TvUpdateUiState.Loaded)?.takeIf { it.hasUpdate }?.release
                                AnimatedVisibility(
                                    visible = loadedRel != null && loadedRel.notes.isNotBlank(),
                                    enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                                    exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                                ) {
                                    loadedRel?.let { rel ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = scheme.surfaceContainerHigh,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = "${rel.tag} · ${tvUiTr("Yenilikler", "Changelog")}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = scheme.primary,
                                                )
                                                Text(
                                                    text = rel.notes.trim(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurface,
                                                )
                                            }
                                        }
                                    }
                                }

                                TvStackToggleRow(
                                    pos = if (!isRealTv) SegmentPos.Middle else SegmentPos.Bottom,
                                    title = tvUiTr("Otomatik Güncelleme Kontrolü", "Automatic Update Checks"),
                                    subtitle = tvUiTr("Günde bir kez yeni sürüm bildirimi göster", "Check once a day for new releases"),
                                    checked = autoUpdate,
                                    modifier = if (!isRealTv) rowBounds else bottomRowBounds,
                                    onToggle = {
                                        val next = !autoUpdate
                                        autoUpdate = next
                                        UpdatePrefs.setAutoCheckEnabled(ctx, next)
                                    },
                                )
                                if (!isRealTv) {
                                    TvFocusableCard(
                                        onClick = onExitTvPreview,
                                        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                                        containerColor = scheme.primaryContainer,
                                        focusedContainerColor = scheme.primary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(bottomRowBounds),
                                    ) { focused ->
                                        val tint = if (focused) scheme.onPrimary else scheme.onPrimaryContainer
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 13.dp),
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
}

@Composable
private fun TvInlineUpdateCard(
    appVersion: String,
    state: TvUpdateUiState,
    downloading: Boolean,
    progress: Float,
    leftFocus: FocusRequester,
    onRememberFocus: (FocusRequester) -> Unit,
    onCheck: () -> Unit,
    onDownloadInstall: (ReleaseInfo) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    val checkingAnchor = remember { FocusRequester() }
    val actionBtnFocus = remember { FocusRequester() }
    var refocusAfterCheck by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        if (state !is TvUpdateUiState.Checking && state !is TvUpdateUiState.Idle && refocusAfterCheck) {
            delay(50)
            runCatching { actionBtnFocus.requestFocus() }
            refocusAfterCheck = false
        }
    }

    fun triggerCheckKeepingFocus() {
        refocusAfterCheck = true
        runCatching { checkingAnchor.requestFocus() }
        onCheck()
    }

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
        color = scheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = motion.defaultSpatialSpec()),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(1.dp)
                    .focusRequester(checkingAnchor)
                    .focusable(),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "K-Share TV",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        val subtitle = when (state) {
                            TvUpdateUiState.Idle, TvUpdateUiState.Checking ->
                                tvUiTr("Güncellemeler denetleniyor…", "Checking for updates…")
                            is TvUpdateUiState.Error -> state.message
                            is TvUpdateUiState.Loaded -> {
                                if (state.hasUpdate) {
                                    val sz = if (state.release.phoneApkSize > 0L) " · ${FileStore.sizeText(state.release.phoneApkSize)}" else ""
                                    "v$appVersion → ${state.release.tag}$sz"
                                } else {
                                    tvUiTr("v$appVersion · En güncel sürüm yüklü", "v$appVersion · Up to date")
                                }
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state is TvUpdateUiState.Error) scheme.error else scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val btnMod = Modifier
                        .focusRequester(actionBtnFocus)
                        .focusProperties {
                            left = leftFocus
                            right = FocusRequester.Cancel
                            up = FocusRequester.Cancel
                        }

                    when (state) {
                        TvUpdateUiState.Idle, TvUpdateUiState.Checking -> {
                            LoadingIndicator(Modifier.size(34.dp))
                        }
                        is TvUpdateUiState.Error -> {
                            TvActionPill(
                                label = tvUiTr("Tekrar Dene", "Retry"),
                                icon = Icons.Filled.Refresh,
                                containerColor = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                                onClick = ::triggerCheckKeepingFocus,
                                modifier = btnMod,
                            )
                        }
                        is TvUpdateUiState.Loaded -> {
                            if (state.hasUpdate) {
                                TvActionPill(
                                    label = if (downloading) "%${(progress * 100).toInt()}" else tvUiTr("Güncelle", "Update"),
                                    icon = if (downloading) null else Icons.Filled.Refresh,
                                    containerColor = scheme.primary,
                                    contentColor = scheme.onPrimary,
                                    onClick = {
                                        if (!downloading) {
                                            onRememberFocus(actionBtnFocus)
                                            onDownloadInstall(state.release)
                                        }
                                    },
                                    modifier = btnMod,
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Surface(shape = CircleShape, color = scheme.primaryContainer) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = scheme.onPrimaryContainer,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = tvUiTr("Güncel", "Up to date"),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = scheme.onPrimaryContainer,
                                            )
                                        }
                                    }
                                    TvActionPill(
                                        label = tvUiTr("Denetle", "Check"),
                                        icon = Icons.Filled.Refresh,
                                        containerColor = scheme.surfaceContainerHigh,
                                        contentColor = scheme.onSurface,
                                        onClick = ::triggerCheckKeepingFocus,
                                        modifier = btnMod,
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = downloading,
                    enter = expandVertically(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                    exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearWavyProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = tvUiTr(
                                "K-Share TV indiriliyor… %${(progress * 100).toInt()}",
                                "Downloading K-Share TV… ${(progress * 100).toInt()}%",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvAboutHeroCard(versionName: String, versionCode: Long) {
    val scheme = MaterialTheme.colorScheme
    // State doğrudan graphicsLayer içinde okunur -> 0 recomposition (TV performansı)
    val spinTransition = rememberInfiniteTransition(label = "tvAboutSpin")
    val spinState = spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 24_000, easing = LinearEasing)),
        label = "spin",
    )
    val badgeShape = remember { SettingsPolygonShape(settingsBadgePolygon) }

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
                            rotationZ = spinState.value
                            shape = badgeShape
                            clip = true
                        }
                        .background(scheme.primaryContainer),
                )
                LogoGlyph(38.dp, scheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "K-Share TV",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                        Text(
                            text = "v$versionName ($versionCode)",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.about_tagline),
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

@Composable
private fun TvExpressiveThemePicker(
    labels: List<String>,
    selectedIndex: Int,
    leftFocus: FocusRequester,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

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
                animationSpec = motion.fastSpatialSpec(),
                label = "tvThemeStartR",
            )
            val endR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == labels.lastIndex -> 20.dp
                    else -> 8.dp
                },
                animationSpec = motion.fastSpatialSpec(),
                label = "tvThemeEndR",
            )
            val segShape = RoundedCornerShape(
                topStart = startR.coerceAtLeast(0.dp),
                bottomStart = startR.coerceAtLeast(0.dp),
                topEnd = endR.coerceAtLeast(0.dp),
                bottomEnd = endR.coerceAtLeast(0.dp),
            )
            TvFocusableCard(
                onClick = { onSelect(index) },
                shape = segShape,
                containerColor = if (selected) scheme.primary else scheme.surfaceContainerHighest,
                focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .focusProperties {
                        up = FocusRequester.Cancel
                        if (index == 0) left = leftFocus
                        if (index == labels.lastIndex) right = FocusRequester.Cancel
                    },
            ) { focused ->
                val fg = when {
                    selected -> scheme.onPrimary
                    focused -> scheme.onPrimaryContainer
                    else -> scheme.onSurfaceVariant
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedVisibility(
                        visible = selected,
                        enter = fadeIn(motion.fastEffectsSpec()) + expandHorizontally(motion.fastSpatialSpec()),
                        exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.fastSpatialSpec()),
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    TvFocusableCard(
        onClick = onClick,
        shape = CircleShape,
        containerColor = if (selected) scheme.primaryContainer else Color.Transparent,
        focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer.copy(alpha = 0.65f),
        modifier = modifier.fillMaxWidth(),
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
private fun TvStackActionRow(
    pos: SegmentPos,
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val topR = if (pos == SegmentPos.Single || pos == SegmentPos.Top) 24.dp else 6.dp
    val botR = if (pos == SegmentPos.Single || pos == SegmentPos.Bottom) 24.dp else 6.dp
    val shape = RoundedCornerShape(
        topStart = topR,
        topEnd = topR,
        bottomStart = botR,
        bottomEnd = botR,
    )

    TvFocusableCard(
        onClick = onClick,
        shape = shape,
        containerColor = scheme.surfaceContainerLow,
        focusedContainerColor = scheme.primaryContainer.copy(alpha = 0.5f),
        modifier = modifier.fillMaxWidth(),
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
    val topBarFocus = remember { FocusRequester() }
    val hasReset = store.snapshot.overall.totalCount > 0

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
                    modifier = Modifier
                        .focusRequester(topBarFocus)
                        .focusProperties { up = FocusRequester.Cancel },
                )
                TvActionPill(
                    label = tvUiTr("Günlük", "Daily"),
                    containerColor = if (showDaily) scheme.primary else scheme.surfaceContainerHigh,
                    contentColor = if (showDaily) scheme.onPrimary else scheme.onSurface,
                    onClick = { showDaily = true },
                    modifier = Modifier.focusProperties {
                        up = FocusRequester.Cancel
                        if (!hasReset) right = FocusRequester.Cancel
                    },
                )
                if (hasReset) {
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
                        modifier = Modifier.focusProperties {
                            up = FocusRequester.Cancel
                            right = FocusRequester.Cancel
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
                        modifier = Modifier.focusProperties { right = FocusRequester.Cancel },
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
                        val ratio = if (point.bucket.totalBytes > 0L) {
                            (point.bucket.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.14f, 1f)
                        } else {
                            0.08f
                        }
                        val barColor = when {
                            isSel -> scheme.primary
                            point.bucket.totalBytes > 0L -> lerp(
                                scheme.primaryContainer.copy(alpha = 0.55f),
                                scheme.primary,
                                ratio,
                            )
                            else -> scheme.surfaceContainerHighest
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
                                .fillMaxHeight()
                                .focusProperties {
                                    up = topBarFocus
                                    down = FocusRequester.Cancel
                                    if (idx == days.lastIndex) right = FocusRequester.Cancel
                                },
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
                                            .fillMaxHeight(ratio)
                                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                                            .background(barColor),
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
