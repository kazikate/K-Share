@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalComposeUiApi::class,
)

package com.kshare.phone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.kshare.core.FileStore
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

private const val LATEST_RELEASE_API = "https://api.github.com/repos/kazikate/K-Share/releases/latest"
private const val WEAR_DATA_PATH = "/kshare/wear_version"
private const val WEAR_MSG_GET_VERSION = "/kshare/get_version"
private const val WEAR_MSG_VERSION_REPLY = "/kshare/version_reply"
private const val MAX_APK_DOWNLOAD_BYTES = 256L * 1024L * 1024L
private const val MAX_CHECKSUM_BYTES = 64 * 1024
private const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

private fun updTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

object UpdatePrefs {
    private const val PREFS_NAME = "kshare_update_prefs"
    private const val KEY_AUTO_CHECK = "auto_check_enabled"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_SKIPPED_TAG = "skipped_tag"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAutoCheckEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_AUTO_CHECK, true)

    fun setAutoCheckEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
    }

    fun shouldAutoCheckNow(ctx: Context): Boolean {
        if (!isAutoCheckEnabled(ctx)) return false
        val last = prefs(ctx).getLong(KEY_LAST_CHECK_MS, 0L)
        return (System.currentTimeMillis() - last) >= AUTO_CHECK_INTERVAL_MS
    }

    fun markCheckedNow(ctx: Context) {
        prefs(ctx).edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()
    }

    fun getSkippedTag(ctx: Context): String? = prefs(ctx).getString(KEY_SKIPPED_TAG, null)

    fun setSkippedTag(ctx: Context, tag: String?) {
        prefs(ctx).edit().putString(KEY_SKIPPED_TAG, tag).apply()
    }
}

data class ReleaseInfo(
    val tag: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val phoneApkUrl: String?,
    val phoneApkName: String?,
    val phoneApkSize: Long,
    val phoneApkSha256: String?,
    val wearApkUrl: String?,
    val wearApkName: String?,
    val wearApkSize: Long,
    val wearApkSha256: String?,
    val checksumsUrl: String?,
)

internal sealed interface DownloadOutcome {
    data class Success(val file: File) : DownloadOutcome
    data object MissingManifest : DownloadOutcome
    data object IntegrityFailed : DownloadOutcome
    data object SignatureFailed : DownloadOutcome
    data object NetworkFailed : DownloadOutcome
}

private sealed interface WatchQueryResult {
    data object Disconnected : WatchQueryResult
    data class Installed(val deviceName: String, val versionName: String) : WatchQueryResult
    data class Unknown(val deviceName: String) : WatchQueryResult
}

private sealed interface UpdateState {
    data object Checking : UpdateState
    data class Loaded(
        val release: ReleaseInfo,
        val phoneVersion: String,
        val watch: WatchQueryResult,
    ) : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Ana ekranda (ör. MainActivity içeriğinde) tek satır olarak çağrılır.
 * 24 saatte bir sessizce kontrol eder; telefonda BottomSheet, TV'de D-Pad uyumlu pop-up açar.
 */
@Composable
fun AutoUpdateCheckHost(
    currentVersion: String,
    isTv: Boolean = false,
    onSendWearApk: (Uri) -> Unit = {},
) {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<Pair<ReleaseInfo, WatchQueryResult>?>(null) }

    LaunchedEffect(currentVersion, isTv) {
        if (!UpdatePrefs.shouldAutoCheckNow(ctx)) return@LaunchedEffect

        val result = coroutineScope {
            val releaseDef = async { fetchLatestRelease() }
            val watchDef = if (isTv) null else async { queryWatchVersion(ctx) }
            val rel = releaseDef.await().getOrNull() ?: return@coroutineScope null
            val watch = watchDef?.await() ?: WatchQueryResult.Disconnected
            rel to watch
        } ?: return@LaunchedEffect

        UpdatePrefs.markCheckedNow(ctx)

        val (rel, watch) = result
        if (UpdatePrefs.getSkippedTag(ctx) == rel.tag) return@LaunchedEffect

        val appHasUpdate = UpdateVerifier.isNewerVersion(rel.tag, currentVersion)
        val watchHasUpdate = !isTv && watch is WatchQueryResult.Installed &&
            UpdateVerifier.isNewerVersion(rel.tag, watch.versionName)

        if (appHasUpdate || watchHasUpdate) {
            pending = rel to watch
        }
    }

