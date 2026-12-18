@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kshare.core.WifiHelper

private const val REPO_URL = "https://github.com/kazikate/K-Share"
private const val PROFILE_URL = "https://github.com/kazikate"
private const val ISSUES_URL = "https://github.com/kazikate/K-Share/issues"
private const val LICENSE_URL = "https://github.com/kazikate/K-Share/blob/main/LICENSE"

private enum class InfoDialog { Privacy, Licenses }

/** Ayarlar ve hakkında ekranı. Ana ekranın üstüne tam ekran açılır. */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    deviceName: String,
    permissionsGranted: Boolean,
    onEditName: () -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var dialog by remember { mutableStateOf<InfoDialog?>(null) }

    val pkg = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        } catch (_: Exception) {
            null
        }
    }
    val versionName = pkg?.versionName ?: "?"
    val versionCode = pkg?.longVersionCode ?: 0L

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = pad.calculateTopPadding() + 4.dp,
                bottom = pad.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // ---------- Appearance ----------
            item { SectionTitle(stringResource(R.string.settings_section_appearance)) }
            item {
                Group {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(8.dp))
                        val labels = listOf(
                            stringResource(R.string.theme_system),
                            stringResource(R.string.theme_light),
                            stringResource(R.string.theme_dark),
                        )
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            labels.forEachIndexed { index, label ->
                                SegmentedButton(
                                    selected = settings.themeMode == index,
                                    onClick = { settings.updateThemeMode(index) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                                ) { Text(label) }
                            }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= 31) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SwitchRow(
                            title = stringResource(R.string.settings_dynamic_color),
                            summary = stringResource(R.string.settings_dynamic_color_summary),
                            checked = settings.dynamicColor,
                            onChange = settings::updateDynamicColor,
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchRow(
                        title = stringResource(R.string.settings_amoled_black),
                        summary = stringResource(R.string.settings_amoled_black_summary),
                        checked = settings.amoledBlack,
                        onChange = settings::updateAmoledBlack,
                    )
                }
            }

            // ---------- Transfer ----------
            item { SectionTitle(stringResource(R.string.settings_section_transfer)) }
            item {
                Group {
                    SettingRow(stringResource(R.string.settings_device_name), deviceName, onClick = onEditName)
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchRow(
                        title = stringResource(R.string.settings_auto_accept),
                        summary = stringResource(R.string.settings_auto_accept_summary),
                        checked = settings.autoAccept,
                        onChange = settings::updateAutoAccept,
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchRow(
                        title = stringResource(R.string.settings_keep_screen_on),
                        summary = stringResource(R.string.settings_keep_screen_on_summary),
                        checked = settings.keepScreenOn,
                        onChange = settings::updateKeepScreenOn,
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        title = stringResource(R.string.settings_wifi),
                        summary = stringResource(R.string.settings_wifi_summary),
                        onClick = { WifiHelper.openSettings(ctx) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        title = stringResource(R.string.settings_permissions),
                        summary = stringResource(
                            if (permissionsGranted) R.string.settings_permissions_granted
                            else R.string.settings_permissions_missing,
                        ),
                        onClick = { openAppDetails(ctx) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        title = stringResource(R.string.settings_save_location),
                        summary = stringResource(R.string.settings_save_location_summary),
                    )
                }
            }

            // ---------- About ----------
            item { SectionTitle(stringResource(R.string.settings_section_about)) }
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(scheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { LogoGlyph(52.dp, scheme.onPrimary) }
                    Spacer(Modifier.height(12.dp))
                    Text("K-Share", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        stringResource(R.string.about_version, versionName, versionCode),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.about_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
            item {
                Group {
                    SettingRow(
                        stringResource(R.string.about_developer),
                        "kazikate",
                        onClick = { openUrl(ctx, PROFILE_URL) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        stringResource(R.string.about_source_code),
                        stringResource(R.string.about_view_github),
                        onClick = { openUrl(ctx, REPO_URL) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        stringResource(R.string.about_issues),
                        "GitHub Issues",
                        onClick = { openUrl(ctx, ISSUES_URL) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        stringResource(R.string.about_privacy),
                        stringResource(R.string.about_privacy_summary),
                        onClick = { dialog = InfoDialog.Privacy },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        stringResource(R.string.about_open_source_licenses),
                        onClick = { dialog = InfoDialog.Licenses },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        stringResource(R.string.about_license),
                        stringResource(R.string.about_license_value),
                        onClick = { openUrl(ctx, LICENSE_URL) },
                    )
                }
            }
            item {
                Text(
                    "© 2026 kazikate",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
            }
        }
    }

    when (dialog) {
        InfoDialog.Privacy -> InfoAlert(
            title = stringResource(R.string.about_privacy),
            text = stringResource(R.string.privacy_dialog_text),
            onDismiss = { dialog = null },
        )
        InfoDialog.Licenses -> InfoAlert(
            title = stringResource(R.string.about_open_source_licenses),
            text = stringResource(R.string.licenses_dialog_text),
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

@Composable
private fun InfoAlert(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** Yuvarlak köşeli ayar grubu. */
@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingRow(
    title: String,
    summary: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = if (summary != null) {
            { Text(summary) }
        } else {
            null
        },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}

@Composable
private fun SwitchRow(title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(
        title = title,
        summary = summary,
        onClick = { onChange(!checked) },
        trailing = { Switch(checked = checked, onCheckedChange = null) },
    )
}

/** Uygulama simgesi (saattekiyle aynı): iki yay ve ortada nokta. */
@Composable
private fun LogoGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val stroke = w * 0.14f
        val inset = stroke / 2f + w * 0.1f
        val d = w - inset * 2f
        val tl = Offset(inset, inset)
        val sz = Size(d, d)
        drawArc(color, 200f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, 20f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(color, radius = w * 0.09f, center = Offset(w / 2f, size.height / 2f))
    }
}

private fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(ctx, ctx.getString(R.string.error_open_link), Toast.LENGTH_SHORT).show()
    }
}

private fun openAppDetails(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: Exception) {
        Toast.makeText(ctx, ctx.getString(R.string.error_open_settings), Toast.LENGTH_SHORT).show()
    }
}
