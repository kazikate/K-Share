package com.kshare.core

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore

data class SavedFile(val uri: Uri, val name: String, val size: Long, val time: Long)

/** Alınan dosyalar İndirilenler/K-Share klasöründe durur. */
object FileStore {
    fun list(context: Context): List<SavedFile> {
        val base = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.DATE_ADDED,
        )
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("Download/K-Share%"))
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.Downloads.DATE_ADDED))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        }
        val out = ArrayList<SavedFile>()
        try {
            context.contentResolver.query(base, projection, args, null)?.use { c ->
                while (c.moveToNext()) {
                    out += SavedFile(
                        ContentUris.withAppendedId(base, c.getLong(0)),
                        c.getString(1) ?: "dosya",
                        c.getLong(2),
                        c.getLong(3) * 1000,
                    )
                }
            }
        } catch (_: SecurityException) {
        }
        return out
    }

    fun delete(context: Context, uri: Uri): Boolean =
        try {
            context.contentResolver.delete(uri, null, null) > 0
        } catch (_: Exception) {
            false
        }

    fun sizeText(bytes: Long): String = when {
        bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
        bytes >= 1_000 -> "${bytes / 1_000} KB"
        else -> "$bytes B"
    }
}
