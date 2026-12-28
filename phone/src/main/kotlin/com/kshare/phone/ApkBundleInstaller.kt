@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalComposeUiApi::class,
)

package com.kshare.phone

import android.app.PendingIntent
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.FileProvider
import com.kshare.core.FileActions
import com.kshare.core.FileStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private fun instTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

@Suppress("DEPRECATION")
private fun isTvEnvironment(ctx: Context, settings: AppSettings): Boolean {
    if (settings.forceTvMode) return true
    val uiMode = ctx.getSystemService(UiModeManager::class.java)?.currentModeType
    val configUiMode = ctx.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return uiMode == Configuration.UI_MODE_TYPE_TELEVISION ||
        configUiMode == Configuration.UI_MODE_TYPE_TELEVISION ||
        ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
}

data class InstallRequest(
    val uri: Uri,
    val file: File?,
    val displayName: String,
    val forcedMode: Int? = null,
)

object PackageInstallBus {
    val pending = MutableStateFlow<InstallRequest?>(null)
}

object InstallerPrivileges {
    const val SHIZUKU_REQ_CODE = 9401

    suspend fun checkRoot(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor() == 0 && out.contains("uid=0")
        }.getOrDefault(false)
    }

    fun isShizukuInstalled(ctx: Context): Boolean = isPackageInstalled(ctx, "moe.shizuku.privileged.api")

    fun isShizukuRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun isShizukuGranted(): Boolean = runCatching {
        Shizuku.pingBinder() && !Shizuku.isPreV11() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestShizukuPermission(): Boolean = runCatching {
        if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return@runCatching false
        Shizuku.requestPermission(SHIZUKU_REQ_CODE)
        true
    }.getOrDefault(false)

    fun isDhizukuInstalled(ctx: Context): Boolean = isPackageInstalled(ctx, "com.rosan.dhizuku")

    fun findInstallerXPackage(ctx: Context): String? {
        val candidates = listOf(
            "com.rosan.installer.x.revived",
            "com.rosan.installer.x",
            "com.rosan.installer",
        )
        return candidates.firstOrNull { isPackageInstalled(ctx, it) }
    }

    private fun isPackageInstalled(ctx: Context, pkg: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            ctx.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(pkg, 0)
        }
        true
    }.getOrDefault(false)
}

fun installerModeLabel(mode: Int): String = when (mode) {
    AppSettings.INSTALLER_DEFAULT -> instTr("Varsayılan (Sistem Tercihi)", "Default")
    AppSettings.INSTALLER_SYSTEM -> instTr("Sistem Yükleyicisi", "System")
    AppSettings.INSTALLER_KSHARE -> "K-Share Package Installer"
    AppSettings.INSTALLER_ROOT -> "Root (su)"
    AppSettings.INSTALLER_SHIZUKU -> "Shizuku"
    AppSettings.INSTALLER_DHIZUKU -> "Dhizuku"
    AppSettings.INSTALLER_INSTALLERX -> "InstallerX Revived"
    else -> instTr("Varsayılan", "Default")
}

object ApkBundleInstaller {

    fun isBundle(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("apks", "xapk", "apkm")
    }

    fun isPackage(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("apk", "apks", "xapk", "apkm")
    }

    suspend fun installFile(ctx: Context, file: File): String? {
        if (!file.exists()) return instTr("Dosya bulunamadı.", "File not found.")
        return dispatchInstall(ctx, InstallRequest(Uri.fromFile(file), file, file.name))
    }

