@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.kshare.core.FileActions
import com.kshare.core.FileStore
import com.kshare.core.LocalWebServer
import java.util.Locale

private val WebUrlPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

private fun wsTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

@Composable
fun WebShareSheet(
    server: LocalWebServer,
    uris: List<Uri>,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val state by server.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        if (!server.state.value.running) {
            server.start(uris, allowUploads = true, durationSeconds = 600)
        } else {
            server.updateSharedUris(uris)
        }
    }

    LaunchedEffect(uris) {
        if (state.running) server.updateSharedUris(uris)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = wsTr("Tarayıcıdan Paylaş (QR)", "Web Share (QR)"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (state.sharedCount > 0) {
                    wsTr(
                        "${state.sharedCount} dosya paylaşıma açık · Aynı Wi-Fi'daki cihazdan okut",
                        "${state.sharedCount} file(s) ready · Scan from a device on the same Wi-Fi",
                    )
                } else {
                    wsTr(
                        "PC veya başka cihazdan kamerayla okutup telefona dosya at",
                        "Scan from PC or another device to send files to this phone",
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            if (state.running && state.remainingSeconds > 0) {
                Spacer(Modifier.height(8.dp))
                val mins = state.remainingSeconds / 60
                val secs = state.remainingSeconds % 60
                val timeText = String.format(Locale.US, "%02d:%02d", mins, secs)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = CircleShape, color = scheme.primaryContainer) {
                        Text(
                            text = wsTr("Kalan: $timeText", "Left: $timeText"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                    if (state.activeDownload != null) {
                        Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                LoadingIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = scheme.onSecondaryContainer,
                                )
                                Text(
                                    text = state.activeDownload.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else if (state.downloadCount > 0) {
                        Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                            Text(
                                text = wsTr("${state.downloadCount} indirme", "${state.downloadCount} download(s)"),
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = state.pendingRequests.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = wsTr("Erişim İstekleri", "Access Requests"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                    state.pendingRequests.forEach { req ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = scheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = req.clientLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = wsTr(
                                            "${req.ip} · Dosyalara erişmek istiyor",
                                            "${req.ip} · Wants to access files",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onPrimaryContainer.copy(alpha = 0.82f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        server.denyRequest(req.id)
                                    },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = scheme.errorContainer,
                                        contentColor = scheme.onErrorContainer,
                                    ),
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = wsTr("Reddet", "Decline"),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                FilledIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        server.approveRequest(req.id)
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = scheme.primary,
                                        contentColor = scheme.onPrimary,
                                    ),
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = wsTr("Kabul et", "Accept"),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            val url = state.url
            val qrContent = state.qrUrl ?: url
            if (url != null && qrContent != null) {
                val showHttpsDetails = state.httpsEnabled && url.startsWith("https://", ignoreCase = true)
                val fingerprint = state.certFingerprint?.takeIf { it.isNotBlank() }
                val showShaCard = showHttpsDetails && fingerprint != null

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val gap = 10.dp
                    val pairSize = ((maxWidth - gap) / 2f).coerceIn(150.dp, 224.dp)
                    val singleSize = (pairSize + 20.dp).coerceAtMost(216.dp)

                    val qrBoxSize by animateDpAsState(
                        targetValue = if (showShaCard) pairSize else singleSize,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                        label = "qrBoxSize",
                    )
                    val qrCorner by animateDpAsState(
                        targetValue = if (showShaCard) 24.dp else 28.dp,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                        label = "qrCorner",
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(qrCorner),
                            color = Color.White,
                            shadowElevation = 4.dp,
                            modifier = Modifier.size(qrBoxSize),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                StyledQrCode(
                                    content = qrContent,
                                    size = qrBoxSize - 20.dp,
                                    dotColor = Color(0xFF141218),
                                    finderColor = Color(0xFF1E1B26),
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = showShaCard,
                            enter = expandHorizontally(
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 380f),
                                expandFrom = Alignment.Start,
                            ) + fadeIn(tween(200)),
                            exit = shrinkHorizontally(
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                shrinkTowards = Alignment.Start,
                            ) + fadeOut(tween(140)),
                        ) {
                            val fpText = fingerprint.orEmpty()
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .padding(start = gap)
                                    .size(pairSize),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = null,
                                            tint = scheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "SHA-256",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.primary,
                                        )
                                    }

                                    Text(
                                        text = fpText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.5.sp,
                                            lineHeight = 14.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = scheme.onSurface,
                                        maxLines = 6,
                                        overflow = TextOverflow.Ellipsis,
                                    )

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = scheme.primaryContainer,
                                        contentColor = scheme.onPrimaryContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                copyText(ctx, fpText)
                                                Toast.makeText(
                                                    ctx,
                                                    wsTr("Sertifika parmak izi kopyalandı", "Certificate fingerprint copied"),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = wsTr("Parmak izini kopyala", "Copy fingerprint"),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Surface(
                    shape = CircleShape,
                    color = scheme.secondaryContainer,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            copyText(ctx, url)
                            Toast.makeText(ctx, wsTr("Adres kopyalandı", "Address copied"), Toast.LENGTH_SHORT).show()
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (url.startsWith("https://", ignoreCase = true)) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Text(
                            text = url,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                AnimatedVisibility(visible = showHttpsDetails) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = scheme.onErrorContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = wsTr(
                                    "Yerel HTTPS sertifikası bu cihazda üretilir. Devam etmeden önce tarayıcıdaki SHA-256 parmak izini yukarıdaki değerle karşılaştır.",
                                    "Local HTTPS certificate is generated on this device. Compare the browser's SHA-256 fingerprint with the value above before proceeding.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onErrorContainer,
                                textAlign = TextAlign.Start,
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = scheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.error ?: wsTr("Sunucu durduruldu veya süre doldu.", "Server stopped or expired."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val topShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                val midShape = RoundedCornerShape(6.dp)
                val botShape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)

                Surface(
                    shape = topShape,
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(topShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            server.setRequireApproval(!state.requireApproval)
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = wsTr("Erişim onayı iste", "Require approval"),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = if (state.requireApproval) {
                                    wsTr("Kabul etmedikçe dosyalar görünmez", "Files stay hidden until you accept")
                                } else {
                                    wsTr("İstek göndermeden doğrudan erişim açık", "Direct access without approval")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.requireApproval) scheme.primary else scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.requireApproval,
                            onCheckedChange = null,
                            thumbContent = {
                                Icon(
                                    imageVector = if (state.requireApproval) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    }
                }

                Surface(
                    shape = midShape,
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(midShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            server.setAllowUpload(!state.allowUpload)
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = wsTr("Tarayıcıdan yüklemeye izin ver", "Allow browser uploads"),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = wsTr("Download/K-Share klasörüne kaydedilir", "Saved to Download/K-Share"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.allowUpload,
                            onCheckedChange = null,
                            thumbContent = {
                                Icon(
                                    imageVector = if (state.allowUpload) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    }
                }

                Surface(
                    shape = midShape,
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(midShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            server.setPinEnabled(!state.pinEnabled)
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = wsTr("PIN koruması", "PIN protection"),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = if (state.pinEnabled && state.pinCode != null) {
                                    wsTr("4 haneli PIN: ${state.pinCode}", "4-digit PIN: ${state.pinCode}")
                                } else {
                                    wsTr("Ortak Wi-Fi ağları için 4 haneli şifre", "4-digit code for shared Wi-Fi")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.pinEnabled) scheme.primary else scheme.onSurfaceVariant,
                                fontWeight = if (state.pinEnabled) FontWeight.SemiBold else FontWeight.Normal,
                                letterSpacing = if (state.pinEnabled) 1.sp else 0.sp,
                            )
                        }
                        Switch(
                            checked = state.pinEnabled,
                            onCheckedChange = null,
                            thumbContent = {
                                Icon(
                                    imageVector = if (state.pinEnabled) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    }
                }

                Surface(
                    shape = midShape,
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(midShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            server.setOneTime(!state.oneTime)
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = wsTr("Tek seferlik paylaşım", "One-time share"),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = wsTr("İlk indirmeden sonra sunucu otomatik kapanır", "Auto-stop server after first download"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.oneTime,
                            onCheckedChange = null,
                            thumbContent = {
                                Icon(
                                    imageVector = if (state.oneTime) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    }
                }

                Surface(
                    shape = botShape,
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(botShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            server.setHttpsEnabled(!state.httpsEnabled)
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = wsTr("HTTPS şifreleme", "HTTPS encryption"),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = wsTr("Ağ içi trafiği TLS ile şifreler", "Encrypts local Wi-Fi traffic with TLS"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.httpsEnabled,
                            onCheckedChange = null,
                            thumbContent = {
                                Icon(
                                    imageVector = if (state.httpsEnabled) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    }
                }
            }

            if (state.received.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                val receivedListState = rememberLazyListState()
                SheetScrollFadeBox(
                    listState = receivedListState,
                    fadeColor = scheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp),
                ) {
                    LazyColumn(
                        state = receivedListState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(state.received, key = { it.id }) { item ->
                            val textVal = item.text
                            val itemUri = item.uri
                            val urlInText = remember(textVal) { textVal?.let { WebUrlPattern.find(it)?.value } }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        if (textVal != null) {
                                            copyText(ctx, textVal)
                                            Toast.makeText(ctx, wsTr("Panoya kopyalandı", "Copied to clipboard"), Toast.LENGTH_SHORT).show()
                                        } else if (itemUri != null) {
                                            FileActions.openUri(ctx, itemUri, item.name)?.let {
                                                Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(scheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = scheme.onPrimaryContainer,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = textVal ?: item.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = if (textVal != null) 3 else 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (textVal == null) {
                                                Text(
                                                    text = FileStore.sizeText(item.size),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                    if (textVal != null) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AssistChip(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    copyText(ctx, textVal)
                                                    Toast.makeText(ctx, wsTr("Panoya kopyalandı", "Copied to clipboard"), Toast.LENGTH_SHORT).show()
                                                },
                                                label = { Text(wsTr("Kopyala", "Copy")) },
                                            )
                                            if (urlInText != null) {
                                                AssistChip(
                                                    onClick = {
                                                        runCatching {
                                                            ctx.startActivity(
                                                                Intent(Intent.ACTION_VIEW, Uri.parse(urlInText))
                                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                            )
                                                        }
                                                    },
                                                    label = { Text(wsTr("Linki Aç", "Open Link")) },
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

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    server.stop()
                    onDismiss()
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(wsTr("Sunucuyu Durdur", "Stop Server"), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun StyledQrCode(
    content: String,
    size: Dp,
    dotColor: Color,
    finderColor: Color,
    modifier: Modifier = Modifier,
) {
    val matrix = remember(content) { encodeQrMatrix(content) }
    Canvas(modifier = modifier.size(size)) {
        val m = matrix ?: return@Canvas
        val n = m.width
        val cell = this.size.minDimension / n.toFloat()

        fun isFinder(x: Int, y: Int): Boolean =
            (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)

        val dotSize = cell * 0.84f
        val dotOffset = (cell - dotSize) / 2f
        val dotRadius = CornerRadius(cell * 0.36f, cell * 0.36f)

        for (y in 0 until n) {
            for (x in 0 until n) {
                if (isFinder(x, y)) continue
                if (m.get(x, y)) {
                    drawRoundRect(
                        color = dotColor,
                        topLeft = Offset(x * cell + dotOffset, y * cell + dotOffset),
                        size = Size(dotSize, dotSize),
                        cornerRadius = dotRadius,
                    )
                }
            }
        }

        fun drawFinder(fx: Int, fy: Int) {
            val left = fx * cell
            val top = fy * cell
            drawRoundRect(
                color = finderColor,
                topLeft = Offset(left + cell * 0.5f, top + cell * 0.5f),
                size = Size(cell * 6f, cell * 6f),
                cornerRadius = CornerRadius(cell * 1.85f, cell * 1.85f),
                style = Stroke(width = cell),
            )
            drawRoundRect(
                color = dotColor,
                topLeft = Offset(left + cell * 2f, top + cell * 2f),
                size = Size(cell * 3f, cell * 3f),
                cornerRadius = CornerRadius(cell * 1.0f, cell * 1.0f),
            )
        }

        drawFinder(0, 0)
        drawFinder(n - 7, 0)
        drawFinder(0, n - 7)
    }
}

private fun encodeQrMatrix(text: String): BitMatrix? = runCatching {
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 0,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
}.getOrNull()

private fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("K-Share", text))
}
