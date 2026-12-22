@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kshare.core.FileStore
import com.kshare.core.WifiHelper
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private const val REPO_URL = "https://github.com/kazikate/K-Share"
private const val PROFILE_URL = "https://github.com/kazikate"
private const val ISSUES_URL = "https://github.com/kazikate/K-Share/issues"
private const val LICENSE_URL = "https://github.com/kazikate/K-Share/blob/main/LICENSE"

private enum class InfoDialog { Privacy, Licenses }
private enum class SegmentPos { Single, Top, Middle, Bottom }

private fun setTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

internal object KShareCacheManager {
    private val tempFolderNames = setOf("shared_apps", "shared_zips", "shared_text", "updates")

    suspend fun totalSizeBytes(ctx: Context): Long = withContext(Dispatchers.IO) {
        dirSize(ctx.cacheDir)
    }

    suspend fun clearAll(ctx: Context): Long = withContext(Dispatchers.IO) {
        val before = dirSize(ctx.cacheDir)
        ctx.cacheDir.listFiles()?.forEach { f ->
            runCatching { f.deleteRecursively() }
        }
        val after = dirSize(ctx.cacheDir)
        (before - after).coerceAtLeast(0L)
    }

    suspend fun pruneOldTempFiles(ctx: Context, maxAgeMs: Long = 24L * 60L * 60L * 1000L) =
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - maxAgeMs
            ctx.cacheDir.listFiles()?.forEach { child ->
                if (child.isDirectory &&
                    (child.name in tempFolderNames || child.name.startsWith("kshare_inst_"))
                ) {
                    pruneDir(child, cutoff)
                }
            }
        }

    private fun pruneDir(dir: File, cutoffMs: Long) {
        dir.listFiles()?.forEach { f ->
            if (f.isDirectory) {
                pruneDir(f, cutoffMs)
                if (f.listFiles().isNullOrEmpty() && f.lastModified() < cutoffMs) {
                    runCatching { f.delete() }
                }
            } else if (f.lastModified() < cutoffMs) {
                runCatching { f.delete() }
            }
        }
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}

private val settingsBadgePolygon: RoundedPolygon by lazy {
    RoundedPolygon.star(numVerticesPerRadius = 9, innerRadius = 0.86f, rounding = CornerRounding(0.5f))
}