    suspend fun installUri(ctx: Context, uri: Uri, displayName: String? = null): String? {
        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            return installFile(ctx, f)
        }
        val name = displayName ?: uri.lastPathSegment?.substringAfterLast('/') ?: "package.apk"
        return dispatchInstall(ctx, InstallRequest(uri, null, name))
    }

    private suspend fun dispatchInstall(ctx: Context, req: InstallRequest): String? {
        val settings = AppSettings(ctx)
        val mode = req.forcedMode ?: settings.installerMode
        val bundle = isBundle(req.displayName)

        return when (mode) {
            AppSettings.INSTALLER_DEFAULT -> {
                if (!bundle) {
                    if (req.file != null) FileActions.open(ctx, req.file)
                    else FileActions.openUri(ctx, req.uri, req.displayName)
                } else {
                    PackageInstallBus.pending.value = req
                    null
                }
            }
            AppSettings.INSTALLER_SYSTEM -> {
                installViaSystemSession(ctx, req)
            }
            AppSettings.INSTALLER_INSTALLERX -> {
                launchInstallerX(ctx, req)
            }
            AppSettings.INSTALLER_KSHARE,
            AppSettings.INSTALLER_ROOT,
            AppSettings.INSTALLER_SHIZUKU,
            AppSettings.INSTALLER_DHIZUKU -> {
                PackageInstallBus.pending.value = req
                null
            }
            else -> {
                PackageInstallBus.pending.value = req
                null
            }
        }
    }

    private suspend fun launchInstallerX(ctx: Context, req: InstallRequest): String? = withContext(Dispatchers.IO) {
        val pkg = InstallerPrivileges.findInstallerXPackage(ctx)
            ?: return@withContext instTr(
                "InstallerX Revived cihazda kurulu değil.",
                "InstallerX Revived is not installed.",
            )
        val contentUri = toShareableContentUri(ctx, req)
            ?: return@withContext instTr("Dosya URI'si hazırlanamadı.", "Could not prepare file URI.")

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            setPackage(pkg)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            ctx.startActivity(intent)
            null
        }.getOrElse {
            runCatching {
                val fallback = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, "*/*")
                    setPackage(pkg)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(fallback)
                null
            }.getOrElse { e ->
                e.localizedMessage ?: instTr("InstallerX açılamadı.", "Failed to open InstallerX.")
            }
        }
    }

    private fun toShareableContentUri(ctx: Context, req: InstallRequest): Uri? {
        if (req.uri.scheme == "content") return req.uri
        val file = req.file ?: return null
        val authority = findFileProviderAuthority(ctx)
        return runCatching { FileProvider.getUriForFile(ctx, authority, file) }.getOrNull()
    }

    private fun findFileProviderAuthority(ctx: Context): String {
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.packageManager.getPackageInfo(
                    ctx.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PROVIDERS.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PROVIDERS)
            }
        }.getOrNull()
        val fp = info?.providers?.firstOrNull { it.name.contains("FileProvider", ignoreCase = true) }
        return fp?.authority ?: "${ctx.packageName}.fileprovider"
    }

    internal suspend fun installViaSystemSession(
        ctx: Context,
        req: InstallRequest,
        onProgress: (Float) -> Unit = {},
    ): String? = withContext(Dispatchers.IO) {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${ctx.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(intent)
            }
            return@withContext instTr(
                "Önce bilinmeyen kaynaklardan kurulum iznini açıp tekrar dene.",
                "Allow installing unknown apps first, then try again.",
            )
        }

        val apks = extractApksToTemp(ctx, req)
            ?: return@withContext instTr("Paket okunamadı veya geçerli APK bulunamadı.", "Could not read package or no APK found.")

        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= 34) {
                setRequestUpdateOwnership(true)
            }
        }
        var session: PackageInstaller.Session? = null
        var sessionId = -1

        try {
            sessionId = installer.createSession(params)
            session = installer.openSession(sessionId)
            val totalBytes = apks.files.sumOf { it.length() }.coerceAtLeast(1L)
            var writtenBytes = 0L
            val buf = ByteArray(65_536)

            apks.files.forEachIndexed { idx, apkFile ->
                val safeName = "split_${idx}_${apkFile.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                session.openWrite(safeName, 0, apkFile.length()).use { out ->
                    FileInputStream(apkFile).use { ins ->
                        while (true) {
                            val n = ins.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            writtenBytes += n
                            onProgress((writtenBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.95f))
                        }
                    }
                    session.fsync(out)
                }
            }

            val callbackIntent = Intent(ctx, InstallResultReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            val pending = PendingIntent.getBroadcast(ctx, sessionId, callbackIntent, flags)
            session.commit(pending.intentSender)
            session.close()
            onProgress(1f)
            null
        } catch (e: Exception) {
            runCatching { session?.abandon() }
            e.localizedMessage ?: instTr("Kurulum başlatılamadı.", "Failed to start installation.")
        } finally {
            apks.cleanup()
        }
    }

    internal suspend fun installViaPrivilegedShell(
        ctx: Context,
        req: InstallRequest,
        useShizuku: Boolean,
        allowDowngrade: Boolean = false,
        onProgress: (Float) -> Unit,
    ): String? = withContext(Dispatchers.IO) {
        if (useShizuku) {
            if (!InstallerPrivileges.isShizukuRunning()) {
                return@withContext instTr("Shizuku servisi çalışmıyor.", "Shizuku service is not running.")
            }
            if (!InstallerPrivileges.isShizukuGranted()) {
                return@withContext instTr("Shizuku yetkisi verilmemiş. Ayarlardan izin ver.", "Shizuku permission not granted.")
            }
        } else {
            if (!InstallerPrivileges.checkRoot()) {
                return@withContext instTr("Root (su) yetkisi alınamadı.", "Root (su) permission denied.")
            }
        }

        val apks = extractApksToTemp(ctx, req)
            ?: return@withContext instTr("Paket okunamadı veya APK bulunamadı.", "Could not read package.")

        fun startCmd(cmd: String): Process {
            return if (useShizuku) {
                val m = Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java,
                )
                m.isAccessible = true
                m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
            } else {
                Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            }
        }

        var sessionId: String? = null
        try {
            onProgress(0.05f)
            val flags = if (allowDowngrade) "-r -d" else "-r"
            val createProc = startCmd("pm install-create $flags")
            val createOut = createProc.inputStream.bufferedReader().readText()
            val createErr = createProc.errorStream.bufferedReader().readText()
            createProc.waitFor()
            val match = Regex("\\[(\\d+)]").find(createOut)
            sessionId = match?.groupValues?.getOrNull(1)
            if (sessionId == null) {
                return@withContext (createErr.ifBlank { createOut }).trim().ifEmpty {
                    instTr("Kurulum oturumu oluşturulamadı.", "Failed to create install session.")
                }
            }

            val totalBytes = apks.files.sumOf { it.length() }.coerceAtLeast(1L)
            var writtenBytes = 0L
            val buf = ByteArray(65_536)

            for ((idx, apkFile) in apks.files.withIndex()) {
                val safeName = "split_${idx}_${apkFile.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                val writeProc = startCmd("pm install-write -S ${apkFile.length()} $sessionId $safeName -")
                writeProc.outputStream.use { os ->
                    FileInputStream(apkFile).use { ins ->
                        while (true) {
                            val n = ins.read(buf)
                            if (n <= 0) break
                            os.write(buf, 0, n)
                            writtenBytes += n
                            onProgress(0.10f + 0.78f * (writtenBytes.toFloat() / totalBytes.toFloat()))
                        }
                    }
                    os.flush()
                }
                val wOut = writeProc.inputStream.bufferedReader().readText()
                val wErr = writeProc.errorStream.bufferedReader().readText()
                if (writeProc.waitFor() != 0) {
                    runCatching { startCmd("pm install-abandon $sessionId").waitFor() }
                    return@withContext (wErr.ifBlank { wOut }).trim().ifEmpty {
                        instTr("APK yazılamadı.", "Failed to write APK.")
                    }
                }
            }

            onProgress(0.92f)
            val commitProc = startCmd("pm install-commit $sessionId")
            val commitOut = commitProc.inputStream.bufferedReader().readText()
            val commitErr = commitProc.errorStream.bufferedReader().readText()
            val code = commitProc.waitFor()
            if (code == 0 && commitOut.contains("Success", ignoreCase = true)) {
                onProgress(1f)
                null
            } else {
                (commitErr.ifBlank { commitOut }).trim().ifEmpty {
                    instTr("Kurulum başarısız oldu.", "Installation failed.")
                }
            }
        } catch (e: Exception) {
            sessionId?.let { id -> runCatching { startCmd("pm install-abandon $id").waitFor() } }
            e.localizedMessage ?: instTr("Yetkili kurulum hatası.", "Privileged install error.")
        } finally {
            apks.cleanup()
        }
    }
}

