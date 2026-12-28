package com.kshare.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.kshare.desktop.dt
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val fontScale = minOf(maxWidth / 1080.dp, maxHeight / 680.dp).coerceIn(0.76f, 1.0f)
        val widthBucket = (maxWidth.value / 28f).toInt()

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
                    fontScale = fontScale,
                    widthBucket = widthBucket,
                    onAddFiles = onAddFiles,
                    onRemoveFile = onRemoveFile,
                    onClearFiles = onClearFiles,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )

                WebReceivedFilesCard(
                    items = state.receivedItems,
                    fontScale = fontScale,
                    widthBucket = widthBucket,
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
                    fontScale = fontScale,
                    widthBucket = widthBucket,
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
                        fontScale = fontScale,
                        widthBucket = widthBucket,
                        onUpdateConfig = onUpdateConfig,
                        modifier = Modifier
                            .weight(1f)
                            .onSizeChanged { size ->
                                if (size.height > 0) settingsHeightPx = size.height
                            },
                    )

                    WebQrAccessRequestsCard(
                        clients = state.accessClients,
                        fontScale = fontScale,
                        widthBucket = widthBucket,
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
}

private fun TextStyle.scaled(factor: Float): TextStyle {
    val newFont = if (fontSize.isSpecified) (fontSize.value * factor).coerceAtLeast(9f).sp else fontSize
    val newLine = if (lineHeight.isSpecified) (lineHeight.value * factor).coerceAtLeast(11.5f).sp else lineHeight
    return copy(fontSize = newFont, lineHeight = newLine)
}