private class SettingsPolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val r = size.minDimension / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        Morph(polygon, polygon).asCubics(0f).forEachIndexed { i, c ->
            if (i == 0) path.moveTo(cx + c.anchor0X * r, cy + c.anchor0Y * r)
            path.cubicTo(
                cx + c.control0X * r, cy + c.control0Y * r,
                cx + c.control1X * r, cy + c.control1Y * r,
                cx + c.anchor1X * r, cy + c.anchor1Y * r,
            )
        }
        path.close()
        return Outline.Generic(path)
    }
}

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
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    var dialog by remember { mutableStateOf<InfoDialog?>(null) }
    var showTrustedSheet by remember { mutableStateOf(false) }
    var showInstallerSheet by remember { mutableStateOf(false) }
    var showPrivilegeSheet by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }
    var showStatsSheet by remember { mutableStateOf(false) }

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
                    AboutHeroCard(versionName = versionName, versionCode = versionCode)
                    Spacer(Modifier.height(10.dp))
                }
                item {
                    SettingRow(
                        pos = SegmentPos.Top,
                        icon = Icons.Filled.Refresh,
                        iconContainer = scheme.primaryContainer,
                        iconContent = scheme.onPrimaryContainer,
                        title = setTr("Güncellemeleri Denetle", "Check for Updates"),
                        summary = setTr("Telefon ve Wear OS sürümünü kontrol et", "Check Phone & Wear OS updates"),
                        onClick = { showUpdateSheet = true },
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

@Composable
private fun InstallerPickerSheet(
    current: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = remember {
        listOf(
            AppSettings.INSTALLER_DEFAULT to setTr("Sistemin varsayılan yükleyicisini kullan", "Use system default handler"),
            AppSettings.INSTALLER_SYSTEM to setTr("Android yerleşik PackageInstaller oturumu", "Android built-in PackageInstaller"),
            AppSettings.INSTALLER_KSHARE to setTr("M3 Expressive alt pencere yükleyicisi", "M3 Expressive bottom sheet installer"),
            AppSettings.INSTALLER_ROOT to setTr("su ile sistem penceresini atlayarak kur", "Silent install via Root (su)"),
            AppSettings.INSTALLER_SHIZUKU to setTr("Shizuku ile sistem penceresini atlayarak kur", "Silent install via Shizuku"),
            AppSettings.INSTALLER_DHIZUKU to setTr(
                if (InstallerPrivileges.isDhizukuInstalled(ctx)) "Dhizuku kurulu" else "Dhizuku (kurulu değil)",
                if (InstallerPrivileges.isDhizukuInstalled(ctx)) "Dhizuku installed" else "Dhizuku (not installed)",
            ),
            AppSettings.INSTALLER_INSTALLERX to setTr(
                if (InstallerPrivileges.findInstallerXPackage(ctx) != null) "InstallerX Revived kurulu" else "InstallerX Revived (kurulu değil)",
                if (InstallerPrivileges.findInstallerXPackage(ctx) != null) "InstallerX Revived installed" else "InstallerX Revived (not installed)",
            ),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = setTr("Paket Yükleyici Seç", "Select Package Installer"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(14.dp))
            val listState = rememberLazyListState()
            SheetScrollFadeBox(
                listState = listState,
                fadeColor = scheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    items(options.size) { idx ->
                        val (mode, desc) = options[idx]
                        val shape = when (idx) {
                            0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                            options.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                            else -> RoundedCornerShape(6.dp)
                        }
                        val sel = mode == current
                        Surface(
                            shape = shape,
                            color = if (sel) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                            contentColor = if (sel) scheme.onSecondaryContainer else scheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .clickable { onSelect(mode) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = installerModeLabel(mode),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    )
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (sel) scheme.onSecondaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                    )
                                }
                                if (sel) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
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
private fun PrivilegeAccessSheet(
    settings: AppSettings,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var rootGranted by remember { mutableStateOf<Boolean?>(null) }
    var shizukuRunning by remember { mutableStateOf(InstallerPrivileges.isShizukuRunning()) }
    var shizukuGranted by remember { mutableStateOf(InstallerPrivileges.isShizukuGranted()) }

    LaunchedEffect(Unit) {
        shizukuRunning = InstallerPrivileges.isShizukuRunning()
        shizukuGranted = InstallerPrivileges.isShizukuGranted()
    }

    DisposableEffect(Unit) {
        val listener = Shizuku.OnRequestPermissionResultListener { code, res ->
            if (code == InstallerPrivileges.SHIZUKU_REQ_CODE) {
                shizukuRunning = InstallerPrivileges.isShizukuRunning()
                shizukuGranted = res == android.content.pm.PackageManager.PERMISSION_GRANTED
                if (shizukuGranted) {
                    settings.updateBypassBackend(AppSettings.BYPASS_SHIZUKU)
                }
            }
        }
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
        onDispose { runCatching { Shizuku.removeRequestPermissionResultListener(listener) } }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = setTr("Sistem Penceresini Atla", "Bypass System Dialog"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = setTr(
                    "K-Share Paket Yükleyici'de Kur'a bastığında Android onay penceresini atlamak için Root veya Shizuku yetkisi verebilirsin.",
                    "Grant Root or Shizuku access to install APKs silently from K-Share Package Installer without the system confirmation popup.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            val modes = listOf(
                AppSettings.BYPASS_NONE to setTr("Kapalı", "Off"),
                AppSettings.BYPASS_ROOT to "Root",
                AppSettings.BYPASS_SHIZUKU to "Shizuku",
            )
            ExpressiveThemePicker(
                labels = modes.map { it.second },
                selectedIndex = modes.indexOfFirst { it.first == settings.bypassBackend }.coerceAtLeast(0),
                onSelect = { idx -> settings.updateBypassBackend(modes[idx].first) },
            )

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Root (su)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = when (rootGranted) {
                                true -> setTr("Root yetkisi aktif", "Root access granted")
                                false -> setTr("Root yetkisi alınamadı", "Root access denied")
                                null -> setTr("Yetki istemek için dokun", "Tap to request/test Root")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (rootGranted == true) scheme.primary else scheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val ok = InstallerPrivileges.checkRoot()
                                rootGranted = ok
                                if (ok) {
                                    settings.updateBypassBackend(AppSettings.BYPASS_ROOT)
                                    Toast.makeText(ctx, setTr("Root yetkisi doğrulandı!", "Root granted!"), Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(ctx, setTr("Root yetkisi alınamadı.", "Root access failed."), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        shape = CircleShape,
                    ) {
                        Text(setTr("Yetki Ver", "Grant"))
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Shizuku", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = when {
                                shizukuGranted -> setTr("Shizuku yetkisi aktif", "Shizuku access granted")
                                shizukuRunning -> setTr("Servis çalışıyor · İzin bekleniyor", "Running · Permission needed")
                                InstallerPrivileges.isShizukuInstalled(ctx) -> setTr("Shizuku servisi başlatılmamış", "Shizuku is not running")
                                else -> setTr("Shizuku cihazda kurulu değil", "Shizuku is not installed")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (shizukuGranted) scheme.primary else scheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = {
                            if (shizukuGranted) {
                                settings.updateBypassBackend(AppSettings.BYPASS_SHIZUKU)
                                Toast.makeText(ctx, setTr("Shizuku zaten aktif!", "Shizuku already active!"), Toast.LENGTH_SHORT).show()
                            } else if (!InstallerPrivileges.requestShizukuPermission()) {
                                Toast.makeText(
                                    ctx,
                                    setTr("Önce Shizuku uygulamasından servisi başlat.", "Start Shizuku service first."),
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        shape = CircleShape,
                    ) {
                        Text(if (shizukuGranted) setTr("Aktif", "Active") else setTr("İzin Ver", "Authorize"))
                    }
                }
            }
        }
    }
}

@Composable
private fun TrustedDevicesSheet(
    devices: List<String>,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val badgeShape = remember { SettingsPolygonShape(settingsBadgePolygon) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = setTr("Güvenilir Cihazlar", "Trusted Devices"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = setTr(
                    "Bu listedeki cihazlardan gelen dosyalar onay istemeden kabul edilir. Yeni cihaz eklemek için gelen istek ekranında \"Bu cihaza güven\" seçeneğini aç.",
                    "Files from devices in this list are accepted automatically. Enable \"Trust this device\" on an incoming transfer to add one.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            if (devices.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(badgeShape)
                                .background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text(
                            text = setTr("Henüz güvenilir cihaz yok", "No trusted devices yet"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = setTr(
                                "Sık aktarım yaptığın cihazları tek dokunuşla buraya ekleyebilirsin.",
                                "Add devices you frequently transfer with for one-tap receiving.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                val listState = rememberLazyListState()
                SheetScrollFadeBox(
                    listState = listState,
                    fadeColor = scheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(devices, key = { it }) { name ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { onRemove(name) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = scheme.error,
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

private fun checkLiveUpdatesAllowed(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 36) return true
    return runCatching {
        ctx.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
    }.getOrDefault(false)
}

private fun openLiveUpdatesSettings(ctx: Context) {
    val specific = Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { ctx.startActivity(specific); true }.getOrDefault(false)
    if (!opened) {
        val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(fallback) }.onFailure { openAppDetails(ctx) }
    }
}

@Composable
private fun SettingsCollapsingTopBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    hazeState: HazeState,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val collapsedHeight = 64.dp
    val expandedHeight = 144.dp
    val maxOffsetPx = with(density) { (expandedHeight - collapsedHeight).toPx() }

    SideEffect {
        if (scrollBehavior.state.heightOffsetLimit != -maxOffsetPx) {
            scrollBehavior.state.heightOffsetLimit = -maxOffsetPx
        }
    }

    val fraction = scrollBehavior.state.collapsedFraction.coerceIn(0f, 1f)
    val glassStrength = maxOf(fraction, scrollBehavior.state.overlappedFraction).coerceIn(0f, 1f)
    val currentHeight = lerp(expandedHeight, collapsedHeight, fraction)
    val titleSize = lerp(34.sp, 22.sp, fraction)
    val titleStart = lerp(20.dp, 64.dp, fraction)
    val titleTop = lerp(expandedHeight - collapsedHeight, 0.dp, fraction)
    val barColor = scheme.background

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostedBar(
                hazeState = hazeState,
                color = barColor,
                strength = glassStrength,
                tintAlpha = 0.58f,
                blurRadius = 26.dp,
                progressive = true,
            ),
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(currentHeight),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .height(collapsedHeight)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                FilledTonalIconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = titleTop, start = titleStart, end = 16.dp)
                    .height(collapsedHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = title,
                    fontSize = titleSize,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AboutHeroCard(versionName: String, versionCode: Long) {
    val scheme = MaterialTheme.colorScheme
    val spinTransition = rememberInfiniteTransition(label = "aboutBadgeSpin")
    val spin by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 24_000, easing = LinearEasing)),
        label = "spin",
    )
    val badgeShape = remember { SettingsPolygonShape(settingsBadgePolygon) }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = spin }
                        .clip(badgeShape)
                        .background(scheme.primaryContainer),
                )
                LogoGlyph(48.dp, scheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "K-Share",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = CircleShape,
                color = scheme.secondaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.about_version, versionName, versionCode),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ExpressiveThemePicker(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shapeSpring = spring<Dp>(dampingRatio = 0.65f, stiffness = 420f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = selectedIndex == index
            val startR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == 0 -> 20.dp
                    else -> 8.dp
                },
                animationSpec = shapeSpring,
                label = "segStart",
            )
            val endR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == labels.lastIndex -> 20.dp
                    else -> 8.dp
                },
                animationSpec = shapeSpring,
                label = "segEnd",
            )
            val container by animateColorAsState(
                targetValue = if (selected) scheme.primary else scheme.surfaceContainerHighest,
                animationSpec = tween(220),
                label = "segBg",
            )
            val content by animateColorAsState(
                targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                animationSpec = tween(220),
                label = "segFg",
            )
            val segShape = RoundedCornerShape(
                topStart = startR.coerceAtLeast(0.dp),
                bottomStart = startR.coerceAtLeast(0.dp),
                topEnd = endR.coerceAtLeast(0.dp),
                bottomEnd = endR.coerceAtLeast(0.dp),
            )

            Surface(
                shape = segShape,
                color = container,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(segShape)
                    .clickable { onSelect(index) },
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedVisibility(
                        visible = selected,
                        enter = fadeIn(tween(180)) + expandHorizontally(),
                        exit = fadeOut(tween(120)) + shrinkHorizontally(),
                    ) {
                        Row {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = content,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp),
    )
}

@Composable
private fun SegmentCard(
    pos: SegmentPos,
    detached: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val morphSpring = spring<Dp>(dampingRatio = 0.72f, stiffness = 460f)

    val topTarget = when {
        detached -> 26.dp
        pos == SegmentPos.Single || pos == SegmentPos.Top -> 24.dp
        pressed && onClick != null -> 16.dp
        else -> 6.dp
    }
    val bottomTarget = when {
        detached -> 26.dp
        pos == SegmentPos.Single || pos == SegmentPos.Bottom -> 24.dp
        pressed && onClick != null -> 16.dp
        else -> 6.dp
    }
    val topR by animateDpAsState(topTarget, morphSpring, label = "segTopR")
    val bottomR by animateDpAsState(bottomTarget, morphSpring, label = "segBotR")
    val safeTop = topR.coerceAtLeast(0.dp)
    val safeBottom = bottomR.coerceAtLeast(0.dp)
    val shape = RoundedCornerShape(
        topStart = safeTop,
        topEnd = safeTop,
        bottomStart = safeBottom,
        bottomEnd = safeBottom,
    )
    val bg by animateColorAsState(
        targetValue = if (pressed && onClick != null) scheme.surfaceContainerHighest else scheme.surfaceContainer,
        animationSpec = tween(140),
        label = "segCardBg",
    )

    Surface(
        shape = shape,
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}

@Composable
private fun IconBadge(
    container: Color,
    content: Color,
    icon: ImageVector? = null,
    customGlyph: (@Composable (Color) -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        if (customGlyph != null) {
            customGlyph(content)
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SettingRow(
    pos: SegmentPos,
    iconContainer: Color,
    iconContent: Color,
    title: String,
    icon: ImageVector? = null,
    customGlyph: (@Composable (Color) -> Unit)? = null,
    summary: String? = null,
    detached: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    SegmentCard(pos = pos, detached = detached, onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(
                container = iconContainer,
                content = iconContent,
                icon = icon,
                customGlyph = customGlyph,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                if (summary != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            } else if (onClick != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    pos: SegmentPos,
    iconContainer: Color,
    iconContent: Color,
    title: String,
    summary: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    customGlyph: (@Composable (Color) -> Unit)? = null,
) {
    SettingRow(
        pos = pos,
        icon = icon,
        customGlyph = customGlyph,
        iconContainer = iconContainer,
        iconContent = iconContent,
        title = title,
        summary = summary,
        detached = checked,
        onClick = { onChange(!checked) },
        trailing = {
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
        },
    )
}

@Composable
private fun InfoAlert(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

@Composable
private fun StatsBarGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val barW = w * 0.21f
        val r = CornerRadius(barW / 2f, barW / 2f)
        drawRoundRect(color, Offset(w * 0.12f, h * 0.50f), Size(barW, h * 0.38f), r)
        drawRoundRect(color, Offset(w * 0.40f, h * 0.22f), Size(barW, h * 0.66f), r)
        drawRoundRect(color, Offset(w * 0.68f, h * 0.36f), Size(barW, h * 0.52f), r)
    }
}

@Composable
private fun ContrastGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        val stroke = s * 0.105f
        val r = (s - stroke) / 2f - s * 0.04f
        val tl = Offset(size.width / 2f - r, size.height / 2f - r)
        val sz = Size(r * 2f, r * 2f)
        drawCircle(
            color = color,
            radius = r,
            center = Offset(size.width / 2f, size.height / 2f),
            style = Stroke(width = stroke),
        )
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = tl,
            size = sz,
        )
    }
}

@Composable
private fun LightbulbGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.095f
        val st = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val r = w * 0.29f
        val cx = w * 0.5f
        val cy = h * 0.37f
        val bulb = Path().apply {
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(
                    left = cx - r,
                    top = cy - r,
                    right = cx + r,
                    bottom = cy + r,
                ),
                startAngleDegrees = 135f,
                sweepAngleDegrees = 270f,
                forceMoveTo = false,
            )
            lineTo(w * 0.62f, h * 0.69f)
            lineTo(w * 0.38f, h * 0.69f)
            close()
        }
        drawPath(bulb, color, style = st)
        drawLine(color, Offset(w * 0.39f, h * 0.80f), Offset(w * 0.61f, h * 0.80f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.43f, h * 0.90f), Offset(w * 0.57f, h * 0.90f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
private fun LogoGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val stroke = w * 0.14f
        val inset = stroke / 2f + w * 0.1f
        val d = w - inset * 2f
        val tl = Offset(inset, inset)
        val sz = Size(d, d)
        drawArc(color, 200f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, 20f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(color, radius = w * 0.09f, center = Offset(w / 2f, size.height / 2f))
    }
}

private fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(ctx, ctx.getString(R.string.error_open_link), Toast.LENGTH_SHORT).show()
    }
}

private fun openAppDetails(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: Exception) {
        Toast.makeText(ctx, ctx.getString(R.string.error_open_settings), Toast.LENGTH_SHORT).show()
    }
}
