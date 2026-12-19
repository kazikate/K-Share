package com.kshare.phone

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun instTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

/**
 * Split APK paketlerini (.apks, .xapk, .apkm) harici uygulama olmadan doğrudan
 * Android PackageInstaller.Session API'si ile kurar.
 */
object ApkBundleInstaller {
    fun isBundle(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("apks", "xapk", "apkm")
    }

    suspend fun installFile(ctx: Context, file: File): String? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext instTr("Dosya bulunamadı.", "File not found.")
        installStream(ctx) { FileInputStream(file) }
    }

    suspend fun installUri(ctx: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            return@withContext installFile(ctx, f)
        }
        installStream(ctx) { ctx.contentResolver.openInputStream(uri) }
    }

    private fun installStream(ctx: Context, open: () -> InputStream?): String? {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${ctx.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(intent)
            }
            return instTr(
                "Önce bilinmeyen kaynaklardan kurulum iznini açıp tekrar dene.",
                "Allow installing unknown apps first, then try again.",
            )
        }

        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        var session: PackageInstaller.Session? = null
        var sessionId = -1

        return try {
            sessionId = installer.createSession(params)
            session = installer.openSession(sessionId)
            val raw = open() ?: run {
                session.abandon()
                return instTr("Paket okunamadı.", "Could not read package.")
            }

            var apkCount = 0
            val buffer = ByteArray(65_536)
            ZipInputStream(BufferedInputStream(raw, 65_536)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val entryName = entry.name
                    if (!entry.isDirectory &&
                        !entryName.startsWith("__MACOSX") &&
                        entryName.lowercase(Locale.ROOT).endsWith(".apk")
                    ) {
                        val safeName = "split_${apkCount}_${entryName.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                        session.openWrite(safeName, 0, -1).use { out ->
                            while (true) {
                                val n = zis.read(buffer)
                                if (n <= 0) break
                                out.write(buffer, 0, n)
                            }
                            session.fsync(out)
                        }
                        apkCount++
                    }
                    zis.closeEntry()
                }
            }

            if (apkCount == 0) {
                session.abandon()
                return instTr("Arşiv içinde kurulabilir APK bulunamadı.", "No installable APK found in archive.")
            }

            val callbackIntent = Intent(ctx, InstallResultReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            val pending = PendingIntent.getBroadcast(ctx, sessionId, callbackIntent, flags)
            session.commit(pending.intentSender)
            session.close()
            null
        } catch (e: Exception) {
            runCatching { session?.abandon() }
            e.localizedMessage ?: instTr("Kurulum başlatılamadı.", "Failed to start installation.")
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
