package com.kshare.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(0.52f)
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
                .weight(0.48f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WebQrHeroCard(
                state = state,
                onStartServer = onStartServer,
                onStopServer = onStopServer,
                modifier = Modifier.fillMaxWidth(),
            )

            WebQrSettingsCard(
                config = state.config,
                onUpdateConfig = onUpdateConfig,
                modifier = Modifier.fillMaxWidth(),
            )

            WebQrAccessRequestsCard(
                clients = state.accessClients,
                onApprove = onApproveClient,
                onDeny = onDenyClient,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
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
                    )
                    Text(
                        text = "PC → Browser · Drag & drop files anywhere",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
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
                                    size = 38.dp,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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
                Column {
                    Text(
                        text = "Received from Web (${items.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "Browser → PC · Uploaded files & text notes",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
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

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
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
                    size = 38.dp,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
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
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${DesktopStatsStore.formatBytes(item.size)} · ${item.fromLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                )

                Spacer(Modifier.weight(1f))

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
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = if (copiedUrl) Icons.Filled.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy URL",
                                    tint = scheme.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = scheme.secondaryContainer,
                        ) {
                            Text(
                                text = timerText,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            state.error?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    modifier = Modifier.size(136.dp),
                ) {
                    if (state.running && state.url.isNotBlank()) {
                        QrCodeCanvas(
                            content = state.url,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Stopped",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.DarkGray,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnimatedVisibility(
                        visible = state.config.pinEnabled && state.pinCode.isNotBlank(),
                        enter = fadeIn(tween(200)) + expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ) + scaleIn(initialScale = 0.92f),
                        exit = fadeOut(tween(150)) + shrinkVertically() + scaleOut(targetScale = 0.94f),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = scheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "PIN",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSecondaryContainer,
                                )
                                Text(
                                    text = state.pinCode.chunked(3).joinToString(" "),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 2.sp,
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSecondaryContainer,
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = if (state.config.httpsEnabled) scheme.primary else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (state.config.httpsEnabled) "TLS SHA-256" else "Local HTTP",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                )
                            }
                            AnimatedVisibility(
                                visible = state.sha256Fingerprint != null,
                                enter = fadeIn(tween(220)) + expandVertically(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                ),
                                exit = fadeOut(tween(150)) + shrinkVertically(),
                            ) {
                                Text(
                                    text = state.sha256Fingerprint.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 14.sp,
                                    ),
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (state.sha256Fingerprint == null) {
                                Text(
                                    text = "Enable HTTPS below to encrypt traffic and display the certificate SHA-256 fingerprint.",
                                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 14.sp),
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if (state.running) {
                FilledTonalButton(
                    onClick = onStopServer,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop Server", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = onStartServer,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                ) {
                    Text("Start Web QR Server", fontWeight = FontWeight.SemiBold)
                }
            }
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
        shape = RoundedCornerShape(26.dp),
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
                modifier = Modifier.padding(bottom = 2.dp),
            )
            CompactWebToggleRow(
                title = "Require approval",
                subtitle = "Files stay hidden until accepted",
                checked = config.requireApproval,
                onToggle = { onUpdateConfig { it.copy(requireApproval = !it.requireApproval) } },
            )
            CompactWebToggleRow(
                title = "Allow browser uploads",
                subtitle = "Save browser files & notes to PC",
                checked = config.allowUploads,
                onToggle = { onUpdateConfig { it.copy(allowUploads = !it.allowUploads) } },
            )
            CompactWebToggleRow(
                title = "PIN protection",
                subtitle = "6-digit code",
                checked = config.pinEnabled,
                onToggle = { onUpdateConfig { it.copy(pinEnabled = !it.pinEnabled) } },
            )
            CompactWebToggleRow(
                title = "One-time share",
                subtitle = "Auto-stop after first download",
                checked = config.oneTimeShare,
                onToggle = { onUpdateConfig { it.copy(oneTimeShare = !it.oneTimeShare) } },
            )
            CompactWebToggleRow(
                title = "HTTPS encryption",
                subtitle = "Encrypts local Wi-Fi with TLS",
                checked = config.httpsEnabled,
                onToggle = { onUpdateConfig { it.copy(httpsEnabled = !it.httpsEnabled) } },
            )
        }
    }
}

@Composable
private fun CompactWebToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val rowShape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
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
        shape = RoundedCornerShape(26.dp),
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
            )

            if (clients.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No pending access requests.\nConnected browsers will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(clients, key = { it.id }) { client ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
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
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${client.ip} · ${client.status.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (client.status) {
                                            WebAccessStatus.Approved -> ExpressiveOnGreen
                                            WebAccessStatus.Denied -> scheme.error
                                            WebAccessStatus.Pending -> scheme.primary
                                        },
                                    )
                                }
                                if (client.status != WebAccessStatus.Approved) {
                                    FilledTonalButton(
                                        onClick = { onApprove(client.id) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                                    }
                                }
                                if (client.status != WebAccessStatus.Denied) {
                                    FilledTonalButton(
                                        onClick = { onDeny(client.id) },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = scheme.errorContainer,
                                            contentColor = scheme.onErrorContainer,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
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
            )
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
    }

    Canvas(modifier = modifier.aspectRatio(1f)) {
        val m = matrix ?: return@Canvas
        val n = m.width.coerceAtLeast(1)
        val cell = size.minDimension / n.toFloat()
        val dotColor = Color(0xFF141118)

        fun isFinder(x: Int, y: Int): Boolean =
            (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)

        fun drawFinder(ox: Int, oy: Int) {
            val x0 = ox * cell
            val y0 = oy * cell
            val outer = cell * 7f
            drawRoundRect(
                color = dotColor,
                topLeft = Offset(x0 + cell * 0.5f, y0 + cell * 0.5f),
                size = Size(outer - cell, outer - cell),
                cornerRadius = CornerRadius(cell * 1.6f, cell * 1.6f),
                style = Stroke(width = cell),
            )
            drawRoundRect(
                color = dotColor,
                topLeft = Offset(x0 + cell * 2f, y0 + cell * 2f),
                size = Size(cell * 3f, cell * 3f),
                cornerRadius = CornerRadius(cell * 0.9f, cell * 0.9f),
            )
        }

        drawFinder(0, 0)
        drawFinder(n - 7, 0)
        drawFinder(0, n - 7)

        val dotSize = cell * 0.82f
        val dotOffset = (cell - dotSize) * 0.5f
        val dotRadius = CornerRadius(dotSize * 0.45f, dotSize * 0.45f)
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (isFinder(x, y) || !m.get(x, y)) continue
                drawRoundRect(
                    color = dotColor,
                    topLeft = Offset(x * cell + dotOffset, y * cell + dotOffset),
                    size = Size(dotSize, dotSize),
                    cornerRadius = dotRadius,
                )
            }
        }
    }
}

private fun copyTextToClipboard(text: String) {
    runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
}
