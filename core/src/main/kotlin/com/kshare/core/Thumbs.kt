package com.kshare.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap

/** Resim önizlemesi ve APK simgesi üretir. */
object Thumbs {
    private val cache = LruCache<String, Bitmap>(40)
    private val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    fun load(ctx: Context, uri: Uri, name: String, px: Int): Bitmap? {
        val key = "$uri@$px"
        cache.get(key)?.let { return it }
        val ext = name.substringAfterLast('.', "").lowercase()
        val bmp = try {
            when {
                ext == "apk" -> apkIcon(ctx, uri, px)
                ext in imageExt -> decode(ctx, uri, px)
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
        if (bmp != null) cache.put(key, bmp)
        return bmp
    }

    private fun pathOf(ctx: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.path
        return ctx.contentResolver
            .query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }

    private fun apkIcon(ctx: Context, uri: Uri, px: Int): Bitmap? {
        val path = pathOf(ctx, uri) ?: return null
        val pm = ctx.packageManager
        val info = pm.getPackageArchiveInfo(path, 0) ?: return null
        val ai = info.applicationInfo ?: return null
        ai.sourceDir = path
        ai.publicSourceDir = path
        return ai.loadIcon(pm).toBitmap(px, px)
    }

    private fun decode(ctx: Context, uri: Uri, px: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
}
