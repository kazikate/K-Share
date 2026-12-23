package com.kshare.phone

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.MediaStore
import com.kshare.core.FileEntry
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class FileFilter { All, Images, Videos, Audio, Documents, Apks }
internal enum class SortField { Name, Date, Size }
internal enum class SheetSegPos { Single, Top, Middle, Bottom }

internal data class FilterSortKey(
    val query: String,
    val filter: FileFilter,
    val sortField: SortField,
    val sortAsc: Boolean,
)

internal data class ExternalPickerApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Bitmap?,
    val intent: Intent,
)

internal fun fmTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

private val ImageExts = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "svg")
private val VideoExts = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
private val AudioExts = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac")
private val DocExts = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "zip", "rar", "7z")
private val ApkExts = setOf("apk", "apks", "xapk", "apkm")

internal fun FileFilter.matches(e: FileEntry): Boolean {
    if (this == FileFilter.All || e.isDir) return true
    val ext = e.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (this) {
        FileFilter.All -> true
        FileFilter.Images -> ext in ImageExts
        FileFilter.Videos -> ext in VideoExts
        FileFilter.Audio -> ext in AudioExts
        FileFilter.Documents -> ext in DocExts
        FileFilter.Apks -> ext in ApkExts
    }
}

internal fun FileFilter.label(): String = when (this) {
    FileFilter.All -> fmTr("Tümü", "All")
    FileFilter.Images -> fmTr("Görseller", "Images")
    FileFilter.Videos -> fmTr("Videolar", "Videos")
    FileFilter.Audio -> fmTr("Ses", "Audio")
    FileFilter.Documents -> fmTr("Belgeler & Arşiv", "Docs & Archives")
    FileFilter.Apks -> fmTr("Uygulamalar (APK)", "Apps (APK)")
}

internal fun SortField.label(): String = when (this) {
    SortField.Name -> fmTr("Ada göre", "Name")
    SortField.Date -> fmTr("Tarihe göre", "Date")
    SortField.Size -> fmTr("Boyuta göre", "Size")
}

internal suspend fun filterAndSortEntries(
    source: List<FileEntry>,
    query: String,
    filter: FileFilter,
    sortField: SortField,
    sortAsc: Boolean,
): List<FileEntry> = withContext(Dispatchers.IO) {
    val q = query.trim().lowercase(Locale.getDefault())
    val filtered = if (filter == FileFilter.All && q.isEmpty()) {
        source
    } else {
        source.filter { e ->
            filter.matches(e) && (q.isEmpty() || e.name.lowercase(Locale.getDefault()).contains(q))
        }
    }
    when (sortField) {
        SortField.Name -> {
            val keyed = filtered.map { it to it.name.lowercase(Locale.getDefault()) }
            val cmp = compareByDescending<Pair<FileEntry, String>> { it.first.isDir }
                .then(if (sortAsc) compareBy { it.second } else compareByDescending { it.second })
            keyed.sortedWith(cmp).map { it.first }
        }
        SortField.Date -> {
            val keyed = filtered.map { it to it.file.lastModified() }
            val cmp = compareByDescending<Pair<FileEntry, Long>> { it.first.isDir }
                .then(if (sortAsc) compareBy { it.second } else compareByDescending { it.second })
            keyed.sortedWith(cmp).map { it.first }
        }
        SortField.Size -> {
            val cmp = compareByDescending<FileEntry> { it.isDir }
                .then(if (sortAsc) compareBy { it.size } else compareByDescending { it.size })
            filtered.sortedWith(cmp)
        }
    }
}

internal fun zipFolderToCache(ctx: Context, folder: File): Uri? {
    if (!folder.exists() || !folder.isDirectory) return null
    val files = folder.walkTopDown().filter { it.isFile }.toList()
    if (files.isEmpty()) return null
    return runCatching {
        val outDir = File(ctx.cacheDir, "shared_zips").apply { mkdirs() }
        val safeName = folder.name.replace(Regex("[^a-zA-Z0-9._-]+"), "_").trim('_').ifEmpty { "folder" }
        val outFile = File(outDir, "$safeName.zip")
        val buffer = ByteArray(65_536)
        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            val basePath = folder.absolutePath.trimEnd(File.separatorChar) + File.separatorChar
            for (f in files) {
                val rel = f.absolutePath.removePrefix(basePath).replace(File.separatorChar, '/')
                zos.putNextEntry(ZipEntry("${folder.name}/$rel"))
                FileInputStream(f).use { ins ->
                    while (true) {
                        val n = ins.read(buffer)
                        if (n <= 0) break
                        zos.write(buffer, 0, n)
                    }
                }
                zos.closeEntry()
            }
        }
        Uri.fromFile(outFile)
    }.getOrNull()
}

internal fun queryExternalPickerApps(ctx: Context): List<ExternalPickerApp> {
    val pm = ctx.packageManager
    val probes = listOf(
        Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        },
        Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        },
        Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "audio/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        },
    )

    val seen = HashSet<String>()
    val result = ArrayList<ExternalPickerApp>()

    for (probe in probes) {
        val matches = pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
        for (ri in matches) {
            val ai = ri.activityInfo ?: continue
            if (ai.packageName == ctx.packageName) continue
            if (!seen.add(ai.packageName)) continue

            val label = ri.loadLabel(pm)?.toString()?.ifBlank { ai.packageName } ?: ai.packageName
            val bmp = runCatching { pickerDrawableToBitmap(ri.loadIcon(pm), 96) }.getOrNull()
            val targeted = Intent(probe).apply {
                component = ComponentName(ai.packageName, ai.name)
            }
            result += ExternalPickerApp(
                packageName = ai.packageName,
                activityName = ai.name,
                label = label,
                icon = bmp,
                intent = targeted,
            )
        }
    }
    return result.sortedBy { it.label.lowercase(Locale.getDefault()) }
}

private fun pickerDrawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(canvas)
    return bmp
}
