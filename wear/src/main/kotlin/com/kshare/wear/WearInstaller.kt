package com.kshare.wear

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kshare.core.ApkInstaller
import com.kshare.core.InstallResult
import com.kshare.core.InstallSource
import com.kshare.core.ParsedPackage
import java.util.Locale
import kotlinx.coroutines.launch

private enum class InstallerPhase { Parsing, Confirm, Installing, Installed, Canceled, Error }

private fun localized(tr: String, en: String): String =
    if (Locale.getDefault().language == "tr") tr else en

/**
 * Kaydırmasız, yuvarlak ekrana tam oturan M3 Expressive APK / APKS / XAPK / APKM kurulum ekranı.
 */
@Composable
internal fun WearInstallerScreen(
    source: InstallSource,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var phase by remember(source) { mutableStateOf(InstallerPhase.Parsing) }
    var parsed by remember(source) { mutableStateOf<ParsedPackage?>(null) }
    var progress by remember(source) { mutableStateOf<Float?>(null) }
    var errorText by remember(source) { mutableStateOf<String?>(null) }
    var cancelSession by remember(source) { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(source) {
        phase = InstallerPhase.Parsing
        val res = ApkInstaller.inspect(ctx, source)
        res.onSuccess { pkg ->
            parsed = pkg
            phase = InstallerPhase.Confirm
        }.onFailure { err ->
            errorText = err.message ?: localized("Paket okunamadı", "Could not parse package")
            phase = InstallerPhase.Error
        }
    }

    DisposableEffect(source) {
        onDispose {
            cancelSession?.invoke()
            ApkInstaller.cleanup(parsed)
        }
    }

    BackHandler(enabled = phase != InstallerPhase.Installing) {
        onDismiss()
    }

    fun startInstall() {
        val pkg = parsed ?: return
        if (!ApkInstaller.canInstall(ctx)) {
            ApkInstaller.openInstallPermissionSettings(ctx)
            errorText = localized(
                "Bilinmeyen uygulama kurulum izni gerekli",
                "Allow installing unknown apps first",
            )
            phase = InstallerPhase.Error
            return
        }
        phase = InstallerPhase.Installing
        progress = 0f
        scope.launch {
            cancelSession = ApkInstaller.install(
                ctx = ctx,
                parsed = pkg,
                onProgress = { progress = it },
                onResult = { res ->
                    when (res) {
                        InstallResult.Success -> phase = InstallerPhase.Installed
                        InstallResult.Canceled -> phase = InstallerPhase.Canceled
                        is InstallResult.Error -> {
                            errorText = res.message
                            phase = InstallerPhase.Error
                        }
                    }
                },
            )
        }
    }

    val installing = phase == InstallerPhase.Installing
    val spatial = spring<Float>(dampingRatio = 0.68f, stiffness = 280f)
    val iconCenterFrac by animateFloatAsState(
        targetValue = when (phase) {
            InstallerPhase.Parsing, InstallerPhase.Installing -> 0.50f
            else -> 0.23f
        },
        animationSpec = spatial,
        label = "instIconY",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (installing) 1.24f else 1f,
        animationSpec = spatial,
        label = "instIconScale",
    )
    val smoothProgress by animateFloatAsState(
        targetValue = progress ?: 0f,
        animationSpec = tween(220),
        label = "instProgress",
    )

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(scheme.background),
    ) {
        val hPx = constraints.maxHeight.toFloat()

        // Merkezde / üstte animasyonlu uygulama ikonu + etrafında WavyRing
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(134.dp)
                .graphicsLayer {
                    translationY = iconCenterFrac * hPx - size.height / 2f
                },
            contentAlignment = Alignment.Center,
        ) {
            Pop(
                visible = phase == InstallerPhase.Parsing,
                enter = fadeIn() + scaleIn(initialScale = 0.4f),
                exit = fadeOut() + scaleOut(targetScale = 0.2f),
            ) {
                ExpressiveLoader(Modifier.size(92.dp))
            }

            Pop(
                visible = installing,
                enter = fadeIn(tween(240)) + scaleIn(animationSpec = spatial, initialScale = 0.72f),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.8f),
            ) {
                WavyRing(
                    progress = if (progress != null) smoothProgress else null,
                    color = scheme.primary,
                    trackColor = scheme.onSurface.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Pop(
                visible = phase != InstallerPhase.Parsing,
                enter = fadeIn(tween(240)) + scaleIn(animationSpec = spatial, initialScale = 0.5f),
                exit = fadeOut(tween(160)),
            ) {
                AppIconBadge(
                    parsed = parsed,
                    isError = phase == InstallerPhase.Error || phase == InstallerPhase.Canceled,
                    modifier = Modifier.graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                )
            }
        }

        // Orta metin alanı (ikonun hemen altında; yükleme sırasında gizlenir)
        Pop(
            visible = phase != InstallerPhase.Parsing && !installing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .graphicsLayer { translationY = 0.42f * hPx },
            enter = fadeIn(tween(240, delayMillis = 80)) + slideInVertically(tween(260, delayMillis = 80)) { it / 4 },
            exit = fadeOut(tween(120)),
        ) {
            AnimatedContent(
                targetState = phase,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                label = "instText",
            ) { ph ->
                val pkg = parsed
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (ph) {
                        InstallerPhase.Confirm -> {
                            Text(
                                text = pkg?.appName ?: source.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            val versionLine = buildVersionSummary(pkg)
                            if (versionLine.isNotEmpty()) {
                                Text(
                                    text = versionLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.primary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = if (pkg?.isUpdate == true) {
                                    localized("Güncellemek istiyor musunuz?", "Update this app?")
                                } else {
                                    localized("Yüklemek istiyor musunuz?", "Install this app?")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                        InstallerPhase.Installed -> {
                            Text(
                                text = localized("Uygulama yüklendi", "App installed"),
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                            if (pkg != null) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = pkg.appName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        InstallerPhase.Canceled -> {
                            Text(
                                text = localized("Yükleme iptal edildi", "Installation canceled"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.error,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                            )
                        }
                        InstallerPhase.Error -> {
                            Text(
                                text = errorText ?: localized("Kurulum başarısız oldu", "Installation failed"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.error,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Alt butonlar: Onay (Çarpı / Tik)
        AnimatedVisibility(
            visible = phase == InstallerPhase.Confirm,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
            enter = fadeIn(tween(240, delayMillis = 120)) +
                slideInVertically(tween(280, delayMillis = 120)) { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 2 },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                RoundIconButton(
                    icon = Icons.Filled.Close,
                    desc = stringResource(R.string.action_cancel),
                    container = scheme.errorContainer,
                    content = scheme.onErrorContainer,
                    onClick = onDismiss,
                    size = 52.dp,
                )
                RoundIconButton(
                    icon = Icons.Filled.Check,
                    desc = stringResource(R.string.action_install),
                    container = scheme.primary,
                    content = scheme.onPrimary,
                    onClick = { startInstall() },
                    size = 52.dp,
                )
            }
        }

        // Alt butonlar: Yüklendi (Bitti / Aç)
        AnimatedVisibility(
            visible = phase == InstallerPhase.Installed,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
            enter = fadeIn(tween(240, delayMillis = 120)) +
                slideInVertically(tween(280, delayMillis = 120)) { it / 2 },
            exit = fadeOut(tween(120)),
        ) {
            val pkgName = parsed?.packageName
            val launchable = remember(pkgName) { pkgName != null && ApkInstaller.canLaunch(ctx, pkgName) }
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                RoundIconButton(
                    icon = Icons.Filled.Check,
                    desc = stringResource(R.string.action_done),
                    container = scheme.secondaryContainer,
                    content = scheme.onSecondaryContainer,
                    onClick = onDismiss,
                    size = 52.dp,
                )
                if (launchable && pkgName != null) {
                    RoundIconButton(
                        icon = Icons.Filled.PlayArrow,
                        desc = stringResource(R.string.action_open),
                        container = scheme.primary,
                        content = scheme.onPrimary,
                        onClick = {
                            ApkInstaller.launchApp(ctx, pkgName)
                            onDismiss()
                        },
                        size = 52.dp,
                    )
                }
            }
        }

        // Alt buton: İptal / Hata (M3 Expressive EdgeButton)
        AnimatedVisibility(
            visible = phase == InstallerPhase.Canceled || phase == InstallerPhase.Error,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp),
            enter = fadeIn(tween(240, delayMillis = 120)) +
                slideInVertically(tween(280, delayMillis = 120)) { it / 2 },
            exit = fadeOut(tween(120)),
        ) {
            EdgeButton(onClick = onDismiss) {
                Text(localized("Tamam", "OK"))
            }
        }
    }
}

@Composable
private fun AppIconBadge(
    parsed: ParsedPackage?,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val bmp = parsed?.icon
    if (bmp != null) {
        Box(
            modifier
                .size(58.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = parsed.appName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        Box(
            modifier
                .size(58.dp)
                .clip(PolygonShape(badgePolygon))
                .background(if (isError) scheme.errorContainer else scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(32.dp, if (isError) scheme.onErrorContainer else scheme.onPrimaryContainer)
        }
    }
}

private fun buildVersionSummary(pkg: ParsedPackage?): String {
    if (pkg == null) return ""
    val ver = when {
        pkg.isUpdate && !pkg.installedVersionName.isNullOrBlank() && pkg.versionName.isNotBlank() ->
            "v${pkg.installedVersionName} → v${pkg.versionName}"
        pkg.versionName.isNotBlank() -> "v${pkg.versionName}"
        else -> ""
    }
    val fmt = if (pkg.format != "APK") pkg.format else ""
    return listOf(ver, fmt).filter { it.isNotEmpty() }.joinToString(" · ")
}
