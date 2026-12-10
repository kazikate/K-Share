package com.kshare.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

data class UriInfo(val name: String, val size: Long)

object UriInfos {
    fun of(ctx: Context, uri: Uri): UriInfo {
        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            return UriInfo(f.name.ifEmpty { "dosya" }, f.length())
        }
        var name: String? = null
        var size = -1L
        try {
            ctx.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        name = c.getString(0)
                        size = if (c.isNull(1)) -1L else c.getLong(1)
                    }
                }
        } catch (_: Exception) {
        }
        return UriInfo(name ?: uri.lastPathSegment ?: "dosya", size)
    }
}
