package com.kshare.wear

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.ShareState
import com.kshare.core.SplashGate
import com.kshare.core.Stage
import com.kshare.core.installKShareSplash
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm: KShareViewModel by viewModels()
    private val splashGate = SplashGate()

    private var ambient by mutableStateOf(false)
    private var ambientTick by mutableIntStateOf(0)
    private var externalText by mutableStateOf<WearTextSource?>(null)

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            ambient = true
            ambientTick++
        }

        override fun onExitAmbient() {
            ambient = false
        }

        override fun onUpdateAmbient() {
            ambientTick++
        }
    }
    private val ambientObserver = AmbientLifecycleObserver(this, ambientCallback)

    override fun onCreate(savedInstanceState: Bundle?) {
        installKShareSplash(splashGate)
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(ambientObserver)
        // GMS Data Layer çağrısı ilk kare animasyonlarıyla yarışmasın
        kotlin.concurrent.thread(isDaemon = true, name = "kshare-version-sync") {
            runCatching { Thread.sleep(2_500L) }
            WearVersionSync.publish(applicationContext)
        }
        handleViewIntent(intent)

        if (Build.VERSION.SDK_INT >= 33 &&
            KSharePermissions.granted(this) &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val scheme = remember { dynamicColorScheme(this@MainActivity) ?: ColorScheme() }
            MaterialTheme(colorScheme = scheme) {
                val state by vm.state.collectAsStateWithLifecycle()
                val deviceName by vm.deviceNameFlow.collectAsStateWithLifecycle()

                val serviceStatus = remember(state.stage, state.incoming, state.transfers, deviceName) {
                    activeServiceStatus(this@MainActivity, state, deviceName)
                }
                var serviceStarted by remember { mutableStateOf(false) }
                LaunchedEffect(serviceStatus) {
                    if (serviceStatus != null) {
                        serviceStarted = true
                        KShareService.start(this@MainActivity, serviceStatus)
                    } else if (serviceStarted) {
                        serviceStarted = false
                        KShareService.stop(this@MainActivity)
                    }
                }

                Box(Modifier.fillMaxSize()) {
                    WearApp(
                        vm = vm,
                        externalText = externalText,
                        onConsumeExternalText = { externalText = null },
                        onReady = splashGate::release,
                    )
                    if (ambient) {
                        AmbientScreen(
                            state = state,
                            deviceName = deviceName,
                            tick = ambientTick,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleViewIntent(intent)
    }

    override fun onDestroy() {
        if (isFinishing) KShareService.stop(this)
        super.onDestroy()
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri: Uri = intent.data ?: return
        val name = resolveDisplayName(uri)
        val mime = intent.type.orEmpty()
        if (mime.startsWith("text/") || isWearTextFile(name)) {
            externalText = WearTextSource(name = name, uri = uri)
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val n = c.getString(idx)
                            if (!n.isNullOrBlank()) return n
                        }
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "note.txt"
    }
}

private fun activeServiceStatus(ctx: Context, state: ShareState, deviceName: String): String? {
    val activeTransfers = state.transfers.filter { !it.finished }
    val hasActiveTransfer = state.stage == Stage.Transferring && activeTransfers.isNotEmpty()
    val isSending = state.transfers.firstOrNull()?.sending == true
    val pctStep = ((state.overall * 100).toInt().coerceIn(0, 100) / 5) * 5

    return when {
        state.incoming != null ->
            ctx.getString(R.string.incoming_title, state.incoming!!.name)
        hasActiveTransfer && isSending ->
            "${ctx.getString(R.string.home_send)} · ${ctx.getString(R.string.percent_format, pctStep)}"
        hasActiveTransfer ->
            ctx.getString(R.string.receiving_progress, pctStep)
        state.stage == Stage.Connecting ||
            (state.stage == Stage.Transferring && state.transfers.isEmpty()) ->
            ctx.getString(R.string.connecting)
        state.stage == Stage.Advertising ->
            ctx.getString(R.string.visible_as, deviceName).replace("\n", " · ")
        state.stage == Stage.Discovering ->
            ctx.getString(R.string.stage_searching)
        else -> null
    }
}

@Composable
private fun AmbientScreen(state: ShareState, deviceName: String, tick: Int) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val dx = ((tick % 5) - 2) * 3
    val dy = (((tick / 5) % 5) - 2) * 3

    val timeText = remember(tick) {
        val pattern = if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }

    val activeTransfers = state.transfers.filter { !it.finished }
    val hasActiveTransfer = state.stage == Stage.Transferring && activeTransfers.isNotEmpty()
    val hasDoneTransfer = state.stage == Stage.Done ||
        (state.transfers.isNotEmpty() && activeTransfers.isEmpty())

    val isSending = state.transfers.firstOrNull()?.sending == true
    val pct = (state.overall * 100).toInt().coerceIn(0, 100)

    val statusText: String? = when {
        state.incoming != null ->
            ctx.getString(R.string.incoming_title, state.incoming!!.name)
        hasActiveTransfer && isSending ->
            "${ctx.getString(R.string.home_send)} · ${ctx.getString(R.string.percent_format, pct)}"
        hasActiveTransfer ->
            ctx.getString(R.string.receiving_progress, pct)
        state.stage == Stage.Connecting ||
            (state.stage == Stage.Transferring && state.transfers.isEmpty()) ->
            ctx.getString(R.string.connecting)
        state.stage == Stage.Advertising ->
            ctx.getString(R.string.visible_as, deviceName).replace("\n", " · ")
        state.stage == Stage.Discovering ->
            ctx.getString(R.string.stage_searching)
        hasDoneTransfer ->
            ctx.getString(R.string.done)
        else -> null
    }

    val dimTime = Color.White.copy(alpha = 0.80f)
    val dimSub = Color.White.copy(alpha = 0.56f)
    val badgeBg = scheme.primaryContainer.copy(alpha = 0.34f)
    val badgeFg = scheme.primary.copy(alpha = 0.88f)

    Box(
        Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .offset(dx.dp, dy.dp)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(PolygonShape(badgePolygon))
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                AppGlyph(36.dp, badgeFg)
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = timeText,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 44.sp,
                    lineHeight = 46.sp,
                    fontWeight = FontWeight.Light,
                ),
                color = dimTime,
                maxLines = 1,
            )

            if (statusText != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = dimSub,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (hasActiveTransfer) {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth(0.58f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(state.overall.coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(badgeFg),
                    )
                }
            }
        }
    }
}
