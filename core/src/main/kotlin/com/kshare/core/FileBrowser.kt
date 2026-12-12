package com.kshare.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

data class FileEntry(val file: File, val isDir: Boolean, val size: Long) {
    val name: String get() = file.name
}

object FileBrowser {
    val root: File get() = Environment.getExternalStorageDirectory()

    fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else true

    fun accessIntent(pkg: String): Intent {
        val intent = if (Build.VERSION.SDK_INT >= 30) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$pkg"))
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** İzin ekranını açmayı dener; hiçbiri açılmazsa false döner. */
    fun requestAccess(ctx: Context): Boolean {
        val candidates = listOf(
            accessIntent(ctx.packageName),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        for (i in candidates) {
            try {
                ctx.startActivity(i)
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    /** Erişim yoksa null döner. Klasörler önce, sonra ada göre. */
    fun list(dir: File): List<FileEntry>? {
        val files = dir.listFiles() ?: return null
        return files
            .map { FileEntry(it, it.isDirectory, if (it.isFile) it.length() else 0L) }
            .sortedWith(compareByDescending<FileEntry> { it.isDir }.thenBy { it.name.lowercase() })
    }

    fun rename(file: File, newName: String): Boolean =
        newName.isNotBlank() && !newName.contains('/') && file.renameTo(File(file.parentFile, newName))

    fun delete(file: File): Boolean = file.deleteRecursively()

    /**
     * Önce doğrudan siler; olmazsa (tüm dosya erişimi yoksa) Android'in medya kaydı üzerinden siler.
     * K-Share'in kendi aldığı dosyalar için ikinci yol izinsiz çalışır.
     */
    fun delete(ctx: Context, file: File): Boolean {
        if (file.deleteRecursively() && !file.exists()) return true
        return try {
            val n = ctx.contentResolver.delete(
                MediaStore.Files.getContentUri("external"),
                "${MediaStore.MediaColumns.DATA}=?",
                arrayOf(file.absolutePath),
            )
            n > 0 || !file.exists()
        } catch (_: Exception) {
            !file.exists()
        }
    }
}

object FileActions {
    private fun authority(ctx: Context) = "${ctx.packageName}.kshare.files"

    fun uriFor(ctx: Context, file: File): Uri = FileProvider.getUriForFile(ctx, authority(ctx), file)

    fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    fun open(ctx: Context, file: File): String? = openUri(ctx, uriFor(ctx, file), file.name)

    /** Başarılıysa null, değilse kullanıcıya gösterilecek mesaj döner. APK ise kurulum ekranını açar. */
    fun openUri(ctx: Context, uri: Uri, name: String): String? {
        val isApk = name.endsWith(".apk", ignoreCase = true)
        if (isApk && !ctx.packageManager.canRequestPackageInstalls()) {
            return try {
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                "“Bilinmeyen uygulamaları yükle” iznini ver, sonra tekrar dokun"
            } catch (_: Exception) {
                "Bu cihazda APK kurulum izni açılamadı"
            }
        }
        val mime = if (isApk) "application/vnd.android.package-archive" else mimeOf(name)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(intent)
            null
        } catch (_: Exception) {
            "Bu dosyayı açacak uygulama yok"
        }
    }

    fun share(ctx: Context, file: File): String? {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeOf(file.name)
            putExtra(Intent.EXTRA_STREAM, uriFor(ctx, file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            null
        } catch (_: Exception) {
            "Paylaşılamadı"
        }
    }
}
