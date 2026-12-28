package com.kshare.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.kshare.desktop.net.DesktopStatsStore
import com.kshare.desktop.net.WebAccessClient
import com.kshare.desktop.net.WebAccessStatus
import com.kshare.desktop.net.WebQrConfig
import com.kshare.desktop.net.WebQrState
import com.kshare.desktop.net.WebReceivedItem
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun WebQrScreen(
    state: WebQrState,
    onAddFiles: () -> Unit,
    onRemoveFile: (File) -> Unit,
    onClearFiles: () -> Unit,
    onOpenFile: (File) -> Unit,
    onUpdateConfig: ((WebQrConfig) -> WebQrConfig) -> Unit,
    onApproveClient: (String) -> Unit,
    onDenyClient: (String) -> Unit,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
) {
    val density = LocalDensity.current
    var settingsHeightPx by remember { mutableIntStateOf(0) }
    val syncedBottomHeight = if (settingsHeightPx > 0) {
        with(density) { settingsHeightPx.toDp() }
    } else {
        268.dp
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(0.46f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WebSharedFilesCard(
                files = state.sharedFiles,
                onAddFiles = onAddFiles,
                onRemoveFile = onRemoveFile,
                onClearFiles = onClearFiles,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            WebReceivedFilesCard(
                items = state.receivedItems,
                onOpenFile = onOpenFile,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }

        Column(
            modifier = Modifier
                .weight(0.54f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WebQrHeroCard(
                state = state,
                onStartServer = onStartServer,
                onStopServer = onStopServer,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                WebQrSettingsCard(
                    config = state.config,
                    onUpdateConfig = onUpdateConfig,
                    modifier = Modifier
                        .weight(1f)
                        .onSizeChanged { size ->
                            if (size.height > 0) settingsHeightPx = size.height
                        },
                )

                WebQrAccessRequestsCard(
                    clients = state.accessClients,
                    onApprove = onApproveClient,
                    onDeny = onDenyClient,
                    modifier = Modifier
                        .weight(1f)
                        .height(syncedBottomHeight),
                )
            }
        }
    }
}

@Composable
private fun WebSharedFilesCard(
    files: List<File>,
    onAddFiles: () -> Unit,
    onRemoveFile: (File) -> Unit,
    onClearFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val dashColor = scheme.primary.copy(alpha = 0.38f)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Shared Files (${files.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                    Text(
                        text = "PC → Browser · Drag & drop files anywhere",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (files.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = onClearFiles,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Button(
                        onClick = onAddFiles,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Files", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (files.isEmpty()) {
                val dropShape = RoundedCornerShape(20.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(dropShape)
                        .clickable(onClick = onAddFiles),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRoundRect(
                            color = dashColor,
                            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                            ),
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = "Drop files here or click Add Files",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "Files added here become downloadable in the browser",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(files, key = { it.absolutePath }) { file ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FileTypeBadge(
                                    fileName = file.name,
                                    containerColor = scheme.primaryContainer,
                                    iconTint = scheme.onPrimaryContainer,
                                    size = 40.dp,
                                    file = file,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                                    )
                                    Text(
                                        text = DesktopStatsStore.formatBytes(file.length()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                MaterialCancelIconButton(onClick = { onRemoveFile(file) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebReceivedFilesCard(
    items: List<WebReceivedItem>,
    onOpenFile: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = "Received from Web (${items.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                    Text(
                        text = "Browser → PC · Uploaded files & text notes",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                }
            }

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No uploads from browser yet.\nFiles and links sent from the web page will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        WebReceivedRow(
                            item = item,
                            onOpenFile = onOpenFile,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebReceivedRow(
    item: WebReceivedItem,
    onOpenFile: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_400L)
            copied = false
        }
    }

    val rowShape = RoundedCornerShape(18.dp)
    Surface(
        shape = rowShape,
        color = scheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
            .clickable(enabled = item.file != null || item.noteText != null) {
                when {
                    item.file != null -> onOpenFile(item.file)
                    item.noteText != null -> {
                        copyTextToClipboard(item.noteText)
                        copied = true
                    }
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (item.file != null) {
                FileTypeBadge(
                    fileName = item.name,
                    containerColor = ExpressiveGreenContainer.copy(alpha = 0.55f),
                    iconTint = ExpressiveOnGreen,
                    size = 40.dp,
                    file = item.file,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = scheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
                Text(
                    text = "${DesktopStatsStore.formatBytes(item.size)} · ${item.fromLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
            }

            if (item.file != null) {
                FilledTonalButton(
                    onClick = { onOpenFile(item.file) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text("Open", style = MaterialTheme.typography.labelMedium)
                }
            } else if (item.noteText != null) {
                FilledTonalButton(
                    onClick = {
                        copyTextToClipboard(item.noteText)
                        copied = true
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Filled.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (copied) "Copied" else "Copy", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun WebQrHeroCard(
    state: WebQrState,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var copiedUrl by remember { mutableStateOf(false) }

    LaunchedEffect(copiedUrl) {
        if (copiedUrl) {
            delay(1_400L)
            copiedUrl = false
        }
    }

    val mins = state.remainingSeconds / 60
    val secs = state.remainingSeconds % 60
    val timerText = String.format(Locale.US, "%02d:%02d", mins, secs)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Web QR",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    AnimatedVisibility(
                        visible = state.running && state.url.isNotBlank(),
                        enter = fadeIn(tween(200)) + expandHorizontally(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            expandFrom = Alignment.End,
                        ),
                        exit = fadeOut(tween(150)) + shrinkHorizontally(shrinkTowards = Alignment.End),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clip(CircleShape)
                                    .clickable {
                                        copyTextToClipboard(state.url)
                                        copiedUrl = true
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = if (copiedUrl) "Copied!" else state.url,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = if (copiedUrl) scheme.primary else scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .basicMarquee(iterations = Int.MAX_VALUE),
                                    )
                                    Icon(
                                        imageVector = if (copiedUrl) Icons.Filled.Check else Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy URL",
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = scheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = timerText,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            state.error?.let { err ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = scheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                val qrSize = minOf(maxHeight, maxWidth * 0.56f).coerceIn(112.dp, 320.dp)
                val compactHeight = maxHeight < 210.dp
                val showPin = state.config.pinEnabled && state.pinCode.isNotBlank()

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(if (compactHeight) 12.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(if (compactHeight) 20.dp else 24.dp),
                        color = Color.White,
                        modifier = Modifier.size(qrSize),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(if (compactHeight) 10.dp else 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.running && state.url.isNotBlank()) {
                                QrCodeCanvas(
                                    content = state.url,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = "Server Stopped",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.DarkGray,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(
                            space = if (compactHeight) 6.dp else 10.dp,
                            alignment = Alignment.CenterVertically,
                        ),
                    ) {
                        // weight(1f, fill = false): PIN karti her zaman once olculup yerini alir, asla kesilmez
                        Surface(
                            shape = RoundedCornerShape(if (compactHeight) 16.dp else 18.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = if (compactHeight) 12.dp else 14.dp,
                                    vertical = if (compactHeight) 8.dp else 14.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(if (compactHeight) 3.dp else 6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = if (state.config.httpsEnabled) ExpressiveOnGreen else scheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (state.config.httpsEnabled) "HTTPS Encrypted" else "Local HTTP",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                                    )
                                }
                                if (state.config.httpsEnabled && !state.sha256Fingerprint.isNullOrBlank()) {
                                    Text(
                                        text = "SHA-256 Fingerprint:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    if (compactHeight && showPin) {
                                        Text(
                                            text = state.sha256Fingerprint,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                            ),
                                            color = scheme.primary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .basicMarquee(iterations = Int.MAX_VALUE),
                                        )
                                    } else {
                                        Text(
                                            text = state.sha256Fingerprint,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                lineHeight = 15.sp,
                                            ),
                                            color = scheme.primary,
                                            maxLines = if (compactHeight) 2 else 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Scan the QR code with any phone or browser on the same Wi-Fi to share files.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = if (compactHeight && showPin) 2 else 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (showPin) {
                            Surface(
                                shape = RoundedCornerShape(if (compactHeight) 14.dp else 16.dp),
                                color = scheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = if (compactHeight) 12.dp else 14.dp,
                                            vertical = if (compactHeight) 7.dp else 10.dp,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "6-Digit PIN",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.onSecondaryContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .basicMarquee(iterations = Int.MAX_VALUE),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = state.pinCode.chunked(3).joinToString(" "),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = 2.sp,
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSecondaryContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.running) {
                Button(
                    onClick = onStopServer,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Stop Server", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = onStartServer,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Start Server", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun QrCodeCanvas(
    content: String,
    modifier: Modifier = Modifier,
) {
    val matrix: BitMatrix? = remember(content) {
        runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 0,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
    }

    val qrInk = Color(0xFF1B1626)

    Canvas(modifier = modifier) {
        val m = matrix ?: return@Canvas
        val cols = m.width
        val rows = m.height
        if (cols <= 0 || rows <= 0) return@Canvas

        val cell = minOf(size.width / cols, size.height / rows)
        val offX = (size.width - cell * cols) / 2f
        val offY = (size.height - cell * rows) / 2f

        fun inFinder(x: Int, y: Int): Boolean {
            val topLeft = x in 0..6 && y in 0..6
            val topRight = x in (cols - 7) until cols && y in 0..6
            val bottomLeft = x in 0..6 && y in (rows - 7) until rows
            return topLeft || topRight || bottomLeft
        }

        val dotRadius = cell * 0.43f
        for (y in 0 until rows) {
            for (x in 0 until cols) {
                if (m[x, y] && !inFinder(x, y)) {
                    drawCircle(
                        color = qrInk,
                        radius = dotRadius,
                        center = Offset(
                            x = offX + (x + 0.5f) * cell,
                            y = offY + (y + 0.5f) * cell,
                        ),
                    )
                }
            }
        }

        val finders = listOf(
            0 to 0,
            (cols - 7) to 0,
            0 to (rows - 7),
        )
        for ((fx, fy) in finders) {
            drawRoundRect(
                color = qrInk,
                topLeft = Offset(offX + (fx + 0.5f) * cell, offY + (fy + 0.5f) * cell),
                size = Size(6f * cell, 6f * cell),
                cornerRadius = CornerRadius(1.9f * cell, 1.9f * cell),
                style = Stroke(width = cell * 1.02f),
            )
            drawRoundRect(
                color = qrInk,
                topLeft = Offset(offX + (fx + 2f) * cell, offY + (fy + 2f) * cell),
                size = Size(3f * cell, 3f * cell),
                cornerRadius = CornerRadius(0.95f * cell, 0.95f * cell),
            )
        }
    }
}

@Composable
private fun WebQrSettingsCard(
    config: WebQrConfig,
    onUpdateConfig: ((WebQrConfig) -> WebQrConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Web QR Settings",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp)
                    .basicMarquee(iterations = Int.MAX_VALUE),
            )
            WebCompactToggle(
                title = "Require approval",
                subtitle = "Files stay hidden until you accept",
                checked = config.requireApproval,
                onToggle = { onUpdateConfig { it.copy(requireApproval = !it.requireApproval) } },
            )
            WebCompactToggle(
                title = "Allow browser uploads",
                subtitle = "Save browser files & notes to PC",
                checked = config.allowUploads,
                onToggle = { onUpdateConfig { it.copy(allowUploads = !it.allowUploads) } },
            )
            WebCompactToggle(
                title = "PIN protection",
                subtitle = "6-digit code for shared Wi-Fi",
                checked = config.pinEnabled,
                onToggle = { onUpdateConfig { it.copy(pinEnabled = !it.pinEnabled) } },
            )
            WebCompactToggle(
                title = "One-time share",
                subtitle = "Auto-stop server after first download",
                checked = config.oneTimeShare,
                onToggle = { onUpdateConfig { it.copy(oneTimeShare = !it.oneTimeShare) } },
            )
            WebCompactToggle(
                title = "HTTPS encryption",
                subtitle = "Encrypts local Wi-Fi traffic with TLS",
                checked = config.httpsEnabled,
                onToggle = { onUpdateConfig { it.copy(httpsEnabled = !it.httpsEnabled) } },
            )
        }
    }
}

@Composable
private fun WebCompactToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            thumbContent = {
                Icon(
                    imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
        )
    }
}

@Composable
private fun WebQrAccessRequestsCard(
    clients: List<WebAccessClient>,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val pendingCount = clients.count { it.status == WebAccessStatus.Pending }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Access Requests ($pendingCount)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE),
            )

            if (clients.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Browsers opening the link will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(clients, key = { it.id }) { client ->
                        WebAccessClientRow(
                            client = client,
                            onApprove = { onApprove(client.id) },
                            onDeny = { onDeny(client.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebAccessClientRow(
    client: WebAccessClient,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val statusLabel = when (client.status) {
        WebAccessStatus.Pending -> "Wants to access files"
        WebAccessStatus.Approved -> "Approved"
        WebAccessStatus.Denied -> "Denied"
    }
    val statusColor = when (client.status) {
        WebAccessStatus.Pending -> scheme.primary
        WebAccessStatus.Approved -> ExpressiveOnGreen
        WebAccessStatus.Denied -> scheme.error
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = client.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(iterations = Int.MAX_VALUE),
                )
                Text(
                    text = "${client.ip} · $statusLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(iterations = Int.MAX_VALUE),
                )
            }

            if (client.status != WebAccessStatus.Approved) {
                Surface(
                    shape = CircleShape,
                    color = scheme.primaryContainer,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onApprove),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Approve",
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (client.status != WebAccessStatus.Denied) {
                Surface(
                    shape = CircleShape,
                    color = scheme.errorContainer,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDeny),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Deny",
                            tint = scheme.onErrorContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun copyTextToClipboard(text: String) {
    runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
}