@Composable
private fun AutoFitText(
    text: String,
    style: TextStyle,
    color: Color,
    fontScale: Float,
    widthBucket: Int,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    minFontSize: TextUnit = 9.sp,
    textAlign: TextAlign? = null,
) {
    val baseSp = (if (style.fontSize.isSpecified) style.fontSize.value else 14f) * fontScale
    var shrinkFactor by remember(text, baseSp, widthBucket) { mutableFloatStateOf(1f) }
    val resolvedSp = (baseSp * shrinkFactor).coerceAtLeast(minFontSize.value)
    val resolvedLineHeight = if (style.lineHeight.isSpecified) {
        (style.lineHeight.value * fontScale * shrinkFactor).coerceAtLeast(resolvedSp * 1.15f).sp
    } else {
        style.lineHeight
    }

    Text(
        text = text,
        style = style.copy(fontSize = resolvedSp.sp, lineHeight = resolvedLineHeight),
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        onTextLayout = { layout ->
            if (layout.hasVisualOverflow && resolvedSp > minFontSize.value + 0.1f) {
                val minFactor = (minFontSize.value / baseSp.coerceAtLeast(1f)).coerceAtMost(1f)
                val next = (shrinkFactor * 0.9f).coerceAtLeast(minFactor)
                if (next < shrinkFactor - 0.005f) {
                    shrinkFactor = next
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun WebSharedClearButton(
    visible: Boolean,
    fontScale: Float,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + expandHorizontally(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ) + scaleIn(initialScale = 0.88f, animationSpec = tween(220)),
        exit = fadeOut(tween(150)) + shrinkHorizontally(tween(180)) + scaleOut(
            targetScale = 0.88f,
            animationSpec = tween(150),
        ),
    ) {
        FilledTonalButton(
            onClick = onClick,
            shape = CircleShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.errorContainer,
                contentColor = scheme.onErrorContainer,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = dt("Temizle", "Clear"),
                style = MaterialTheme.typography.labelMedium.scaled(fontScale),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun WebSharedFilesCard(
    files: List<File>,
    fontScale: Float,
    widthBucket: Int,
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
                    AutoFitText(
                        text = dt("Paylaşılan Dosyalar (${files.size})", "Shared Files (${files.size})"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        fontScale = fontScale,
                        widthBucket = widthBucket,
                    )
                    AutoFitText(
                        text = dt(
                            "PC → Tarayıcı · Dosyaları herhangi bir yere sürükleyip bırak",
                            "PC → Browser · Drag & drop files anywhere",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        fontScale = fontScale,
                        widthBucket = widthBucket,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WebSharedClearButton(
                        visible = files.isNotEmpty(),
                        fontScale = fontScale,
                        onClick = onClearFiles,
                    )
                    Button(
                        onClick = onAddFiles,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = dt("Dosya Ekle", "Add Files"),
                            style = MaterialTheme.typography.labelMedium.scaled(fontScale),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = files.isEmpty(),
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )).togetherWith(
                        fadeOut(tween(160)) + scaleOut(targetScale = 0.96f, animationSpec = tween(160)),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "shared-files-state",
            ) { isEmpty ->
                if (isEmpty) {
                    val dropShape = RoundedCornerShape(20.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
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
                                text = dt(
                                    "Dosyaları buraya bırak veya Dosya Ekle'ye tıkla",
                                    "Drop files here or click Add Files",
                                ),
                                style = MaterialTheme.typography.titleSmall.scaled(fontScale),
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = dt(
                                    "Buraya eklenen dosyalar tarayıcıdan indirilebilir olur",
                                    "Files added here become downloadable in the browser",
                                ),
                                style = MaterialTheme.typography.bodySmall.scaled(fontScale),
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(files, key = { it.absolutePath }) { file ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = tween(250),
                                        placementSpec = spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                        fadeOutSpec = tween(180),
                                    ),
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
                                        AutoFitText(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.onSurface,
                                            fontScale = fontScale,
                                            widthBucket = widthBucket,
                                        )
                                        Text(
                                            text = DesktopStatsStore.formatBytes(file.length()),
                                            style = MaterialTheme.typography.labelSmall.scaled(fontScale),
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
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
}

@Composable
private fun WebReceivedFilesCard(
    items: List<WebReceivedItem>,
    fontScale: Float,
    widthBucket: Int,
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
            Column(Modifier.fillMaxWidth()) {
                AutoFitText(
                    text = dt("Web'den Alınanlar (${items.size})", "Received from Web (${items.size})"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    fontScale = fontScale,
                    widthBucket = widthBucket,
                )
                AutoFitText(
                    text = dt(
                        "Tarayıcı → PC · Yüklenen dosyalar ve metin notları",
                        "Browser → PC · Uploaded files & text notes",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    fontScale = fontScale,
                    widthBucket = widthBucket,
                )
            }

            AnimatedContent(
                targetState = items.isEmpty(),
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )).togetherWith(
                        fadeOut(tween(160)) + scaleOut(targetScale = 0.96f, animationSpec = tween(160)),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "received-files-state",
            ) { isEmpty ->
                if (isEmpty) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = dt(
                                "Henüz tarayıcıdan yükleme yapılmadı.\nWeb sayfasından gönderilen dosya ve bağlantılar burada görünecek.",
                                "No uploads from browser yet.\nFiles and links sent from the web page will appear here.",
                            ),
                            style = MaterialTheme.typography.bodySmall.scaled(fontScale),
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(items, key = { it.id }) { item ->
                            WebReceivedRow(
                                item = item,
                                fontScale = fontScale,
                                widthBucket = widthBucket,
                                onOpenFile = onOpenFile,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(260),
                                    placementSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                    fadeOutSpec = tween(180),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebReceivedRow(
    item: WebReceivedItem,
    fontScale: Float,
    widthBucket: Int,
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
                AutoFitText(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    fontScale = fontScale,
                    widthBucket = widthBucket,
                )
                AutoFitText(
                    text = "${DesktopStatsStore.formatBytes(item.size)} · ${item.fromLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    fontScale = fontScale,
                    widthBucket = widthBucket,
                )
            }

            if (item.file != null) {
                FilledTonalButton(
                    onClick = { onOpenFile(item.file) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(dt("Aç", "Open"), style = MaterialTheme.typography.labelMedium.scaled(fontScale))
                }
            } else if (item.noteText != null) {
                val copyBg by animateColorAsState(
                    targetValue = if (copied) scheme.primaryContainer else scheme.secondaryContainer,
                    animationSpec = tween(220),
                    label = "note-copy-bg",
                )
                val copyFg by animateColorAsState(
                    targetValue = if (copied) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                    animationSpec = tween(220),
                    label = "note-copy-fg",
                )
                FilledTonalButton(
                    onClick = {
                        copyTextToClipboard(item.noteText)
                        copied = true
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = copyBg,
                        contentColor = copyFg,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ),
                ) {
                    AnimatedContent(
                        targetState = copied,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)))
                                .togetherWith(fadeOut(tween(130)) + scaleOut(targetScale = 0.85f, animationSpec = tween(130)))
                        },
                        label = "note-copy-content",
                    ) { isCopied ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isCopied) Icons.Filled.Check else Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isCopied) dt("Kopyalandı", "Copied") else dt("Kopyala", "Copy"),
                                style = MaterialTheme.typography.labelMedium.scaled(fontScale),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebQrHeaderStatusChips(
    visible: Boolean,
    url: String,
    timerText: String,
    copiedUrl: Boolean,
    fontScale: Float,
    widthBucket: Int,
    onCopyUrl: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val urlChipBg by animateColorAsState(
        targetValue = if (copiedUrl) scheme.primaryContainer else scheme.surfaceContainerHigh,
        animationSpec = tween(240),
        label = "url-chip-bg",
    )
    val urlChipFg by animateColorAsState(
        targetValue = if (copiedUrl) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = tween(240),
        label = "url-chip-fg",
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + expandHorizontally(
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
                color = urlChipBg,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(CircleShape)
                    .clickable(onClick = onCopyUrl),
            ) {
                AnimatedContent(
                    targetState = copiedUrl,
                    contentAlignment = Alignment.CenterEnd,
                    transitionSpec = {
                        (fadeIn(tween(180, delayMillis = 50)) togetherWith fadeOut(tween(90)))
                            .using(
                                SizeTransform(clip = true) { _, _ ->
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    )
                                },
                            )
                    },
                    label = "url-copy-label",
                ) { isCopied ->
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AutoFitText(
                            text = if (isCopied) dt("Kopyalandı!", "Copied!") else url,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = if (isCopied) FontWeight.SemiBold else FontWeight.Normal,
                            color = urlChipFg,
                            fontScale = fontScale,
                            widthBucket = widthBucket,
                            minFontSize = 8.5.sp,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = if (isCopied) Icons.Filled.Check else Icons.Rounded.ContentCopy,
                            contentDescription = dt("Bağlantıyı Kopyala", "Copy URL"),
                            tint = urlChipFg,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = scheme.surfaceContainerHigh,
            ) {
                Text(
                    text = timerText,
                    style = MaterialTheme.typography.labelMedium.scaled(fontScale).copy(fontFamily = FontFamily.Monospace),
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

@Composable
private fun WebQrErrorBanner(
    error: String?,
    fontScale: Float,
) {
    val scheme = MaterialTheme.colorScheme
    var lastError by remember { mutableStateOf("") }
    if (!error.isNullOrBlank()) lastError = error

    AnimatedVisibility(
        visible = !error.isNullOrBlank(),
        enter = fadeIn(tween(200)) + expandVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ),
        exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = scheme.errorContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = lastError,
                style = MaterialTheme.typography.bodySmall.scaled(fontScale),
                color = scheme.onErrorContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun WebQrPinCard(
    visible: Boolean,
    pinCode: String,
    compactHeight: Boolean,
    fontScale: Float,
    widthBucket: Int,
) {
    val scheme = MaterialTheme.colorScheme
    var lastPin by remember { mutableStateOf("") }
    if (pinCode.isNotBlank()) lastPin = pinCode

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)) + expandVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ) + scaleIn(
            initialScale = 0.94f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ),
        exit = fadeOut(tween(160)) + shrinkVertically(tween(200)) + scaleOut(
            targetScale = 0.94f,
            animationSpec = tween(160),
        ),
    ) {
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
                AutoFitText(
                    text = dt("6 Haneli PIN", "6-Digit PIN"),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSecondaryContainer,
                    fontScale = fontScale,
                    widthBucket = widthBucket,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                AnimatedContent(
                    targetState = lastPin.chunked(3).joinToString(" "),
                    transitionSpec = {
                        (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 3 })
                            .togetherWith(fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 3 })
                    },
                    label = "pin-code-text",
                ) { formattedPin ->
                    Text(
                        text = formattedPin,
                        style = MaterialTheme.typography.titleMedium.scaled(fontScale).copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = (2f * fontScale).sp,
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

@Composable
private fun WebQrHeroCard(
    state: WebQrState,
    fontScale: Float,
    widthBucket: Int,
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

    val lockTint by animateColorAsState(
        targetValue = if (state.config.httpsEnabled) ExpressiveOnGreen else scheme.onSurfaceVariant,
        animationSpec = tween(250),
        label = "https-lock-tint",
    )
    val serverBtnBg by animateColorAsState(
        targetValue = if (state.running) scheme.errorContainer else scheme.primary,
        animationSpec = tween(240),
        label = "server-btn-bg",
    )
    val serverBtnFg by animateColorAsState(
        targetValue = if (state.running) scheme.onErrorContainer else scheme.onPrimary,
        animationSpec = tween(240),
        label = "server-btn-fg",
    )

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
                    style = MaterialTheme.typography.titleMedium.scaled(fontScale),
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    WebQrHeaderStatusChips(
                        visible = state.running && state.url.isNotBlank(),
                        url = state.url,
                        timerText = timerText,
                        copiedUrl = copiedUrl,
                        fontScale = fontScale,
                        widthBucket = widthBucket,
                        onCopyUrl = {
                            copyTextToClipboard(state.url)
                            copiedUrl = true
                        },
                    )
                }
            }

            WebQrErrorBanner(error = state.error, fontScale = fontScale)

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                val qrSize = minOf(maxHeight, maxWidth * 0.56f).coerceIn(112.dp, 320.dp)
                val compactHeight = maxHeight < 210.dp
                val showPin = state.config.pinEnabled && state.pinCode.isNotBlank()
                val qrTarget = if (state.running && state.url.isNotBlank()) state.url else null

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
                            AnimatedContent(
                                targetState = qrTarget,
                                transitionSpec = {
                                    (fadeIn(tween(260)) + scaleIn(
                                        initialScale = 0.92f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )).togetherWith(
                                        fadeOut(tween(170)) + scaleOut(
                                            targetScale = 0.92f,
                                            animationSpec = tween(170),
                                        ),
                                    )
                                },
                                label = "qr-canvas-transition",
                            ) { activeUrl ->
                                if (activeUrl != null) {
                                    QrCodeCanvas(
                                        content = activeUrl,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = dt("Sunucu Durduruldu", "Server Stopped"),
                                            style = MaterialTheme.typography.labelMedium.scaled(fontScale),
                                            color = Color.DarkGray,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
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
                        Surface(
                            shape = RoundedCornerShape(if (compactHeight) 16.dp else 18.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .animateContentSize(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                ),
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
                                        tint = lockTint,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    AnimatedContent(
                                        targetState = state.config.httpsEnabled,
                                        transitionSpec = {
                                            (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 })
                                                .togetherWith(fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 3 })
                                        },
                                        modifier = Modifier.weight(1f),
                                        label = "https-title-transition",
                                    ) { isHttps ->
                                        AutoFitText(
                                            text = if (isHttps) dt("HTTPS Şifreli", "HTTPS Encrypted") else dt("Yerel HTTP", "Local HTTP"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.onSurface,
                                            fontScale = fontScale,
                                            widthBucket = widthBucket,
                                        )
                                    }
                                }

                                AnimatedContent(
                                    targetState = Triple(
                                        state.config.httpsEnabled,
                                        state.sha256Fingerprint,
                                        compactHeight && showPin,
                                    ),
                                    transitionSpec = {
                                        (fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 5 })
                                            .togetherWith(fadeOut(tween(160)))
                                    },
                                    label = "https-body-transition",
                                ) { (isHttps, fingerprint, isCompactWithPin) ->
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(if (compactHeight) 2.dp else 4.dp),
                                    ) {
                                        if (isHttps && !fingerprint.isNullOrBlank()) {
                                            Text(
                                                text = dt("SHA-256 Parmak İzi:", "SHA-256 Fingerprint:"),
                                                style = MaterialTheme.typography.labelSmall.scaled(fontScale),
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                            if (isCompactWithPin) {
                                                AutoFitText(
                                                    text = fingerprint,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                    ),
                                                    color = scheme.primary,
                                                    fontScale = fontScale,
                                                    widthBucket = widthBucket,
                                                    minFontSize = 8.sp,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            } else {
                                                Text(
                                                    text = fingerprint,
                                                    style = MaterialTheme.typography.labelSmall.scaled(fontScale).copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        lineHeight = (15f * fontScale).sp,
                                                    ),
                                                    color = scheme.primary,
                                                    maxLines = if (compactHeight) 2 else 3,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = dt(
                                                    "Dosya paylaşmak için aynı Wi-Fi ağındaki herhangi bir telefon veya tarayıcıyla QR kodu tara.",
                                                    "Scan the QR code with any phone or browser on the same Wi-Fi to share files.",
                                                ),
                                                style = MaterialTheme.typography.bodySmall.scaled(fontScale),
                                                color = scheme.onSurfaceVariant,
                                                maxLines = if (isCompactWithPin) 2 else 4,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        WebQrPinCard(
                            visible = showPin,
                            pinCode = state.pinCode,
                            compactHeight = compactHeight,
                            fontScale = fontScale,
                            widthBucket = widthBucket,
                        )
                    }
                }
            }

            Button(
                onClick = if (state.running) onStopServer else onStartServer,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = serverBtnBg,
                    contentColor = serverBtnFg,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = state.running,
                    transitionSpec = {
                        (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 3 })
                            .togetherWith(fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 3 })
                    },
                    label = "server-btn-content",
                ) { running ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (running) Icons.Filled.Close else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (running) dt("Sunucuyu Durdur", "Stop Server") else dt("Sunucuyu Başlat", "Start Server"),
                            style = MaterialTheme.typography.labelLarge.scaled(fontScale),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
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
    fontScale: Float,
    widthBucket: Int,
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
            AutoFitText(
                text = dt("Web QR Ayarları", "Web QR Settings"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                fontScale = fontScale,
                widthBucket = widthBucket,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
            )
            WebCompactToggle(
                title = dt("Onay gerektir", "Require approval"),
                subtitle = dt("Sen onaylayana kadar dosyalar gizli kalır", "Files stay hidden until you accept"),
                checked = config.requireApproval,
                fontScale = fontScale,
                widthBucket = widthBucket,
                onToggle = { onUpdateConfig { it.copy(requireApproval = !it.requireApproval) } },
            )
            WebCompactToggle(
                title = dt("Tarayıcı yüklemelerine izin ver", "Allow browser uploads"),
                subtitle = dt("Tarayıcıdan gelen dosya ve notları PC'ye kaydet", "Save browser files & notes to PC"),
                checked = config.allowUploads,
                fontScale = fontScale,
                widthBucket = widthBucket,
                onToggle = { onUpdateConfig { it.copy(allowUploads = !it.allowUploads) } },
            )
            WebCompactToggle(
                title = dt("PIN koruması", "PIN protection"),
                subtitle = dt("Ortak Wi-Fi ağları için 6 haneli kod", "6-digit code for shared Wi-Fi"),
                checked = config.pinEnabled,
                fontScale = fontScale,
                widthBucket = widthBucket,
                onToggle = { onUpdateConfig { it.copy(pinEnabled = !it.pinEnabled) } },
            )
            WebCompactToggle(
                title = dt("Tek seferlik paylaşım", "One-time share"),
                subtitle = dt("İlk indirmeden sonra sunucuyu otomatik durdur", "Auto-stop server after first download"),
                checked = config.oneTimeShare,
                fontScale = fontScale,
                widthBucket = widthBucket,
                onToggle = { onUpdateConfig { it.copy(oneTimeShare = !it.oneTimeShare) } },
            )
            WebCompactToggle(
                title = dt("HTTPS şifreleme", "HTTPS encryption"),
                subtitle = dt("Yerel Wi-Fi trafiğini TLS ile şifreler", "Encrypts local Wi-Fi traffic with TLS"),
                checked = config.httpsEnabled,
                fontScale = fontScale,
                widthBucket = widthBucket,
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
    fontScale: Float,
    widthBucket: Int,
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
            AutoFitText(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                fontScale = fontScale,
                widthBucket = widthBucket,
                modifier = Modifier.fillMaxWidth(),
            )
            AutoFitText(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                fontScale = fontScale,
                widthBucket = widthBucket,
                modifier = Modifier.fillMaxWidth(),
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
    fontScale: Float,
    widthBucket: Int,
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
            AutoFitText(
                text = dt("Erişim İstekleri ($pendingCount)", "Access Requests ($pendingCount)"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                fontScale = fontScale,
                widthBucket = widthBucket,
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedContent(
                targetState = clients.isEmpty(),
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )).togetherWith(
                        fadeOut(tween(160)) + scaleOut(targetScale = 0.96f, animationSpec = tween(160)),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "access-requests-state",
            ) { isEmpty ->
                if (isEmpty) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = dt(
                                "Bağlantıyı açan tarayıcılar burada görünecek.",
                                "Browsers opening the link will appear here.",
                            ),
                            style = MaterialTheme.typography.bodySmall.scaled(fontScale),
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(clients, key = { it.id }) { client ->
                            WebAccessClientRow(
                                client = client,
                                fontScale = fontScale,
                                widthBucket = widthBucket,
                                onApprove = { onApprove(client.id) },
                                onDeny = { onDeny(client.id) },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(260),
                                    placementSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                    fadeOutSpec = tween(180),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebAccessActionButton(
    visible: Boolean,
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.75f, animationSpec = tween(200)) + expandHorizontally(),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.75f, animationSpec = tween(150)) + shrinkHorizontally(),
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun WebAccessClientRow(
    client: WebAccessClient,
    fontScale: Float,
    widthBucket: Int,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val statusLabel = when (client.status) {
        WebAccessStatus.Pending -> dt("Dosyalara erişmek istiyor", "Wants to access files")
        WebAccessStatus.Approved -> dt("Onaylandı", "Approved")
        WebAccessStatus.Denied -> dt("Reddedildi", "Denied")
    }
    val statusColor by animateColorAsState(
        targetValue = when (client.status) {
            WebAccessStatus.Pending -> scheme.primary
            WebAccessStatus.Approved -> ExpressiveOnGreen
            WebAccessStatus.Denied -> scheme.error
        },
        animationSpec = tween(220),
        label = "access-status-color",
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                AutoFitText(
                    text = client.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    fontScale = fontScale,
                    widthBucket = widthBucket,
                    modifier = Modifier.fillMaxWidth(),
                )
                AnimatedContent(
                    targetState = "${client.ip} · $statusLabel",
                    transitionSpec = {
                        fadeIn(tween(200)).togetherWith(fadeOut(tween(140)))
                    },
                    label = "access-status-text",
                ) { subtitle ->
                    AutoFitText(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontScale = fontScale,
                        widthBucket = widthBucket,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            WebAccessActionButton(
                visible = client.status != WebAccessStatus.Approved,
                icon = Icons.Filled.Check,
                contentDescription = dt("Onayla", "Approve"),
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                onClick = onApprove,
            )

            WebAccessActionButton(
                visible = client.status != WebAccessStatus.Denied,
                icon = Icons.Filled.Close,
                contentDescription = dt("Reddet", "Deny"),
                containerColor = scheme.errorContainer,
                contentColor = scheme.onErrorContainer,
                onClick = onDeny,
            )
        }
    }
}

private fun copyTextToClipboard(text: String) {
    runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
}
