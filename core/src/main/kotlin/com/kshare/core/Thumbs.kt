package com.kshare.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/** Resim önizlemesi, video karesi, albüm kapağı ve APK simgesi üretir. */
object Thumbs {
    private val cache = LruCache<String, Bitmap>(96)
    private val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
    private val videoExt = setOf("mp4", "mkv", "webm", "3gp", "mov", "avi", "m4v", "ts")
    private val audioExt = setOf("mp3", "m4a", "flac", "ogg", "opus", "wav", "aac")

    // Aynı anda en fazla 2 küçük resim işi: kaydırma akıcı kalır
    private val pool = Executors.newFixedThreadPool(2).asCoroutineDispatcher()

    /** Önbellekte varsa anında döner. */
    fun cached(uri: Uri, px: Int): Bitmap? = cache.get("$uri@$px")

    suspend fun loadAsync(ctx: Context, uri: Uri, name: String, px: Int): Bitmap? =
        withContext(pool) { load(ctx, uri, name, px) }

    fun load(ctx: Context, uri: Uri, name: String, px: Int): Bitmap? {
        val key = "$uri@$px"
        cache.get(key)?.let { return it }
        val ext = name.substringAfterLast('.', "").lowercase()
        val bmp = try {
            when {
                ext == "apk" -> apkIcon(ctx, uri, px)
                ext in imageExt -> decode(ctx, uri, px)
                ext in videoExt -> videoFrame(ctx, uri, px)
                ext in audioExt -> albumArt(ctx, uri, px)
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

    /** Videonun 1. saniyesine yakın kareyi alır. */
    private fun videoFrame(ctx: Context, uri: Uri, px: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            val frame = r.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: r.getFrameAtTime(0L)
                ?: return null
            return fit(frame, px)
        } finally {
            runCatching { r.release() }
        }
    }

    /** Müzik dosyasının gömülü albüm kapağı. */
    private fun albumArt(ctx: Context, uri: Uri, px: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            val data = r.embeddedPicture ?: return null
            val bmp = BitmapFactory.decodeByteArray(data, 0, data.size) ?: return null
            return fit(bmp, px)
        } finally {
            runCatching { r.release() }
        }
    }

    private fun fit(b: Bitmap, px: Int): Bitmap {
        val m = maxOf(b.width, b.height)
        if (m <= px) return b
        val s = px.toFloat() / m
        return Bitmap.createScaledBitmap(
            b,
            (b.width * s).toInt().coerceAtLeast(1),
            (b.height * s).toInt().coerceAtLeast(1),
            true,
        )
    }
}
