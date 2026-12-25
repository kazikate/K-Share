package com.kshare.core

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Kurulacak kaynak dosya (doğrudan File veya content:// Uri). */
data class InstallSource(
    val name: String,
    val file: File? = null,
    val uri: Uri? = null,
)

/** Ayrıştırılmış paket bilgileri. */
data class ParsedPackage(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val installedVersionName: String?,
    val installedVersionCode: Long?,
    val icon: Bitmap?,
    val format: String,
    val splitCount: Int,
    val localFile: File,
    val isTempFile: Boolean,
    val selectedEntries: List<String>,
) {
    val isUpdate: Boolean get() = installedVersionName != null
}

sealed interface InstallResult {
    data object Success : InstallResult
    data object Canceled : InstallResult
    data class Error(val message: String) : InstallResult
}

/**
 * APK, APKS, XAPK ve APKM paketlerini boyut/girdi sınırlarıyla güvenli şekilde ayrıştırıp
 * Android PackageInstaller.Session üzerinden kurar.
 */
object ApkInstaller {

    private const val MAX_PACKAGE_BYTES = 1_500L * 1024L * 1024L
    private const val MAX_INSPECT_BASE_BYTES = 512L * 1024L * 1024L
    private const val MAX_ARCHIVE_ENTRIES = 512
    private const val MAX_SPLIT_ENTRIES = 64
    private const val PROGRESS_THROTTLE_MS = 80L

    private val ABI_TOKENS = listOf("arm64_v8a", "armeabi_v7a", "armeabi", "x86_64", "x86")
    private val DPI_MAP = mapOf(
        "ldpi" to 120,
        "mdpi" to 160,
        "tvdpi" to 213,
        "hdpi" to 240,
        "xhdpi" to 320,
        "xxhdpi" to 480,
        "xxxhdpi" to 640,
    )

    fun canInstall(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(ctx: Context): Boolean = try {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    } catch (_: Exception) {
        false
    }

    fun launchApp(ctx: Context, packageName: String): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun canLaunch(ctx: Context, packageName: String): Boolean =
        ctx.packageManager.getLaunchIntentForPackage(packageName) != null

    fun cleanup(parsed: ParsedPackage?) {
        if (parsed != null && parsed.isTempFile) {
            runCatching { parsed.localFile.delete() }
        }
    }

    suspend fun inspect(ctx: Context, source: InstallSource): Result<ParsedPackage> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = source.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val (localFile, isTemp) = materializeFile(ctx, source, ext)
            try {
                val isBundle = ext in setOf("apks", "xapk", "apkm")

                if (!isBundle) {
                    val info = parseApkFile(ctx, localFile, source.name.substringBeforeLast('.'))
                        ?: error(tr(ctx, "Paket okunamadı", "Could not parse package"))
                    info.copy(
                        format = "APK",
                        splitCount = 1,
                        localFile = localFile,
                        isTempFile = isTemp,
                        selectedEntries = emptyList(),
                    )
                } else {
                    ZipFile(localFile).use { zip ->
                        val allApkEntries = ArrayList<String>()
                        var scanned = 0
                        val enumEntries = zip.entries()
                        while (enumEntries.hasMoreElements()) {
                            if (++scanned > MAX_ARCHIVE_ENTRIES) {
                                error(tr(ctx, "Arşiv çok fazla dosya içeriyor", "Archive contains too many entries"))
                            }
                            val entry = enumEntries.nextElement()
                            if (entry.isDirectory) continue
                            val name = entry.name
                            if (name.contains("..") || name.indexOf('\u0000') >= 0) continue
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                allApkEntries += name
                            }
                        }
                        require(allApkEntries.isNotEmpty()) {
                            tr(ctx, "Arşiv içinde APK bulunamadı", "No APK found inside archive")
                        }

                        val selected = filterSplits(ctx, allApkEntries).take(MAX_SPLIT_ENTRIES)
                        val baseEntryName = pickBaseEntry(selected)
                        val baseEntry = zip.getEntry(baseEntryName)
                            ?: error(tr(ctx, "Temel APK bulunamadı", "Base APK entry not found"))
                        val tempBase = File(ctx.cacheDir, "kshare_inspect_${System.nanoTime()}.apk")
                        try {
                            zip.getInputStream(baseEntry).use { ins ->
                                FileOutputStream(tempBase).use { out ->
                                    copyWithLimit(ins, out, MAX_INSPECT_BASE_BYTES)
                                }
                            }
                            val info = parseApkFile(ctx, tempBase, source.name.substringBeforeLast('.'))
                                ?: error(tr(ctx, "Paket okunamadı", "Could not parse package"))
                            info.copy(
                                format = ext.uppercase(Locale.ROOT),
                                splitCount = selected.size,
                                localFile = localFile,
                                isTempFile = isTemp,
                                selectedEntries = selected,
                            )
                        } finally {
                            runCatching { tempBase.delete() }
                        }
                    }
                }
            } catch (t: Throwable) {
                if (isTemp) runCatching { localFile.delete() }
                throw t
            }
        }
    }

    /**
     * Kurulum oturumunu başlatır. Dönen lambda iptal/temizlik için çağrılabilir.
     */
    suspend fun install(
        ctx: Context,
        parsed: ParsedPackage,
        onProgress: (Float?) -> Unit,
        onResult: (InstallResult) -> Unit,
    ): () -> Unit {
        val app = ctx.applicationContext
        val installer = app.packageManager.packageInstaller
        val activityRef = WeakReference(ctx.findActivity())
        val mainHandler = Handler(Looper.getMainLooper())

        var sessionId = -1
        var receiver: BroadcastReceiver? = null
        var sessionCallback: PackageInstaller.SessionCallback? = null
        var addedKeepScreenOn = false
        val finished = AtomicBoolean(false)
        val committed = AtomicBoolean(false)
        var lastProgressPostMs = 0L

        fun postProgress(value: Float?, force: Boolean = false) {
            if (finished.get()) return
            val now = SystemClock.uptimeMillis()
            if (!force && value != null && now - lastProgressPostMs < PROGRESS_THROTTLE_MS) return
            lastProgressPostMs = now
            mainHandler.post {
                if (!finished.get()) onProgress(value)
            }
        }

        fun setKeepScreenOn(enable: Boolean) {
            mainHandler.post {
                val act = activityRef.get() ?: return@post
                if (act.isFinishing || act.isDestroyed) return@post
                if (enable) {
                    val alreadyOn = (act.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
                    if (!alreadyOn) {
                        act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        addedKeepScreenOn = true
                    }
                } else if (addedKeepScreenOn) {
                    act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    addedKeepScreenOn = false
                }
            }
        }

        fun cleanupResources() {
            setKeepScreenOn(false)
            receiver?.let { r ->
                receiver = null
                runCatching { app.unregisterReceiver(r) }
            }
            sessionCallback?.let { cb ->
                sessionCallback = null
                runCatching { installer.unregisterSessionCallback(cb) }
            }
        }

        fun finish(res: InstallResult) {
            if (!finished.compareAndSet(false, true)) return
            cleanupResources()
            mainHandler.post { onResult(res) }
        }

        try {
            setKeepScreenOn(true)

            val expectedSize = withContext(Dispatchers.IO) {
                if (parsed.selectedEntries.isEmpty()) {
                    parsed.localFile.length().coerceAtLeast(0L)
                } else {
                    ZipFile(parsed.localFile).use { zip ->
                        parsed.selectedEntries.take(MAX_SPLIT_ENTRIES)
                            .mapNotNull { zip.getEntry(it) }
                            .sumOf { it.size.coerceAtLeast(0L) }
                    }
                }
            }

            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(parsed.packageName)
                if (expectedSize in 1L..MAX_PACKAGE_BYTES) {
                    setSize(expectedSize)
                }
                setInstallReason(PackageManager.INSTALL_REASON_USER)
                if (Build.VERSION.SDK_INT >= 31) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            sessionId = withContext(Dispatchers.IO) { installer.createSession(params) }
            val action = "${app.packageName}.KSHARE_INSTALL_RESULT.$sessionId"

            val rx = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                    val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    when (status) {
                        PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                            postProgress(null, force = true)
                            val confirm = if (Build.VERSION.SDK_INT >= 33) {
                                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(Intent.EXTRA_INTENT)
                            }
                            if (confirm != null) {
                                mainHandler.post {
                                    val act = activityRef.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
                                    val launched = if (act != null) {
                                        runCatching { act.startActivity(confirm) }.isSuccess
                                    } else {
                                        false
                                    }
                                    if (!launched) {
                                        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        runCatching { app.startActivity(confirm) }
                                            .onFailure {
                                                finish(InstallResult.Error(tr(app, "Onay ekranı açılamadı", "Could not open confirmation")))
                                            }
                                    }
                                }
                            } else {
                                finish(InstallResult.Error(tr(app, "Onay ekranı açılamadı", "Could not open confirmation")))
                            }
                        }
                        PackageInstaller.STATUS_SUCCESS -> finish(InstallResult.Success)
                        PackageInstaller.STATUS_FAILURE_ABORTED -> finish(InstallResult.Canceled)
                        else -> finish(InstallResult.Error(friendlyError(app, status, msg)))
                    }
                }
            }
            receiver = rx
            ContextCompat.registerReceiver(app, rx, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)

            val cb = object : PackageInstaller.SessionCallback() {
                override fun onCreated(sid: Int) {}
                override fun onBadgingChanged(sid: Int) {}
                override fun onActiveChanged(sid: Int, active: Boolean) {}
                override fun onProgressChanged(sid: Int, progress: Float) {
                    if (sid != sessionId || finished.get() || !committed.get()) return
                    val mapped = (0.55f + progress.coerceIn(0f, 1f) * 0.43f).coerceIn(0.55f, 0.98f)
                    postProgress(mapped)
                }

                override fun onFinished(sid: Int, success: Boolean) {
                    if (sid != sessionId || finished.get()) return
                    mainHandler.postDelayed({
                        if (!finished.get()) {
                            if (success) {
                                finish(InstallResult.Success)
                            } else {
                                finish(
                                    InstallResult.Error(
                                        tr(app, "Kurulum tamamlanamadı veya iptal edildi", "Installation failed or was canceled"),
                                    ),
                                )
                            }
                        }
                    }, 900L)
                }
            }
            sessionCallback = cb
            installer.registerSessionCallback(cb, mainHandler)

            withContext(Dispatchers.IO) {
                installer.openSession(sessionId).use { session ->
                    if (parsed.selectedEntries.isEmpty()) {
                        val total = parsed.localFile.length().coerceAtLeast(1L)
                        if (total > MAX_PACKAGE_BYTES) {
                            throw IOException(tr(app, "Paket boyutu güvenlik sınırını aşıyor", "Package exceeds size limit"))
                        }
                        parsed.localFile.inputStream().use { ins ->
                            session.openWrite("base.apk", 0, total).use { out ->
                                copyWithLimit(ins, out, MAX_PACKAGE_BYTES) { copied ->
                                    postProgress(((copied.toFloat() / total) * 0.55f).coerceIn(0f, 0.55f))
                                }
                                session.fsync(out)
                            }
                        }
                    } else {
                        ZipFile(parsed.localFile).use { zip ->
                            val entries = parsed.selectedEntries.take(MAX_SPLIT_ENTRIES).mapNotNull { zip.getEntry(it) }
                            val total = entries.sumOf { it.size.coerceAtLeast(0L) }.coerceAtLeast(1L)
                            var totalCopied = 0L
                            entries.forEachIndexed { idx, entry ->
                                val rawLeaf = FileSaver.sanitizeFileName(entry.name.substringAfterLast('/'))
                                val safeName = "${idx}_${rawLeaf.ifBlank { "split.apk" }}"
                                val entryLen = if (entry.size in 1..MAX_PACKAGE_BYTES) entry.size else -1L
                                val remainingBudget = (MAX_PACKAGE_BYTES - totalCopied).coerceAtLeast(0L)
                                if (remainingBudget <= 0L) {
                                    throw IOException(tr(app, "Paket boyutu güvenlik sınırını aşıyor", "Package exceeds size limit"))
                                }
                                zip.getInputStream(entry).use { ins ->
                                    session.openWrite(safeName, 0, entryLen).use { out ->
                                        val written = copyWithLimit(ins, out, remainingBudget) { entryCopied ->
                                            postProgress((((totalCopied + entryCopied).toFloat() / total) * 0.55f).coerceIn(0f, 0.55f))
                                        }
                                        totalCopied += written
                                        session.fsync(out)
                                    }
                                }
                            }
                        }
                    }

                    committed.set(true)
                    postProgress(0.55f, force = true)
                    val callbackIntent = Intent(action).setPackage(app.packageName)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    val pi = PendingIntent.getBroadcast(app, sessionId, callbackIntent, flags)
                    session.commit(pi.intentSender)
                }
            }
        } catch (e: Exception) {
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            finish(InstallResult.Error(e.message ?: tr(app, "Kurulum başlatılamadı", "Could not start installation")))
        }

        return {
            val wasFinished = finished.getAndSet(true)
            cleanupResources()
            if (!wasFinished && sessionId >= 0) {
                runCatching { installer.abandonSession(sessionId) }
            }
        }
    }

    // ---------- yardımcılar ----------

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    private fun copyWithLimit(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long,
        onCopied: ((Long) -> Unit)? = null,
    ): Long {
        val buf = ByteArray(256 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) {
                throw IOException("Paket boyutu izin verilen sınırı aşıyor")
            }
            output.write(buf, 0, n)
            onCopied?.invoke(total)
        }
        return total
    }

    private fun materializeFile(ctx: Context, source: InstallSource, ext: String): Pair<File, Boolean> {
        val f = source.file
        if (f != null && f.exists() && f.canRead()) {
            if (f.length() > MAX_PACKAGE_BYTES) {
                error(tr(ctx, "Paket boyutu güvenlik sınırını aşıyor", "Package exceeds size limit"))
            }
            return f to false
        }
        val uri = source.uri ?: error(tr(ctx, "Dosya bulunamadı", "File not found"))
        if (uri.scheme == "file" && uri.path != null) {
            val direct = File(uri.path!!)
            if (direct.exists() && direct.canRead()) {
                if (direct.length() > MAX_PACKAGE_BYTES) {
                    error(tr(ctx, "Paket boyutu güvenlik sınırını aşıyor", "Package exceeds size limit"))
                }
                return direct to false
            }
        }
        val safeExt = ext.filter { it in 'a'..'z' || it in '0'..'9' }.ifBlank { "apk" }
        val tmp = File(ctx.cacheDir, "kshare_pkg_${System.nanoTime()}.$safeExt")
        try {
            (ctx.contentResolver.openInputStream(uri) ?: error(tr(ctx, "Dosya açılamadı", "Could not open file"))).use { ins ->
                FileOutputStream(tmp).use { out ->
                    copyWithLimit(ins, out, MAX_PACKAGE_BYTES)
                }
            }
            return tmp to true
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    private fun parseApkFile(ctx: Context, apkFile: File, fallbackName: String): ParsedPackage? {
        val pm = ctx.packageManager
        val pkgInfo = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
        } ?: return null

        val appInfo = pkgInfo.applicationInfo
        if (appInfo != null) {
            appInfo.sourceDir = apkFile.absolutePath
            appInfo.publicSourceDir = apkFile.absolutePath
        }
        val label = appInfo?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: fallbackName
        val icon = runCatching { appInfo?.loadIcon(pm)?.toBitmap(144) }.getOrNull()
        val versionName = pkgInfo.versionName ?: ""
        val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)

        val installed = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(pkgInfo.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkgInfo.packageName, 0)
            }
        }.getOrNull()

        return ParsedPackage(
            appName = label,
            packageName = pkgInfo.packageName,
            versionName = versionName,
            versionCode = versionCode,
            installedVersionName = installed?.versionName,
            installedVersionCode = installed?.let { PackageInfoCompat.getLongVersionCode(it) },
            icon = icon,
            format = "APK",
            splitCount = 1,
            localFile = apkFile,
            isTempFile = false,
            selectedEntries = emptyList(),
        )
    }

    private fun pickBaseEntry(entries: List<String>): String =
        entries.firstOrNull { it.substringAfterLast('/').equals("base.apk", ignoreCase = true) }
            ?: entries.firstOrNull { !it.substringAfterLast('/').lowercase(Locale.ROOT).contains("config.") }
            ?: entries.first()

    /**
     * Çoklu mimari/DPI/dil barındıran APKS/XAPK/APKM arşivlerinden bu cihaza uygun olanları seçer.
     */
    private fun filterSplits(ctx: Context, entries: List<String>): List<String> {
        if (entries.size <= 1) return entries

        val abiEntries = mutableListOf<Pair<String, String>>()
        val dpiEntries = mutableListOf<Pair<String, Int>>()
        val langEntries = mutableListOf<Pair<String, String>>()
        val keepAlways = mutableListOf<String>()

        for (e in entries) {
            val fname = e.substringAfterLast('/').lowercase(Locale.ROOT)
            val configToken = extractConfigToken(fname)
            if (configToken == null) {
                keepAlways += e
                continue
            }
            when {
                configToken in ABI_TOKENS -> abiEntries += e to configToken
                configToken in DPI_MAP -> dpiEntries += e to DPI_MAP.getValue(configToken)
                configToken.length == 2 && configToken.all { it in 'a'..'z' } -> langEntries += e to configToken
                else -> keepAlways += e
            }
        }

        val result = ArrayList<String>(keepAlways)

        if (abiEntries.isNotEmpty()) {
            val supported = Build.SUPPORTED_ABIS.map { it.replace('-', '_').lowercase(Locale.ROOT) }
            val bestAbi = supported.firstNotNullOfOrNull { abi ->
                abiEntries.firstOrNull { it.second == abi }?.first
            } ?: abiEntries.first().first
            result += bestAbi
        }

        if (dpiEntries.isNotEmpty()) {
            val deviceDpi = ctx.resources.displayMetrics.densityDpi
            val bestDpi = dpiEntries.minByOrNull { abs(it.second - deviceDpi) }?.first
            if (bestDpi != null) result += bestDpi
        }

        if (langEntries.isNotEmpty()) {
            val devLang = Locale.getDefault().language.lowercase(Locale.ROOT)
            val pickedLangs = langEntries.filter { it.second == devLang || it.second == "en" }.map { it.first }
            if (pickedLangs.isNotEmpty()) {
                result += pickedLangs
            } else {
                result += langEntries.first().first
            }
        }

        return result.distinct()
    }

    private fun extractConfigToken(fileName: String): String? {
        val noExt = fileName.removeSuffix(".apk")
        val marker = "config."
        val idx = noExt.lastIndexOf(marker)
        if (idx >= 0) return noExt.substring(idx + marker.length)
        return null
    }

    private fun Drawable.toBitmap(sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        setBounds(0, 0, sizePx, sizePx)
        draw(canvas)
        return bmp
    }

    private fun friendlyError(ctx: Context, status: Int, raw: String?): String = when (status) {
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
            tr(ctx, "Bu cihazla uyumlu değil", "Incompatible with this device")
        PackageInstaller.STATUS_FAILURE_CONFLICT ->
            tr(ctx, "Mevcut uygulamayla çakışıyor", "Conflicts with existing app")
        PackageInstaller.STATUS_FAILURE_STORAGE ->
            tr(ctx, "Yeterli depolama alanı yok", "Not enough storage space")
        PackageInstaller.STATUS_FAILURE_INVALID ->
            tr(ctx, "Geçersiz veya bozuk paket", "Invalid or corrupted package")
        PackageInstaller.STATUS_FAILURE_BLOCKED ->
            tr(ctx, "Kurulum sistem tarafından engellendi", "Installation blocked by system")
        else -> raw?.takeIf { it.isNotBlank() } ?: tr(ctx, "Kurulum başarısız oldu", "Installation failed")
    }

    private fun tr(ctx: Context, trText: String, enText: String): String =
        if (Locale.getDefault().language == "tr") trText else enText
}
