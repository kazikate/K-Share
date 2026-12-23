@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

@Composable
internal fun InstallerPickerSheet(
    current: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = remember {
        listOf(
            AppSettings.INSTALLER_DEFAULT to setTr("Sistemin varsayılan yükleyicisini kullan", "Use system default handler"),
            AppSettings.INSTALLER_SYSTEM to setTr("Android yerleşik PackageInstaller oturumu", "Android built-in PackageInstaller"),
            AppSettings.INSTALLER_KSHARE to setTr("M3 Expressive alt pencere yükleyicisi", "M3 Expressive bottom sheet installer"),
            AppSettings.INSTALLER_ROOT to setTr("su ile sistem penceresini atlayarak kur", "Silent install via Root (su)"),
            AppSettings.INSTALLER_SHIZUKU to setTr("Shizuku ile sistem penceresini atlayarak kur", "Silent install via Shizuku"),
            AppSettings.INSTALLER_DHIZUKU to setTr(
                if (InstallerPrivileges.isDhizukuInstalled(ctx)) "Dhizuku kurulu" else "Dhizuku (kurulu değil)",
                if (InstallerPrivileges.isDhizukuInstalled(ctx)) "Dhizuku installed" else "Dhizuku (not installed)",
            ),
            AppSettings.INSTALLER_INSTALLERX to setTr(
                if (InstallerPrivileges.findInstallerXPackage(ctx) != null) "InstallerX Revived kurulu" else "InstallerX Revived (kurulu değil)",
                if (InstallerPrivileges.findInstallerXPackage(ctx) != null) "InstallerX Revived installed" else "InstallerX Revived (not installed)",
            ),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = setTr("Paket Yükleyici Seç", "Select Package Installer"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(14.dp))
            val listState = rememberLazyListState()
            SheetScrollFadeBox(
                listState = listState,
                fadeColor = scheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    items(options.size) { idx ->
                        val (mode, desc) = options[idx]
                        val shape = when (idx) {
                            0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                            options.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                            else -> RoundedCornerShape(6.dp)
                        }
                        val sel = mode == current
                        Surface(
                            shape = shape,
                            color = if (sel) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                            contentColor = if (sel) scheme.onSecondaryContainer else scheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .clickable { onSelect(mode) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = installerModeLabel(mode),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    )
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (sel) scheme.onSecondaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                    )
                                }
                                if (sel) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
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
internal fun PrivilegeAccessSheet(
    settings: AppSettings,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var rootGranted by remember { mutableStateOf<Boolean?>(null) }
    var shizukuRunning by remember { mutableStateOf(InstallerPrivileges.isShizukuRunning()) }
    var shizukuGranted by remember { mutableStateOf(InstallerPrivileges.isShizukuGranted()) }

    LaunchedEffect(Unit) {
        shizukuRunning = InstallerPrivileges.isShizukuRunning()
        shizukuGranted = InstallerPrivileges.isShizukuGranted()
    }

    DisposableEffect(Unit) {
        val listener = Shizuku.OnRequestPermissionResultListener { code, res ->
            if (code == InstallerPrivileges.SHIZUKU_REQ_CODE) {
                shizukuRunning = InstallerPrivileges.isShizukuRunning()
                shizukuGranted = res == PackageManager.PERMISSION_GRANTED
                if (shizukuGranted) {
                    settings.updateBypassBackend(AppSettings.BYPASS_SHIZUKU)
                }
            }
        }
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
        onDispose { runCatching { Shizuku.removeRequestPermissionResultListener(listener) } }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = setTr("Sistem Penceresini Atla", "Bypass System Dialog"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = setTr(
                    "K-Share Paket Yükleyici'de Kur'a bastığında Android onay penceresini atlamak için Root veya Shizuku yetkisi verebilirsin.",
                    "Grant Root or Shizuku access to install APKs silently from K-Share Package Installer without the system confirmation popup.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            val modes = listOf(
                AppSettings.BYPASS_NONE to setTr("Kapalı", "Off"),
                AppSettings.BYPASS_ROOT to "Root",
                AppSettings.BYPASS_SHIZUKU to "Shizuku",
            )
            ExpressiveThemePicker(
                labels = modes.map { it.second },
                selectedIndex = modes.indexOfFirst { it.first == settings.bypassBackend }.coerceAtLeast(0),
                onSelect = { idx -> settings.updateBypassBackend(modes[idx].first) },
            )

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Root (su)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = when (rootGranted) {
                                true -> setTr("Root yetkisi aktif", "Root access granted")
                                false -> setTr("Root yetkisi alınamadı", "Root access denied")
                                null -> setTr("Yetki istemek için dokun", "Tap to request/test Root")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (rootGranted == true) scheme.primary else scheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val ok = InstallerPrivileges.checkRoot()
                                rootGranted = ok
                                if (ok) {
                                    settings.updateBypassBackend(AppSettings.BYPASS_ROOT)
                                    Toast.makeText(ctx, setTr("Root yetkisi doğrulandı!", "Root granted!"), Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(ctx, setTr("Root yetkisi alınamadı.", "Root access failed."), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        shape = CircleShape,
                    ) {
                        Text(setTr("Yetki Ver", "Grant"))
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Shizuku", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = when {
                                shizukuGranted -> setTr("Shizuku yetkisi aktif", "Shizuku access granted")
                                shizukuRunning -> setTr("Servis çalışıyor · İzin bekleniyor", "Running · Permission needed")
                                InstallerPrivileges.isShizukuInstalled(ctx) -> setTr("Shizuku servisi başlatılmamış", "Shizuku is not running")
                                else -> setTr("Shizuku cihazda kurulu değil", "Shizuku is not installed")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (shizukuGranted) scheme.primary else scheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = {
                            if (shizukuGranted) {
                                settings.updateBypassBackend(AppSettings.BYPASS_SHIZUKU)
                                Toast.makeText(ctx, setTr("Shizuku zaten aktif!", "Shizuku already active!"), Toast.LENGTH_SHORT).show()
                            } else if (!InstallerPrivileges.requestShizukuPermission()) {
                                Toast.makeText(
                                    ctx,
                                    setTr("Önce Shizuku uygulamasından servisi başlat.", "Start Shizuku service first."),
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        shape = CircleShape,
                    ) {
                        Text(if (shizukuGranted) setTr("Aktif", "Active") else setTr("İzin Ver", "Authorize"))
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrustedDevicesSheet(
    devices: List<String>,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val badgeShape = remember { SettingsPolygonShape(settingsBadgePolygon) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = setTr("Güvenilir Cihazlar", "Trusted Devices"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = setTr(
                    "Bu listedeki cihazlardan gelen dosyalar onay istemeden kabul edilir. Yeni cihaz eklemek için gelen istek ekranında \"Bu cihaza güven\" seçeneğini aç.",
                    "Files from devices in this list are accepted automatically. Enable \"Trust this device\" on an incoming transfer to add one.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            if (devices.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(badgeShape)
                                .background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text(
                            text = setTr("Henüz güvenilir cihaz yok", "No trusted devices yet"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = setTr(
                                "Sık aktarım yaptığın cihazları tek dokunuşla buraya ekleyebilirsin.",
                                "Add devices you frequently transfer with for one-tap receiving.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                val listState = rememberLazyListState()
                SheetScrollFadeBox(
                    listState = listState,
                    fadeColor = scheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(devices, key = { it }) { name ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { onRemove(name) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = scheme.error,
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
}
