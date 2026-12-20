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
        val name = resolveWearDisplayName(this, uri)
        return if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            InstallSource(name = name, file = File(uri.path!!))
        } else {
            InstallSource(name = name, uri = uri)
        }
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
                        if (!n.isNullOrBlank()) return n
                    }
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "package.apk"
}