private data class ExtractedApks(
    val files: List<File>,
    val tempDir: File?,
) {
    fun cleanup() {
        tempDir?.deleteRecursively()
    }
}

private fun openRequestStream(ctx: Context, req: InstallRequest): InputStream? {
    if (req.file != null && req.file.exists()) return runCatching { FileInputStream(req.file) }.getOrNull()
    return runCatching { ctx.contentResolver.openInputStream(req.uri) }.getOrNull()
}

private fun extractApksToTemp(ctx: Context, req: InstallRequest): ExtractedApks? {
    if (!ApkBundleInstaller.isBundle(req.displayName)) {
        if (req.file != null && req.file.exists()) {
            if (req.file.length() > ZipSafety.MAX_TOTAL_BYTES) return null
            return ExtractedApks(listOf(req.file), null)
        }
        val tmpDir = File(ctx.cacheDir, "kshare_inst_${System.nanoTime()}").apply { mkdirs() }
        val dst = File(tmpDir, "base.apk")
        val raw = openRequestStream(ctx, req) ?: run { tmpDir.deleteRecursively(); return null }
        return try {
            raw.use { ins ->
                FileOutputStream(dst).use { out ->
                    ZipSafety.copyWithLimit(ins, out, ZipSafety.MAX_SINGLE_FILE_BYTES)
                }
            }
            ExtractedApks(listOf(dst), tmpDir)
        } catch (_: Exception) {
            tmpDir.deleteRecursively()
            null
        }
    }

    val tmpDir = File(ctx.cacheDir, "kshare_inst_${System.nanoTime()}").apply { mkdirs() }
    val raw = openRequestStream(ctx, req) ?: run { tmpDir.deleteRecursively(); return null }

    return try {
        val extracted = raw.use { ZipSafety.extractApkBundle(it, tmpDir) }
        if (extracted.isEmpty()) {
            tmpDir.deleteRecursively()
            null
        } else {
            ExtractedApks(extracted, tmpDir)
        }
    } catch (_: Exception) {
        tmpDir.deleteRecursively()
        null
    }
}

