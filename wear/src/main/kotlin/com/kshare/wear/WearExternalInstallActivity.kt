package com.kshare.wear

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.dynamicColorScheme
import com.kshare.core.InstallSource
import java.io.File
import java.util.Locale

class WearExternalInstallActivity : ComponentActivity() {
    private var installSource by mutableStateOf<InstallSource?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSource = buildInstallSource(intent)
        if (installSource == null) {
            finish()
            return
        }

        setContent {
            val scheme = dynamicColorScheme(this@WearExternalInstallActivity) ?: ColorScheme()
            MaterialTheme(colorScheme = scheme) {
                installSource?.let { src ->
                    WearInstallerScreen(
                        source = src,
                        onDismiss = { finish() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val next = buildInstallSource(intent)
        if (next != null) installSource = next
    }

    private fun buildInstallSource(intent: Intent?): InstallSource? {
        val uri = intent?.data ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "content" && scheme != "file") return null

        val name = resolveWearDisplayName(this, uri)
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = (intent.type ?: contentResolver.getType(uri))?.lowercase(Locale.ROOT)
        val isSupported = ext in ALLOWED_PACKAGE_EXTS || mime in ALLOWED_PACKAGE_MIMES
        if (!isSupported) return null

        return if (scheme == "file" && !uri.path.isNullOrBlank()) {
            val candidate = runCatching { File(uri.path!!).canonicalFile }.getOrNull() ?: return null
            if (isInsidePrivateAppDir(candidate)) return null
            InstallSource(name = name, file = candidate)
        } else {
            InstallSource(name = name, uri = uri)
        }
    }

    private fun isInsidePrivateAppDir(target: File): Boolean {
        val targetPath = target.path
        val privateDirs = listOfNotNull(
            applicationInfo.dataDir?.let { File(it) },
            filesDir,
            cacheDir,
        ).mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
        return privateDirs.any { dir -> targetPath == dir || targetPath.startsWith("$dir/") }
    }

    private companion object {
        val ALLOWED_PACKAGE_EXTS = setOf("apk", "apks", "xapk", "apkm")
        val ALLOWED_PACKAGE_MIMES = setOf(
            "application/vnd.android.package-archive",
            "application/zip",
            "application/x-zip-compressed",
            "application/octet-stream",
        )
    }
}

private fun resolveWearDisplayName(ctx: Context, uri: Uri): String {
    if (uri.scheme == "content") {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val n = c.getString(idx)
                        if (!n.isNullOrBlank()) return sanitizeWearFileName(n)
                    }
                }
            }
        }
    }
    val raw = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "package.apk"
    return sanitizeWearFileName(raw)
}

private fun sanitizeWearFileName(raw: String): String = raw
    .replace('\\', '/')
    .substringAfterLast('/')
    .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
    .trim()
    .ifEmpty { "package.apk" }
