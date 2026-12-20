@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

private fun updTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

data class ReleaseInfo(
    val tag: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val phoneApkUrl: String?,
    val phoneApkSize: Long,
    val wearApkUrl: String?,
    val wearApkSize: Long,
)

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

@Composable
fun UpdateSheet(
    currentVersion: String,
    onSendWearApk: (Uri) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var state by remember { mutableStateOf<UpdateState>(UpdateState.Checking) }
    var downloadingTarget by remember { mutableStateOf<String?>(null) }
    var dlProgress by remember { mutableFloatStateOf(0f) }

    val downloading = downloadingTarget != null

    LaunchedEffect(Unit) {
        state = coroutineScope {
            val releaseDef = async { fetchLatestRelease() }
            val watchDef = async { queryWatchVersion(ctx) }
            val relRes = releaseDef.await()
            val watchRes = watchDef.await()
            relRes.fold(
                onSuccess = { rel -> UpdateState.Loaded(rel, currentVersion, watchRes) },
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
                text = updTr("Uygulama Güncellemeleri", "App Updates"),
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
                                text = updTr("Telefon ve saat sürümü kontrol ediliyor…", "Checking Phone & Watch versions…"),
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
                    val phoneHasUpdate = isNewerVersion(rel.tag, st.phoneVersion)
                    val watchHasUpdate = when (val w = st.watch) {
                        is WatchQueryResult.Installed -> isNewerVersion(rel.tag, w.versionName)
                        is WatchQueryResult.Unknown -> true
                        WatchQueryResult.Disconnected -> false
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // 1) K-Share Phone Kartı
                        UpdateTargetCard(
                            title = "K-Share Phone",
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
                                    downloadingTarget = "phone"
                                    dlProgress = 0f
                                    scope.launch {
                                        val file = downloadApk(ctx, url, "Phone_${rel.tag}") { dlProgress = it }
                                        downloadingTarget = null
                                        if (file != null) {
                                            onDismiss()
                                            ApkBundleInstaller.installFile(ctx, file)?.let { err ->
                                                Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                                            }
                                        } else {
                                            Toast.makeText(
                                                ctx,
                                                updTr("Güncelleme indirilemedi.", "Failed to download update."),
                                                Toast.LENGTH_LONG,
                                            ).show()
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
                                    val file = downloadApk(ctx, url, "Wear_${rel.tag}") { dlProgress = it }
                                    downloadingTarget = null
                                    if (file != null) {
                                        onDismiss()
                                        onSendWearApk(Uri.fromFile(file))
                                        Toast.makeText(
                                            ctx,
                                            updTr("Wear APK hazır · Saatini seçip gönder", "Wear APK ready · Tap your watch to send"),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            ctx,
                                            updTr("Saat güncellemesi indirilemedi.", "Failed to download watch update."),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            },
                        )
                    }

                    // Sürüm notları (herhangi birinde güncelleme varsa göster)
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
                            updTr("K-Share Phone indiriliyor…", "Downloading K-Share Phone…")
                        }
                        Text(
                            text = "$label %${(dlProgress * 100).toInt()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(18.dp))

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
        val watchName = node.displayName.ifBlank { "Wear OS" }

        // 1) Canlı sorgu: saate ping atıp anlık sürümü iste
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
        val liveVer = liveReply?.substringBefore('|')?.trim()?.ifEmpty { null }
        if (liveVer != null) {
            return@runCatching WatchQueryResult.Installed(watchName, liveVer)
        }

        // 2) Yedek: saatin DataClient'a önceden yazdığı son sürümü oku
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
                    return@runCatching WatchQueryResult.Installed(watchName, ver)
                }
            }
        } finally {
            buf.release()
        }

        WatchQueryResult.Unknown(watchName)
    }.getOrDefault(WatchQueryResult.Disconnected)
}

private suspend fun fetchLatestRelease(): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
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
        var phoneApkSize = 0L
        var wearApkUrl: String? = null
        var wearApkSize = 0L
        var fallbackPhoneUrl: String? = null
        var fallbackPhoneSize = 0L

        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name").lowercase(Locale.ROOT)
                if (!name.endsWith(".apk")) continue
                val dl = a.optString("browser_download_url")
                val sz = a.optLong("size", 0L)
                when {
                    name.contains("wear") || name.contains("watch") -> {
                        if (wearApkUrl == null) {
                            wearApkUrl = dl
                            wearApkSize = sz
                        }
                    }
                    name.contains("phone") -> {
                        if (phoneApkUrl == null) {
                            phoneApkUrl = dl
                            phoneApkSize = sz
                        }
                    }
                    else -> {
                        if (fallbackPhoneUrl == null) {
                            fallbackPhoneUrl = dl
                            fallbackPhoneSize = sz
                        }
                    }
                }
            }
            if (phoneApkUrl == null) {
                phoneApkUrl = fallbackPhoneUrl
                phoneApkSize = fallbackPhoneSize
            }
        }

        ReleaseInfo(
            tag = tag,
            title = title,
            notes = notes,
            htmlUrl = htmlUrl,
            phoneApkUrl = phoneApkUrl,
            phoneApkSize = phoneApkSize,
            wearApkUrl = wearApkUrl,
            wearApkSize = wearApkSize,
        )
    }
}

private fun isNewerVersion(remoteTag: String, currentVer: String): Boolean {
    fun parseParts(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .split('.')
            .mapNotNull { it.toIntOrNull() }

    val r = parseParts(remoteTag)
    val c = parseParts(currentVer)
    val max = maxOf(r.size, c.size)
    for (i in 0 until max) {
        val rv = r.getOrElse(i) { 0 }
        val cv = c.getOrElse(i) { 0 }
        if (rv != cv) return rv > cv
    }
    return false
}

private suspend fun downloadApk(
    ctx: Context,
    url: String,
    tag: String,
    onProgress: (Float) -> Unit,
): File? = withContext(Dispatchers.IO) {
    runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "K-Share-Android")
        }
        val total = conn.contentLengthLong.coerceAtLeast(1L)
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val safeTag = tag.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFile = File(dir, "K-Share_$safeTag.apk")
        conn.inputStream.use { ins ->
            FileOutputStream(outFile).use { out ->
                val buf = ByteArray(65_536)
                var done = 0L
                while (true) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    done += n
                    onProgress((done.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                }
            }
        }
        outFile
    }.getOrNull()
}