private data class PackagePreview(
    val appName: String,
    val packageName: String?,
    val versionName: String?,
    val versionCode: Long?,
    val installedVersion: String?,
    val installedVersionCode: Long?,
    val targetSdkVersion: Int?,
    val totalSize: Long,
    val splitCount: Int,
    val icon: Bitmap?,
)

private fun inspectPackage(ctx: Context, req: InstallRequest): PackagePreview {
    val apks = extractApksToTemp(ctx, req)
    if (apks == null) {
        return PackagePreview(
            appName = req.displayName,
            packageName = null,
            versionName = null,
            versionCode = null,
            installedVersion = null,
            installedVersionCode = null,
            targetSdkVersion = null,
            totalSize = req.file?.length() ?: 0L,
            splitCount = 1,
            icon = null,
        )
    }
    return try {
        val pm = ctx.packageManager
        val total = apks.files.sumOf { it.length() }
        val baseApk = apks.files.firstOrNull { it.name.contains("base", ignoreCase = true) } ?: apks.files.first()
        val pi = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(baseApk.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(baseApk.absolutePath, 0)
        }
        val ai = pi?.applicationInfo?.apply {
            sourceDir = baseApk.absolutePath
            publicSourceDir = baseApk.absolutePath
        }
        val label = ai?.loadLabel(pm)?.toString()?.ifBlank { null } ?: req.displayName
        val bmp = ai?.let { runCatching { pkgDrawableToBitmap(it.loadIcon(pm), 192) }.getOrNull() }
        val pkgName = pi?.packageName
        val curInfo = pkgName?.let { p ->
            runCatching {
                if (Build.VERSION.SDK_INT >= 33) {
                    pm.getPackageInfo(p, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(p, 0)
                }
            }.getOrNull()
        }
        PackagePreview(
            appName = label,
            packageName = pkgName,
            versionName = pi?.versionName,
            versionCode = pi?.longVersionCode,
            installedVersion = curInfo?.versionName,
            installedVersionCode = curInfo?.longVersionCode,
            targetSdkVersion = ai?.targetSdkVersion,
            totalSize = total,
            splitCount = apks.files.size,
            icon = bmp,
        )
    } finally {
        apks.cleanup()
    }
}

private fun pkgDrawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(canvas)
    return bmp
}

