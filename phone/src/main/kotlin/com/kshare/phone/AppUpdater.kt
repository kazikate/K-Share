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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.unit.dp
import com.kshare.core.FileStore
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val LATEST_RELEASE_API = "https://api.github.com/repos/kazikate/K-Share/releases/latest"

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

private sealed interface UpdateState {
    data object Checking : UpdateState
    data class UpToDate(val current: String, val release: ReleaseInfo) : UpdateState
    data class Available(val release: ReleaseInfo, val current: String) : UpdateState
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
        state = checkLatestRelease(currentVersion)
    }

    fun startWearDownload(rel: ReleaseInfo) {
        val url = rel.wearApkUrl ?: return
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
                text = updTr("Uygulama Güncellemesi", "App Update"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(14.dp))

            when (val st = state) {
                UpdateState.Checking -> {
                    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LoadingIndicator(Modifier.size(44.dp))
                            Text(
                                text = updTr("GitHub Releases kontrol ediliyor…", "Checking GitHub Releases…"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                is UpdateState.UpToDate -> {
                    val rel = st.release
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = scheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = updTr("Telefon uygulaması güncel!", "Phone app is up to date!"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onPrimaryContainer,
                            )
                            Text(
                                text = updTr(
                                    "Mevcut: v${st.current} · Son yayın: ${rel.tag}",
                                    "Current: v${st.current} · Latest: ${rel.tag}",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                        }
                    }

                    if (downloading) {
                        Spacer(Modifier.height(16.dp))
                        LinearWavyProgressIndicator(progress = { dlProgress }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = updTr(
                                "Wear APK indiriliyor… %${(dlProgress * 100).toInt()}",
                                "Downloading Wear APK… ${(dlProgress * 100).toInt()}%",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    if (rel.wearApkUrl != null) {
                        FilledTonalButton(
                            onClick = { startWearDownload(rel) },
                            enabled = !downloading,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            val sz = if (rel.wearApkSize > 0L) " (${FileStore.sizeText(rel.wearApkSize)})" else ""
                            Text(
                                text = updTr("Saati Güncelle · ${rel.tag}$sz", "Update Watch · ${rel.tag}$sz"),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    Button(
                        onClick = onDismiss,
                        enabled = !downloading,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Text(stringResource(R.string.action_ok), fontWeight = FontWeight.SemiBold)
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
                is UpdateState.Available -> {
                    val rel = st.release
                    Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                        Text(
                            text = "v${st.current} → ${rel.tag}" +
                                if (rel.phoneApkSize > 0L) " · ${FileStore.sizeText(rel.phoneApkSize)}" else "",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                        ) {
                            Text(
                                text = rel.notes.ifBlank { updTr("Sürüm notu eklenmemiş.", "No release notes provided.") },
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurface,
                            )
                        }
                    }

                    if (downloading) {
                        Spacer(Modifier.height(16.dp))
                        LinearWavyProgressIndicator(
                            progress = { dlProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        val label = if (downloadingTarget == "wear") {
                            updTr("Wear APK indiriliyor…", "Downloading Wear APK…")
                        } else {
                            updTr("İndiriliyor…", "Downloading…")
                        }
                        Text(
                            text = "$label %${(dlProgress * 100).toInt()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }

                    if (rel.wearApkUrl != null) {
                        Spacer(Modifier.height(14.dp))
                        FilledTonalButton(
                            onClick = { startWearDownload(rel) },
                            enabled = !downloading,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            val sz = if (rel.wearApkSize > 0L) " (${FileStore.sizeText(rel.wearApkSize)})" else ""
                            Text(
                                text = updTr("Saate Gönder (Wear APK)$sz", "Send to Watch (Wear APK)$sz"),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onDismiss,
                            enabled = !downloading,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) {
                            Text(stringResource(R.string.action_cancel), fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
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
                                        val file = downloadApk(ctx, url, rel.tag) { dlProgress = it }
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
                            enabled = !downloading,
                            shape = CircleShape,
                            modifier = Modifier.weight(1.3f).height(52.dp),
                        ) {
                            Text(
                                text = if (rel.phoneApkUrl != null) updTr("İndir ve Kur", "Download & Install")
                                else updTr("GitHub'da Aç", "Open on GitHub"),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

private suspend fun checkLatestRelease(currentVersion: String): UpdateState = withContext(Dispatchers.IO) {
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
            return@withContext UpdateState.Error(
                updTr("GitHub'a ulaşılamadı (HTTP $code).", "Could not reach GitHub (HTTP $code)."),
            )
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

        val rel = ReleaseInfo(
            tag = tag,
            title = title,
            notes = notes,
            htmlUrl = htmlUrl,
            phoneApkUrl = phoneApkUrl,
            phoneApkSize = phoneApkSize,
            wearApkUrl = wearApkUrl,
            wearApkSize = wearApkSize,
        )

        if (isNewerVersion(tag, currentVersion)) {
            UpdateState.Available(rel, currentVersion)
        } else {
            UpdateState.UpToDate(currentVersion, rel)
        }
    }.getOrElse { e ->
        UpdateState.Error(e.localizedMessage ?: updTr("Bağlantı hatası.", "Connection error."))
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