    pending?.let { (rel, watch) ->
        if (isTv) {
            TvAutoUpdateDialog(
                currentVersion = currentVersion,
                release = rel,
                onSkipVersion = { tag ->
                    UpdatePrefs.setSkippedTag(ctx, tag)
                    pending = null
                },
                onDismiss = { pending = null },
            )
        } else {
            UpdateSheetInternal(
                currentVersion = currentVersion,
                preloadedRelease = rel,
                preloadedWatch = watch,
                isAutoPrompt = true,
                onSendWearApk = onSendWearApk,
                onSkipVersion = { tag ->
                    UpdatePrefs.setSkippedTag(ctx, tag)
                    pending = null
                },
                onDismiss = { pending = null },
            )
        }
    }
}

@Composable
private fun TvAutoUpdateDialog(
    currentVersion: String,
    release: ReleaseInfo,
    onSkipVersion: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    var downloading by remember { mutableStateOf(false) }
    var dlProgress by remember { mutableFloatStateOf(0f) }

    val skipFocus = remember { FocusRequester() }
    val laterFocus = remember { FocusRequester() }
    val updateFocus = remember { FocusRequester() }

    val enterScale = remember { Animatable(0.90f) }
    val enterAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { enterScale.animateTo(1f, motion.defaultSpatialSpec()) }
        launch { enterAlpha.animateTo(1f, motion.defaultEffectsSpec()) }
        runCatching { updateFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !downloading,
            dismissOnClickOutside = !downloading,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = scheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            modifier = Modifier
                .width(500.dp)
                .graphicsLayer {
                    scaleX = enterScale.value
                    scaleY = enterScale.value
                    alpha = enterAlpha.value
                },
        ) {
            Column(
                modifier = Modifier.padding(26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = updTr("Yeni Güncelleme Mevcut", "Update Available"),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        val sz = if (release.phoneApkSize > 0L) " · ${FileStore.sizeText(release.phoneApkSize)}" else ""
                        Text(
                            text = "K-Share TV · v$currentVersion → ${release.tag}$sz",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (release.notes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = scheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "${release.tag} · ${updTr("Yenilikler", "Changelog")}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.primary,
                            )
                            Text(
                                text = release.notes.trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface,
                            )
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
                            progress = { dlProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = updTr(
                                "K-Share TV indiriliyor… %${(dlProgress * 100).toInt()}",
                                "Downloading K-Share TV… ${(dlProgress * 100).toInt()}%",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvActionPill(
                        label = updTr("Atla", "Skip"),
                        containerColor = scheme.surfaceContainerHighest,
                        contentColor = scheme.onSurface,
                        onClick = { if (!downloading) onSkipVersion(release.tag) },
                        modifier = Modifier
                            .weight(0.9f)
                            .focusRequester(skipFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                                left = FocusRequester.Cancel
                                right = laterFocus
                            },
                    )
                    TvActionPill(
                        label = updTr("Daha Sonra", "Later"),
                        icon = Icons.Filled.Close,
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        onClick = { if (!downloading) onDismiss() },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(laterFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                                left = skipFocus
                                right = updateFocus
                            },
                    )
                    TvActionPill(
                        label = if (downloading) "%${(dlProgress * 100).toInt()}" else updTr("Güncelle", "Update"),
                        icon = if (downloading) null else Icons.Filled.Refresh,
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        onClick = {
                            if (downloading) return@TvActionPill
                            val url = release.phoneApkUrl
                            if (url == null) {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                                onDismiss()
                                return@TvActionPill
                            }
                            downloading = true
                            dlProgress = 0f
                            scope.launch {
                                val outcome = downloadVerifiedApk(
                                    ctx = ctx,
                                    url = url,
                                    tag = release.tag,
                                    assetName = release.phoneApkName,
                                    directSha256 = release.phoneApkSha256,
                                    checksumsUrl = release.checksumsUrl,
                                    onProgress = { dlProgress = it },
                                )
                                downloading = false
                                when (outcome) {
                                    is DownloadOutcome.Success -> {
                                        onDismiss()
                                        ApkBundleInstaller.installFile(ctx, outcome.file)?.let { err ->
                                            Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                    DownloadOutcome.MissingManifest -> {
                                        Toast.makeText(
                                            ctx,
                                            updTr(
                                                "Sürümde SHA-256 doğrulama özeti bulunamadı. Kurulum engellendi.",
                                                "Missing SHA-256 manifest for this release. Installation blocked.",
                                            ),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                    DownloadOutcome.IntegrityFailed -> {
                                        Toast.makeText(
                                            ctx,
                                            updTr(
                                                "SHA-256 bütünlük doğrulaması başarısız. Kurulum iptal edildi.",
                                                "SHA-256 integrity verification failed. Installation aborted.",
                                            ),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                    DownloadOutcome.SignatureFailed -> {
                                        Toast.makeText(
                                            ctx,
                                            updTr(
                                                "APK geliştirici imzası eşleşmiyor. Kurulum engellendi.",
                                                "APK signing certificate mismatch. Installation blocked.",
                                            ),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                    DownloadOutcome.NetworkFailed -> {
                                        Toast.makeText(
                                            ctx,
                                            updTr("Güncelleme indirilemedi.", "Failed to download update."),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1.15f)
                            .focusRequester(updateFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                                left = laterFocus
                                right = FocusRequester.Cancel
                            },
                    )
                }
            }
        }
    }
}

@Composable
fun UpdateSheet(
    currentVersion: String,
    onSendWearApk: (Uri) -> Unit = {},
    onDismiss: () -> Unit,
) {
    UpdateSheetInternal(
        currentVersion = currentVersion,
        preloadedRelease = null,
        preloadedWatch = null,
        isAutoPrompt = false,
        onSendWearApk = onSendWearApk,
        onSkipVersion = null,
        onDismiss = onDismiss,
    )
}

@Composable
private fun UpdateSheetInternal(
    currentVersion: String,
    preloadedRelease: ReleaseInfo?,
    preloadedWatch: WatchQueryResult?,
    isAutoPrompt: Boolean,
    onSendWearApk: (Uri) -> Unit,
    onSkipVersion: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var state by remember {
        mutableStateOf<UpdateState>(
            if (preloadedRelease != null) {
                UpdateState.Loaded(
                    release = preloadedRelease,
                    phoneVersion = currentVersion,
                    watch = preloadedWatch ?: WatchQueryResult.Disconnected,
                )
            } else {
                UpdateState.Checking
            },
        )
    }
    var downloadingTarget by remember { mutableStateOf<String?>(null) }
    var dlProgress by remember { mutableFloatStateOf(0f) }

    val downloading = downloadingTarget != null

    LaunchedEffect(preloadedRelease) {
        if (preloadedRelease != null) return@LaunchedEffect
        state = coroutineScope {
            val releaseDef = async { fetchLatestRelease() }
            val watchDef = async { queryWatchVersion(ctx) }
            val relRes = releaseDef.await()
            val watchRes = watchDef.await()
            relRes.fold(
                onSuccess = { rel ->
                    UpdatePrefs.markCheckedNow(ctx)
                    UpdateState.Loaded(rel, currentVersion, watchRes)
                },
                onFailure = { err ->
                    UpdateState.Error(err.localizedMessage ?: updTr("Bağlantı hatası.", "Connection error."))
                },
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!downloading) onDismiss() },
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
                text = if (isAutoPrompt) {
                    updTr("Yeni Güncelleme Mevcut", "Update Available")
                } else {
                    updTr("Uygulama Güncellemeleri", "App Updates")
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(14.dp))

            when (val st = state) {
                UpdateState.Checking -> {
                    Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LoadingIndicator(Modifier.size(44.dp))
                            Text(
                                text = updTr("Uygulama ve saat sürümü kontrol ediliyor…", "Checking App & Watch versions…"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                is UpdateState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = scheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = st.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onErrorContainer,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Text(stringResource(R.string.action_ok), fontWeight = FontWeight.SemiBold)
                    }
                }
                is UpdateState.Loaded -> {
                    val rel = st.release
                    val phoneHasUpdate = UpdateVerifier.isNewerVersion(rel.tag, st.phoneVersion)
                    val watchHasUpdate = when (val w = st.watch) {
                        is WatchQueryResult.Installed -> UpdateVerifier.isNewerVersion(rel.tag, w.versionName)
                        is WatchQueryResult.Unknown -> true
                        WatchQueryResult.Disconnected -> false
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // 1) K-Share (Telefon / TV) Kartı
                        UpdateTargetCard(
                            title = "K-Share",
                            subtitle = if (phoneHasUpdate) {
                                "v${st.phoneVersion} → ${rel.tag}" +
                                    if (rel.phoneApkSize > 0L) " · ${FileStore.sizeText(rel.phoneApkSize)}" else ""
                            } else {
                                "v${st.phoneVersion}"
                            },
                            isTop = true,
                            isUpToDate = !phoneHasUpdate,
                            statusLabel = if (phoneHasUpdate) updTr("Güncelle", "Update") else updTr("Güncel", "Up to date"),
                            actionEnabled = phoneHasUpdate && !downloading,
                            onAction = {
                                val url = rel.phoneApkUrl
                                if (url == null) {
                                    runCatching {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.htmlUrl)))
                                    }
                                    onDismiss()
                                } else {
                                    downloadingTarget = "app"
                                    dlProgress = 0f
                                    scope.launch {
                                        val outcome = downloadVerifiedApk(
                                            ctx = ctx,
                                            url = url,
                                            tag = rel.tag,
                                            assetName = rel.phoneApkName,
                                            directSha256 = rel.phoneApkSha256,
                                            checksumsUrl = rel.checksumsUrl,
                                            onProgress = { dlProgress = it },
                                        )
                                        downloadingTarget = null
                                        when (outcome) {
                                            is DownloadOutcome.Success -> {
                                                onDismiss()
                                                ApkBundleInstaller.installFile(ctx, outcome.file)?.let { err ->
                                                    Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                                                }
                                            }
                                            DownloadOutcome.MissingManifest -> {
                                                Toast.makeText(
                                                    ctx,
                                                    updTr(
                                                        "Sürümde SHA-256 doğrulama özeti bulunamadı. Kurulum engellendi.",
                                                        "Missing SHA-256 manifest for this release. Installation blocked.",
                                                    ),
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                            DownloadOutcome.IntegrityFailed -> {
                                                Toast.makeText(
                                                    ctx,
                                                    updTr(
                                                        "SHA-256 bütünlük doğrulaması başarısız. Kurulum iptal edildi.",
                                                        "SHA-256 integrity verification failed. Installation aborted.",
                                                    ),
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                            DownloadOutcome.SignatureFailed -> {
                                                Toast.makeText(
                                                    ctx,
                                                    updTr(
                                                        "APK geliştirici imzası eşleşmiyor. Kurulum engellendi.",
                                                        "APK signing certificate mismatch. Installation blocked.",
                                                    ),
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                            DownloadOutcome.NetworkFailed -> {
                                                Toast.makeText(
                                                    ctx,
                                                    updTr("Güncelleme indirilemedi.", "Failed to download update."),
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                        }
                                    }
                                }
                            },
                        )

                        // 2) K-Share Watch Kartı
                        val watchSubtitle = when (val w = st.watch) {
                            is WatchQueryResult.Installed -> {
                                if (watchHasUpdate) {
                                    "${w.deviceName} · v${w.versionName} → ${rel.tag}"
                                } else {
                                    "${w.deviceName} · v${w.versionName}"
                                }
                            }
                            is WatchQueryResult.Unknown ->
                                updTr("${w.deviceName} · Sürüm okunamadı", "${w.deviceName} · Version unknown")
                            WatchQueryResult.Disconnected ->
                                updTr("Saat bağlı değil", "Watch not connected")
                        }
                        val watchStatusLabel = when (st.watch) {
                            is WatchQueryResult.Installed ->
                                if (watchHasUpdate) updTr("Güncelle", "Update") else updTr("Güncel", "Up to date")
                            is WatchQueryResult.Unknown ->
                                if (rel.wearApkUrl != null) updTr("Gönder", "Send") else updTr("Bilinmiyor", "Unknown")
                            WatchQueryResult.Disconnected ->
                                updTr("Bağlı değil", "Offline")
                        }
                        val canUpdateWatch = watchHasUpdate && rel.wearApkUrl != null && !downloading

                        UpdateTargetCard(
                            title = "K-Share Watch",
                            subtitle = watchSubtitle,
                            isTop = false,
                            isUpToDate = st.watch is WatchQueryResult.Installed && !watchHasUpdate,
                            statusLabel = watchStatusLabel,
                            actionEnabled = canUpdateWatch,
                            onAction = {
                                val url = rel.wearApkUrl ?: return@UpdateTargetCard
                                downloadingTarget = "wear"
                                dlProgress = 0f
                                scope.launch {
                                    val outcome = downloadVerifiedApk(
                                        ctx = ctx,
                                        url = url,
                                        tag = "Wear_${rel.tag}",
                                        assetName = rel.wearApkName,
                                        directSha256 = rel.wearApkSha256,
                                        checksumsUrl = rel.checksumsUrl,
                                        onProgress = { dlProgress = it },
                                    )
                                    downloadingTarget = null
                                    when (outcome) {
                                        is DownloadOutcome.Success -> {
                                            onDismiss()
                                            onSendWearApk(Uri.fromFile(outcome.file))
                                            Toast.makeText(
                                                ctx,
                                                updTr("Wear APK doğrulandı · Saatini seçip gönder", "Wear APK verified · Tap your watch to send"),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                        DownloadOutcome.MissingManifest -> {
                                            Toast.makeText(
                                                ctx,
                                                updTr(
                                                    "Saat APK için SHA-256 doğrulama özeti bulunamadı. Gönderim engellendi.",
                                                    "Missing SHA-256 manifest for Watch APK. Transfer blocked.",
                                                ),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                        DownloadOutcome.IntegrityFailed -> {
                                            Toast.makeText(
                                                ctx,
                                                updTr(
                                                    "Saat APK SHA-256 doğrulaması başarısız. Dosya silindi.",
                                                    "Watch APK SHA-256 verification failed. File discarded.",
                                                ),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                        DownloadOutcome.SignatureFailed -> {
                                            Toast.makeText(
                                                ctx,
                                                updTr(
                                                    "Saat APK geliştirici imzası eşleşmiyor. Dosya silindi.",
                                                    "Watch APK signing certificate mismatch. File discarded.",
                                                ),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                        DownloadOutcome.NetworkFailed -> {
                                            Toast.makeText(
                                                ctx,
                                                updTr("Saat güncellemesi indirilemedi.", "Failed to download watch update."),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    }
                                }
                            },
                        )
                    }

                    if ((phoneHasUpdate || watchHasUpdate) && rel.notes.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 170.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = "${rel.tag} · ${updTr("Yenilikler", "Release Notes")}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.primary,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = rel.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurface,
                                )
                            }
                        }
                    }

                    if (downloading) {
                        Spacer(Modifier.height(16.dp))
                        LinearWavyProgressIndicator(progress = { dlProgress }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        val label = if (downloadingTarget == "wear") {
                            updTr("K-Share Watch indiriliyor…", "Downloading K-Share Watch…")
                        } else {
                            updTr("K-Share indiriliyor…", "Downloading K-Share…")
                        }
                        Text(
                            text = "$label %${(dlProgress * 100).toInt()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    if (isAutoPrompt && onSkipVersion != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = { onSkipVersion(rel.tag) },
                                enabled = !downloading,
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).height(50.dp),
                            ) {
                                Text(
                                    text = updTr("Bu Sürümü Atla", "Skip Version"),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FilledTonalButton(
                                onClick = onDismiss,
                                enabled = !downloading,
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).height(50.dp),
                            ) {
                                Text(
                                    text = updTr("Daha Sonra", "Later"),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onDismiss,
                            enabled = !downloading,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            Text(stringResource(R.string.action_ok), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateTargetCard(
    title: String,
    subtitle: String,
    isTop: Boolean,
    isUpToDate: Boolean,
    statusLabel: String,
    actionEnabled: Boolean,
    onAction: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = if (isTop) {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    } else {
        RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    }

    Surface(
        shape = shape,
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (actionEnabled) {
                Button(
                    onClick = onAction,
                    shape = CircleShape,
                ) {
                    Text(statusLabel, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = if (isUpToDate) scheme.primaryContainer else scheme.surfaceContainerHighest,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isUpToDate) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isUpToDate) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private suspend fun queryWatchVersion(ctx: Context): WatchQueryResult = withContext(Dispatchers.IO) {
    runCatching {
        val nodes = Tasks.await(Wearable.getNodeClient(ctx).connectedNodes, 3, TimeUnit.SECONDS)
        val node = nodes.firstOrNull() ?: return@runCatching WatchQueryResult.Disconnected
        val fallbackName = UpdateVerifier.sanitizeWatchDisplayName(node.displayName)

        val msgClient = Wearable.getMessageClient(ctx)
        val liveReply = withTimeoutOrNull(2500L) {
            suspendCancellableCoroutine<String?> { cont ->
                val listener = object : MessageClient.OnMessageReceivedListener {
                    override fun onMessageReceived(event: MessageEvent) {
                        if (event.path == WEAR_MSG_VERSION_REPLY) {
                            msgClient.removeListener(this)
                            val txt = String(event.data, Charsets.UTF_8)
                            if (cont.isActive) cont.resume(txt)
                        }
                    }
                }
                msgClient.addListener(listener)
                cont.invokeOnCancellation { msgClient.removeListener(listener) }
                msgClient.sendMessage(node.id, WEAR_MSG_GET_VERSION, ByteArray(0))
                    .addOnFailureListener {
                        msgClient.removeListener(listener)
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }
        val replyParts = liveReply?.split('|')
        val liveVer = replyParts?.getOrNull(0)?.trim()?.ifEmpty { null }
        val liveName = replyParts?.getOrNull(2)?.trim()?.ifEmpty { null } ?: fallbackName
        if (liveVer != null) {
            return@runCatching WatchQueryResult.Installed(liveName, liveVer)
        }

        val buf = Tasks.await(
            Wearable.getDataClient(ctx).getDataItems(Uri.parse("wear://*$WEAR_DATA_PATH")),
            3,
            TimeUnit.SECONDS,
        )
        try {
            for (item in buf) {
                val map = DataMapItem.fromDataItem(item).dataMap
                val ver = map.getString("version_name")?.trim()
                if (!ver.isNullOrEmpty()) {
                    val mapName = map.getString("device_name")?.trim()?.ifEmpty { null } ?: fallbackName
                    return@runCatching WatchQueryResult.Installed(mapName, ver)
                }
            }
        } finally {
            buf.release()
        }

        WatchQueryResult.Unknown(fallbackName)
    }.getOrDefault(WatchQueryResult.Disconnected)
}

internal suspend fun fetchLatestRelease(): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
    runCatching {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "K-Share-Android")
        }
        val code = conn.responseCode
        if (code != 200) {
            error(updTr("GitHub'a ulaşılamadı (HTTP $code).", "Could not reach GitHub (HTTP $code)."))
        }
        val body = conn.inputStream.bufferedReader().readText()
        val json = JSONObject(body)
        val tag = json.optString("tag_name").ifBlank { "v0.0.0" }
        val title = json.optString("name").ifBlank { tag }
        val notes = json.optString("body")
        val htmlUrl = json.optString("html_url").ifBlank { "https://github.com/kazikate/K-Share/releases" }

        var phoneApkUrl: String? = null
        var phoneApkName: String? = null
        var phoneApkSize = 0L
        var phoneApkSha256: String? = null

        var wearApkUrl: String? = null
        var wearApkName: String? = null
        var wearApkSize = 0L
        var wearApkSha256: String? = null

        var fallbackPhoneUrl: String? = null
        var fallbackPhoneName: String? = null
        var fallbackPhoneSize = 0L
        var fallbackPhoneSha256: String? = null

        var checksumsUrl: String? = null

        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val rawName = a.optString("name")
                val name = rawName.lowercase(Locale.ROOT)
                val dl = a.optString("browser_download_url")
                if (!UpdateVerifier.isHttpsUrl(dl)) continue

                if (name == "sha256sums.txt" || name == "checksums.txt" || name.endsWith(".sha256")) {
                    if (checksumsUrl == null) checksumsUrl = dl
                    continue
                }

                if (!name.endsWith(".apk")) continue
                val sz = a.optLong("size", 0L)
                val digest = UpdateVerifier.parseSha256Digest(a.optString("digest"))
                when {
                    name.contains("wear") || name.contains("watch") -> {
                        if (wearApkUrl == null) {
                            wearApkUrl = dl
                            wearApkName = rawName
                            wearApkSize = sz
                            wearApkSha256 = digest
                        }
                    }
                    name.contains("phone") -> {
                        if (phoneApkUrl == null) {
                            phoneApkUrl = dl
                            phoneApkName = rawName
                            phoneApkSize = sz
                            phoneApkSha256 = digest
                        }
                    }
                    else -> {
                        if (fallbackPhoneUrl == null) {
                            fallbackPhoneUrl = dl
                            fallbackPhoneName = rawName
                            fallbackPhoneSize = sz
                            fallbackPhoneSha256 = digest
                        }
                    }
                }
            }
            if (phoneApkUrl == null) {
                phoneApkUrl = fallbackPhoneUrl
                phoneApkName = fallbackPhoneName
                phoneApkSize = fallbackPhoneSize
                phoneApkSha256 = fallbackPhoneSha256
            }
        }

        ReleaseInfo(
            tag = tag,
            title = title,
            notes = notes,
            htmlUrl = htmlUrl,
            phoneApkUrl = phoneApkUrl,
            phoneApkName = phoneApkName,
            phoneApkSize = phoneApkSize,
            phoneApkSha256 = phoneApkSha256,
            wearApkUrl = wearApkUrl,
            wearApkName = wearApkName,
            wearApkSize = wearApkSize,
            wearApkSha256 = wearApkSha256,
            checksumsUrl = checksumsUrl,
        )
    }
}

private fun fetchExpectedSha256(checksumsUrl: String, assetName: String?): String? {
    if (assetName.isNullOrBlank() || !UpdateVerifier.isHttpsUrl(checksumsUrl)) return null
    return runCatching {
        val conn = (URL(checksumsUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "K-Share-Android")
        }
        if (conn.responseCode != 200) return@runCatching null
        val bytes = conn.inputStream.use { ins ->
            val buf = ByteArray(4096)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (total < MAX_CHECKSUM_BYTES) {
                val n = ins.read(buf, 0, minOf(buf.size, MAX_CHECKSUM_BYTES - total))
                if (n <= 0) break
                out.write(buf, 0, n)
                total += n
            }
            out.toByteArray()
        }
        val text = String(bytes, StandardCharsets.UTF_8)
        UpdateVerifier.findHashInManifest(text, assetName)
    }.getOrNull()
}

private fun signingCertDigests(info: android.content.pm.PackageInfo?): Set<String> {
    val signingInfo = info?.signingInfo ?: return emptySet()
    val sigs = if (signingInfo.hasMultipleSigners()) {
        signingInfo.apkContentsSigners
    } else {
        signingInfo.signingCertificateHistory
    } ?: return emptySet()
    val md = MessageDigest.getInstance("SHA-256")
    return sigs.map { sig ->
        md.digest(sig.toByteArray()).joinToString("") { b -> String.format(Locale.US, "%02x", b) }
    }.toSet()
}

private fun verifyApkSignatureMatchesCurrentApp(ctx: Context, apkFile: File): Boolean = runCatching {
    val pm = ctx.packageManager
    val flags = PackageManager.GET_SIGNING_CERTIFICATES
    val installedInfo = if (Build.VERSION.SDK_INT >= 33) {
        pm.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(ctx.packageName, flags)
    }
    val archiveInfo = if (Build.VERSION.SDK_INT >= 33) {
        pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
    }
    val expectedSigners = signingCertDigests(installedInfo)
    val downloadedSigners = signingCertDigests(archiveInfo)
    UpdateVerifier.signersMatch(expectedSigners, downloadedSigners)
}.getOrDefault(false)

internal suspend fun downloadVerifiedApk(
    ctx: Context,
    url: String,
    tag: String,
    assetName: String?,
    directSha256: String?,
    checksumsUrl: String?,
    onProgress: (Float) -> Unit,
): DownloadOutcome = withContext(Dispatchers.IO) {
    if (!UpdateVerifier.isHttpsUrl(url)) {
        return@withContext DownloadOutcome.IntegrityFailed
    }

    val expectedSha256 = directSha256
        ?: checksumsUrl?.let { fetchExpectedSha256(it, assetName) }
        ?: return@withContext DownloadOutcome.MissingManifest

    val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
    val safeTag = tag.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    val outFile = File(dir, "K-Share_$safeTag.apk")

    try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "K-Share-Android")
        }
        if (conn.responseCode != 200) {
            return@withContext DownloadOutcome.NetworkFailed
        }
        val expectedLength = conn.contentLengthLong
        if (expectedLength > MAX_APK_DOWNLOAD_BYTES) {
            return@withContext DownloadOutcome.IntegrityFailed
        }
        val progressTotal = expectedLength.coerceAtLeast(1L)
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0L

        conn.inputStream.use { ins ->
            FileOutputStream(outFile).use { out ->
                val buf = ByteArray(65_536)
                while (true) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    done += n
                    if (done > MAX_APK_DOWNLOAD_BYTES) {
                        throw SecurityException("APK size limit exceeded")
                    }
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                    onProgress((done.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f))
                }
            }
        }

        if (expectedLength > 0L && done != expectedLength) {
            runCatching { outFile.delete() }
            return@withContext DownloadOutcome.NetworkFailed
        }

        val actualHex = digest.digest().joinToString("") { b -> String.format(Locale.US, "%02x", b) }
        if (!UpdateVerifier.hashesMatch(actualHex, expectedSha256)) {
            runCatching { outFile.delete() }
            return@withContext DownloadOutcome.IntegrityFailed
        }

        if (!verifyApkSignatureMatchesCurrentApp(ctx, outFile)) {
            runCatching { outFile.delete() }
            return@withContext DownloadOutcome.SignatureFailed
        }

        DownloadOutcome.Success(outFile)
    } catch (_: SecurityException) {
        runCatching { outFile.delete() }
        DownloadOutcome.IntegrityFailed
    } catch (_: Exception) {
        runCatching { outFile.delete() }
        DownloadOutcome.NetworkFailed
    }
}
