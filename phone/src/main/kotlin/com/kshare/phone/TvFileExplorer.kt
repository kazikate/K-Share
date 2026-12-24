package com.kshare.phone

import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kshare.core.FileStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun TvFileExplorerScreen(
    selectedUris: List<Uri>,
    onToggleSelect: (Uri) -> Unit,
    onSendSelected: (List<Uri>) -> Unit,
    onOpenFile: (Uri, String) -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    val rootDir = remember { Environment.getExternalStorageDirectory() }
    val downloadDir = remember { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }
    val kshareDir = remember { File(downloadDir, "K-Share").apply { mkdirs() } }

    var currentDir by remember { mutableStateOf(kshareDir) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var reloadTick by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(currentDir, reloadTick) {
        entries = withContext(Dispatchers.IO) {
            currentDir.listFiles()
                ?.filter { !it.name.startsWith(".") }
                ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
                .orEmpty()
        }
        listState.scrollToItem(0)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (currentDir.parentFile != null && currentDir.absolutePath != rootDir.absolutePath) {
                        TvActionPill(
                            label = tvUiTr("Yukarı", "Up"),
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                            onClick = { currentDir.parentFile?.let { currentDir = it } },
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = tvUiTr("Dosya Gezgini", "File Explorer"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = currentDir.absolutePath,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (selectedUris.isNotEmpty()) {
                        TvActionPill(
                            label = tvUiTr("Gönder (${selectedUris.size})", "Send (${selectedUris.size})"),
                            customGlyph = { c -> TvSendGlyph(18.dp, c) },
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                            onClick = { onSendSelected(selectedUris) },
                        )
                    }
                    TvActionPill(
                        label = tvUiTr("Yenile", "Refresh"),
                        icon = Icons.Filled.Refresh,
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        onClick = { reloadTick++ },
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvActionPill(
                        label = "K-Share",
                        containerColor = if (currentDir == kshareDir) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        contentColor = if (currentDir == kshareDir) scheme.onPrimaryContainer else scheme.onSurface,
                        onClick = { currentDir = kshareDir },
                    )
                    TvActionPill(
                        label = tvUiTr("İndirilenler", "Downloads"),
                        containerColor = if (currentDir == downloadDir) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        contentColor = if (currentDir == downloadDir) scheme.onPrimaryContainer else scheme.onSurface,
                        onClick = { currentDir = downloadDir },
                    )
                    TvActionPill(
                        label = tvUiTr("Dahili Depolama", "Internal Storage"),
                        containerColor = if (currentDir == rootDir) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        contentColor = if (currentDir == rootDir) scheme.onPrimaryContainer else scheme.onSurface,
                        onClick = { currentDir = rootDir },
                    )
                }
            }
        }

        if (entries.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = tvUiTr("Bu klasör boş veya erişim izni gerekiyor.", "Folder is empty or storage permission is needed."),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            SheetScrollFadeBox(
                listState = listState,
                fadeColor = scheme.background,
                modifier = Modifier.weight(1f),
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(entries, key = { it.absolutePath }) { file ->
                        val uri = remember(file.absolutePath) { Uri.fromFile(file) }
                        val isSelected = uri in selectedUris
                        val isApk = !file.isDirectory && isInstallablePackage(file.name)

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) scheme.primaryContainer.copy(alpha = 0.55f) else scheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TvFocusableCard(
                                    onClick = {
                                        if (file.isDirectory) currentDir = file else onToggleSelect(uri)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = scheme.surfaceContainerHigh.copy(alpha = 0.5f),
                                    focusedContainerColor = scheme.primaryContainer,
                                    modifier = Modifier.weight(1f),
                                ) { focused ->
                                    val tint = if (focused) scheme.onPrimaryContainer else scheme.onSurface
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (isSelected) {
                                            Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                                        } else {
                                            TvFolderGlyph(20.dp, tint)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = file.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = if (file.isDirectory) {
                                                    tvUiTr("Klasör", "Folder")
                                                } else {
                                                    FileStore.sizeText(file.length()) +
                                                        if (isSelected) tvUiTr(" · Seçildi", " · Selected") else ""
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tint.copy(alpha = 0.75f),
                                            )
                                        }
                                    }
                                }

                                if (!file.isDirectory) {
                                    TvActionPill(
                                        label = if (isApk) tvUiTr("Kur", "Install") else tvUiTr("Aç", "Open"),
                                        icon = Icons.Filled.PlayArrow,
                                        containerColor = scheme.primaryContainer,
                                        contentColor = scheme.onPrimaryContainer,
                                        onClick = { onOpenFile(uri, file.name) },
                                    )
                                    TvActionPill(
                                        label = tvUiTr("Sil", "Delete"),
                                        icon = Icons.Filled.Delete,
                                        containerColor = scheme.errorContainer,
                                        contentColor = scheme.onErrorContainer,
                                        onClick = {
                                            if (runCatching { file.delete() }.getOrDefault(false)) {
                                                reloadTick++
                                            } else {
                                                Toast.makeText(ctx, tvUiTr("Silinemedi", "Could not delete"), Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
