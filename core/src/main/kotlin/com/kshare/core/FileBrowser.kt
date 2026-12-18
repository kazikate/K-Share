package com.kshare.core

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

data class FileEntry(
    val file: File,
    val isDir: Boolean,
    val size: Long,
    val lastModified: Long = file.lastModified(),
) {
    val name: String get() = file.name
}

sealed interface DeleteResult {
    data object Done : DeleteResult
    data object Failed : DeleteResult

    /** Dosya başka bir uygulamaya ait: sistemin onay penceresi açılmalı. */
    class NeedsConsent(val sender: IntentSender) : DeleteResult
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

    fun list(dir: File): List<FileEntry>? {
        val files = dir.listFiles() ?: return null
        val isReceivedDir = dir.name.equals("K-Share", ignoreCase = true) &&
            dir.parentFile?.name.equals("Download", ignoreCase = true)

        val entries = files.map { FileEntry(it, it.isDirectory, if (it.isFile) it.length() else 0L, it.lastModified()) }
        return if (isReceivedDir) {
            entries.sortedWith(
                compareByDescending<FileEntry> { it.isDir }
                    .thenByDescending { it.lastModified }
                    .thenBy { it.name.lowercase() },
            )
        } else {
            entries.sortedWith(
                compareByDescending<FileEntry> { it.isDir }
                    .thenBy { it.name.lowercase() },
            )
        }
    }

    fun rename(file: File, newName: String): Boolean =
        newName.isNotBlank() && !newName.contains('/') && file.renameTo(File(file.parentFile, newName))

    fun delete(file: File): Boolean = file.deleteRecursively()

    fun deleteOrRequest(ctx: Context, file: File): DeleteResult {
        file.deleteRecursively()
        if (!file.exists()) return DeleteResult.Done

        val filesUri = MediaStore.Files.getContentUri("external")
        val uri: Uri? = try {
            ctx.contentResolver.query(
                filesUri,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DATA}=?",
                arrayOf(file.absolutePath),
                null,
            )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(filesUri, c.getLong(0)) else null }
        } catch (_: Exception) {
            null
        }
        if (uri == null) return DeleteResult.Failed

        return try {
            if (ctx.contentResolver.delete(uri, null, null) > 0 || !file.exists()) {
                DeleteResult.Done
            } else {
                DeleteResult.Failed
            }
        } catch (e: SecurityException) {
            when {
                Build.VERSION.SDK_INT >= 30 -> try {
                    DeleteResult.NeedsConsent(
                        MediaStore.createDeleteRequest(ctx.contentResolver, listOf(uri)).intentSender,
                    )
                } catch (_: Exception) {
                    DeleteResult.Failed
                }
                e is RecoverableSecurityException ->
                    DeleteResult.NeedsConsent(e.userAction.actionIntent.intentSender)
                else -> DeleteResult.Failed
            }
        } catch (_: Exception) {
            DeleteResult.Failed
        }
    }

    fun deleteMany(ctx: Context, files: List<File>): DeleteResult {
        val remaining = files.filter { f ->
            f.deleteRecursively()
            f.exists()
        }
        if (remaining.isEmpty()) return DeleteResult.Done

        val filesUri = MediaStore.Files.getContentUri("external")
        val uris = remaining.mapNotNull { f ->
            try {
                ctx.contentResolver.query(
                    filesUri,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA}=?",
                    arrayOf(f.absolutePath),
                    null,
                )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(filesUri, c.getLong(0)) else null }
            } catch (_: Exception) {
                null
            }
        }
        if (uris.isEmpty()) return DeleteResult.Failed

        val needConsent = uris.filter { u ->
            try {
                ctx.contentResolver.delete(u, null, null) <= 0
            } catch (_: SecurityException) {
                true
            } catch (_: Exception) {
                false
            }
        }
        if (needConsent.isEmpty()) return DeleteResult.Done
        return if (Build.VERSION.SDK_INT >= 30) {
            try {
                DeleteResult.NeedsConsent(
                    MediaStore.createDeleteRequest(ctx.contentResolver, needConsent).intentSender,
                )
            } catch (_: Exception) {
                DeleteResult.Failed
            }
        } else {
            DeleteResult.Failed
        }
    }

    fun delete(ctx: Context, file: File): Boolean = deleteOrRequest(ctx, file) == DeleteResult.Done
}

object FileActions {
    private val INSTALLABLE_EXTS = setOf("apk", "apks", "xapk", "apkm")

    private fun authority(ctx: Context) = "${ctx.packageName}.kshare.files"

    fun uriFor(ctx: Context, file: File): Uri = FileProvider.getUriForFile(ctx, authority(ctx), file)

    fun isInstallable(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in INSTALLABLE_EXTS

    fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    fun open(ctx: Context, file: File): String? = openUri(ctx, uriFor(ctx, file), file.name)

    fun openUri(ctx: Context, uri: Uri, name: String): String? {
        val isApk = name.endsWith(".apk", ignoreCase = true)
        if (isApk && !ctx.packageManager.canRequestPackageInstalls()) {
            return try {
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                ctx.getString(R.string.core_err_apk_install_permission)
            } catch (_: Exception) {
                ctx.getString(R.string.core_err_apk_install_open_failed)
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
            ctx.getString(R.string.core_err_no_app_to_open)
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
            ctx.getString(R.string.core_err_share_failed)
        }
    }
}