/**
 * K-Share M3 Expressive Paket Yükleyici.
 * TV algılandığında sabit tam ekran yüzey üzerinde D-Pad uyumlu pop-up gösterir;
 * böylece Android 14+ WindowManager pencere yeniden boyutlandırma animasyonu bozulmaz.
 */
@Composable
fun PackageInstallSheet(
    req: InstallRequest,
    settings: AppSettings,
    embeddedInActivity: Boolean = false,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val isTv = remember(ctx, settings.forceTvMode) { isTvEnvironment(ctx, settings) }
    var installing by remember(req) { mutableStateOf(false) }

    if (isTv) {
        if (embeddedInActivity) {
            TvInstallOverlayBackdrop(
                dismissOnClickOutside = !installing,
                onDismiss = { if (!installing) onDismiss() },
            ) {
                TvPackageInstallCard(
                    req = req,
                    settings = settings,
                    onInstallingChange = { installing = it },
                    onDismiss = onDismiss,
                )
            }
        } else {
            TvPackageInstallDialog(
                req = req,
                settings = settings,
                onDismiss = onDismiss,
            )
        }
        return
    }

    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!installing) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .animateContentSize(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                )
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
        ) {
            PackageInstallContent(
                req = req,
                settings = settings,
                tvStyle = false,
                onInstallingChange = { installing = it },
                onDismiss = onDismiss,
            )
        }
    }
}

/**
 * Android 14+ TV uyumlu sabit tam ekran Dialog penceresi.
 * Pencere boyutu MATCH_PARENT sabitlendiği için kart animasyonları
 * WindowManager yeniden boyutlandırmasına takılmadan 60 FPS akıcı çalışır.
 */
@Composable
internal fun TvPackageInstallDialog(
    req: InstallRequest,
    settings: AppSettings,
    onDismiss: () -> Unit,
) {
    var installing by remember(req) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!installing) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !installing,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { w ->
                w.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                w.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                w.setDimAmount(0f)
                w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                w.setWindowAnimations(0)
            }
        }
        TvInstallOverlayBackdrop(
            dismissOnClickOutside = !installing,
            onDismiss = { if (!installing) onDismiss() },
        ) {
            TvPackageInstallCard(
                req = req,
                settings = settings,
                onInstallingChange = { installing = it },
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun TvInstallOverlayBackdrop(
    dismissOnClickOutside: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
        )
    }
    val progress = appear.value.coerceIn(0f, 1f)
    val scale = 0.93f + 0.07f * appear.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f * progress))
            .pointerInput(dismissOnClickOutside) {
                if (dismissOnClickOutside) {
                    detectTapGestures { onDismiss() }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    alpha = progress
                    scaleX = scale
                    scaleY = scale
                }
                .pointerInput(Unit) {
                    detectTapGestures { }
                },
        ) {
            content()
        }
    }
}

/**
 * Android TV için ortada açılan D-Pad uyumlu Paket Yükleyici Pop-up'ı.
 */
@Composable
internal fun TvPackageInstallCard(
    req: InstallRequest,
    settings: AppSettings,
    onInstallingChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var installing by remember(req) { mutableStateOf(false) }

    BackHandler(enabled = !installing, onBack = onDismiss)

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = scheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        modifier = Modifier
            .width(480.dp)
            .animateContentSize(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
            ),
    ) {
        Box(modifier = Modifier.padding(26.dp)) {
            PackageInstallContent(
                req = req,
                settings = settings,
                tvStyle = true,
                onInstallingChange = {
                    installing = it
                    onInstallingChange(it)
                },
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun PackageInstallContent(
    req: InstallRequest,
    settings: AppSettings,
    tvStyle: Boolean,
    onInstallingChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    val preview by produceState<PackagePreview?>(initialValue = null, req) {
        value = withContext(Dispatchers.IO) { inspectPackage(ctx, req) }
    }

    var installing by remember(req) { mutableStateOf(false) }
    var progress by remember(req) { mutableFloatStateOf(0f) }
    val smoothProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 220, easing = LinearEasing),
        label = "pkgInstallSmoothProgress",
    )
    var doneSuccess by remember(req) { mutableStateOf(false) }
    var errorMsg by remember(req) { mutableStateOf<String?>(null) }

    LaunchedEffect(installing) {
        onInstallingChange(installing)
    }

    val effectiveMode = req.forcedMode ?: settings.installerMode
    val backendLabel = when (effectiveMode) {
        AppSettings.INSTALLER_ROOT -> instTr("Root · Sessiz Kurulum", "Root · Silent Install")
        AppSettings.INSTALLER_SHIZUKU -> instTr("Shizuku · Sessiz Kurulum", "Shizuku · Silent Install")
        AppSettings.INSTALLER_DHIZUKU -> "Dhizuku"
        else -> when (settings.bypassBackend) {
            AppSettings.BYPASS_ROOT -> instTr("K-Share · Root (Sessiz)", "K-Share · Root (Silent)")
            AppSettings.BYPASS_SHIZUKU -> instTr("K-Share · Shizuku (Sessiz)", "K-Share · Shizuku (Silent)")
            else -> instTr("K-Share Paket Yükleyici", "K-Share Package Installer")
        }
    }

    fun startInstall(isDowngrade: Boolean) {
        if (installing) return
        installing = true
        errorMsg = null
        progress = 0.05f
        scope.launch {
            val useRoot = effectiveMode == AppSettings.INSTALLER_ROOT ||
                (effectiveMode == AppSettings.INSTALLER_KSHARE && settings.bypassBackend == AppSettings.BYPASS_ROOT)
            val useShizuku = effectiveMode == AppSettings.INSTALLER_SHIZUKU ||
                (effectiveMode == AppSettings.INSTALLER_KSHARE && settings.bypassBackend == AppSettings.BYPASS_SHIZUKU)

            val err = when {
                useRoot -> ApkBundleInstaller.installViaPrivilegedShell(
                    ctx, req, useShizuku = false, allowDowngrade = isDowngrade,
                ) { progress = it }
                useShizuku -> ApkBundleInstaller.installViaPrivilegedShell(
                    ctx, req, useShizuku = true, allowDowngrade = isDowngrade,
                ) { progress = it }
                effectiveMode == AppSettings.INSTALLER_DHIZUKU -> {
                    if (!InstallerPrivileges.isDhizukuInstalled(ctx)) {
                        instTr("Dhizuku cihazda kurulu değil.", "Dhizuku is not installed.")
                    } else {
                        ApkBundleInstaller.installViaSystemSession(ctx, req) { progress = it }
                    }
                }
                else -> ApkBundleInstaller.installViaSystemSession(ctx, req) { progress = it }
            }

            installing = false
            if (err != null) {
                errorMsg = err
                if (Build.VERSION.SDK_INT >= 30) {
                    view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                } else {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }
            } else if (useRoot || useShizuku) {
                doneSuccess = true
                if (Build.VERSION.SDK_INT >= 30) {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                } else {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
            } else {
                onDismiss()
            }
        }
    }

    AnimatedContent(
        targetState = preview,
        transitionSpec = {
            ((fadeIn(tween(220, delayMillis = 40)) +
                scaleIn(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                    initialScale = 0.96f,
                )) togetherWith
                fadeOut(tween(120)))
                .using(null)
        },
        label = "packagePreviewReveal",
    ) { info ->
        if (info == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                LoadingIndicator(Modifier.size(48.dp))
                Text(
                    text = instTr("Paket hazırlanıyor…", "Preparing package…"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            val isDowngrade = info.installedVersionCode != null &&
                info.versionCode != null &&
                info.versionCode < info.installedVersionCode
            val isLegacyApi = info.targetSdkVersion != null && info.targetSdkVersion in 1..28

            val iconPop = remember(info.packageName, info.appName) { Animatable(0.76f) }
            LaunchedEffect(info) {
                iconPop.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.60f, stiffness = 360f),
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val bmp = info.icon
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = iconPop.value
                        scaleY = iconPop.value
                    },
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(64.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "APK",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = info.appName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (info.packageName != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = info.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val verText = when {
                        info.installedVersion != null && info.versionName != null ->
                            "v${info.installedVersion} → v${info.versionName}"
                        info.versionName != null -> "v${info.versionName}"
                        else -> null
                    }
                    if (verText != null) {
                        Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                            Text(
                                text = verText,
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                    Surface(shape = CircleShape, color = scheme.surfaceContainerHighest) {
                        val extra = if (info.splitCount > 1) " · ${info.splitCount} APK" else ""
                        Text(
                            text = FileStore.sizeText(info.totalSize) + extra,
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = CircleShape, color = scheme.tertiaryContainer) {
                        Text(
                            text = backendLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                    if (isDowngrade) {
                        Surface(shape = CircleShape, color = scheme.errorContainer) {
                            Text(
                                text = instTr("Sürüm Düşürme", "Downgrade"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (isLegacyApi) {
                        Surface(shape = CircleShape, color = scheme.errorContainer) {
                            Text(
                                text = instTr("Eski API (${info.targetSdkVersion})", "Legacy API (${info.targetSdkVersion})"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = installing,
                    enter = fadeIn(tween(200)) + expandVertically(spring(dampingRatio = 0.82f, stiffness = 400f)),
                    exit = fadeOut(tween(160)) + shrinkVertically(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LinearWavyProgressIndicator(
                            progress = { smoothProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = instTr(
                                "Kuruluyor… %${(progress * 100).toInt()}",
                                "Installing… ${(progress * 100).toInt()}%",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                AnimatedVisibility(
                    visible = errorMsg != null,
                    enter = fadeIn(tween(200)) + expandVertically() + scaleIn(initialScale = 0.94f),
                    exit = fadeOut(tween(150)) + shrinkVertically(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.errorContainer,
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = scheme.onErrorContainer)
                            Text(
                                text = errorMsg.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onErrorContainer,
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = doneSuccess,
                    enter = fadeIn(tween(220)) + expandVertically() +
                        scaleIn(spring(dampingRatio = 0.65f, stiffness = 380f), initialScale = 0.92f),
                    exit = fadeOut(tween(150)) + shrinkVertically(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.onPrimaryContainer)
                            Text(
                                text = instTr("Uygulama başarıyla kuruldu.", "App installed successfully."),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                AnimatedContent(
                    targetState = doneSuccess,
                    transitionSpec = {
                        ((fadeIn(tween(200)) + scaleIn(initialScale = 0.95f)) togetherWith
                            (fadeOut(tween(140)) + scaleOut(targetScale = 0.95f)))
                            .using(null)
                    },
                    label = "installActionsSwitch",
                ) { done ->
                    val leftFocus = remember { FocusRequester() }
                    val rightFocus = remember { FocusRequester() }
                    LaunchedEffect(done) {
                        val target = if (done && info.packageName == null) leftFocus else rightFocus
                        runCatching { target.requestFocus() }
                    }

                    val installLabel = when {
                        isDowngrade -> instTr("Düşür", "Downgrade")
                        info.installedVersion != null -> instTr("Güncelle", "Update")
                        else -> stringResource(R.string.action_install)
                    }

                    if (tvStyle) {
                        if (done) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TvActionPill(
                                    label = stringResource(R.string.action_ok),
                                    containerColor = scheme.secondaryContainer,
                                    contentColor = scheme.onSecondaryContainer,
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(leftFocus)
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            down = FocusRequester.Cancel
                                            left = FocusRequester.Cancel
                                            right = if (info.packageName != null) rightFocus else FocusRequester.Cancel
                                        },
                                )
                                val pkg = info.packageName
                                if (pkg != null) {
                                    TvActionPill(
                                        label = stringResource(R.string.action_open),
                                        icon = Icons.Filled.Check,
                                        containerColor = scheme.primary,
                                        contentColor = scheme.onPrimary,
                                        onClick = {
                                            ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
                                                runCatching { ctx.startActivity(it) }
                                            }
                                            onDismiss()
                                        },
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .focusRequester(rightFocus)
                                            .focusProperties {
                                                up = FocusRequester.Cancel
                                                down = FocusRequester.Cancel
                                                left = leftFocus
                                                right = FocusRequester.Cancel
                                            },
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TvActionPill(
                                    label = stringResource(R.string.action_cancel),
                                    icon = Icons.Filled.Close,
                                    containerColor = scheme.secondaryContainer,
                                    contentColor = scheme.onSecondaryContainer,
                                    onClick = { if (!installing) onDismiss() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(leftFocus)
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            down = FocusRequester.Cancel
                                            left = FocusRequester.Cancel
                                            right = rightFocus
                                        },
                                )
                                TvActionPill(
                                    label = installLabel,
                                    icon = Icons.Filled.Check,
                                    containerColor = scheme.primary,
                                    contentColor = scheme.onPrimary,
                                    onClick = { if (!installing) startInstall(isDowngrade) },
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .focusRequester(rightFocus)
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            down = FocusRequester.Cancel
                                            left = leftFocus
                                            right = FocusRequester.Cancel
                                        },
                                )
                            }
                        }
                    } else {
                        if (done) {
                            var okFocused by remember { mutableStateOf(false) }
                            var openFocused by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onDismiss,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .focusRequester(leftFocus)
                                        .onFocusChanged { okFocused = it.isFocused }
                                        .animatedTvFocusRing(CircleShape, okFocused, scheme.primary, scheme.surfaceContainerLow),
                                ) {
                                    Text(stringResource(R.string.action_ok), fontWeight = FontWeight.SemiBold)
                                }
                                val pkg = info.packageName
                                if (pkg != null) {
                                    Button(
                                        onClick = {
                                            ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
                                                runCatching { ctx.startActivity(it) }
                                            }
                                            onDismiss()
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .height(52.dp)
                                            .focusRequester(rightFocus)
                                            .onFocusChanged { openFocused = it.isFocused }
                                            .animatedTvFocusRing(CircleShape, openFocused, scheme.primary, scheme.surfaceContainerLow),
                                    ) {
                                        Text(stringResource(R.string.action_open), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        } else {
                            var cancelFocused by remember { mutableStateOf(false) }
                            var installFocused by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onDismiss,
                                    enabled = !installing,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .focusRequester(leftFocus)
                                        .onFocusChanged { cancelFocused = it.isFocused }
                                        .animatedTvFocusRing(CircleShape, cancelFocused, scheme.primary, scheme.surfaceContainerLow),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_cancel), fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = { startInstall(isDowngrade) },
                                    enabled = !installing,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(52.dp)
                                        .focusRequester(rightFocus)
                                        .onFocusChanged { installFocused = it.isFocused }
                                        .animatedTvFocusRing(CircleShape, installFocused, scheme.primary, scheme.surfaceContainerLow),
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(text = installLabel, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm != null) {
                    runCatching {
                        context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(
                    context,
                    instTr("Uygulama kuruldu.", "App installed."),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Toast.makeText(
                    context,
                    msg?.ifBlank { null } ?: instTr("Kurulum başarısız oldu.", "Installation failed."),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
}
