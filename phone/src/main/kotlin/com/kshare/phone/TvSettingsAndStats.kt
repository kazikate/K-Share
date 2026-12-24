@Composable
internal fun TvStatsScreen(
    store: TransferStatsStore,
    statsEnabled: Boolean,
    onEnableStats: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val days = remember(store.snapshot) { store.last7Days() }
    var selectedDayIndex by remember(days) { mutableIntStateOf(days.lastIndex.coerceAtLeast(0)) }
    var showDaily by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val topBarFocus = remember { FocusRequester() }

    val bucket = if (showDaily) {
        days.getOrNull(selectedDayIndex)?.bucket ?: store.todayBucket()
    } else {
        store.snapshot.overall
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = tvUiTr("Aktarım İstatistikleri", "Transfer Statistics"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = if (showDaily) {
                        tvUiTr("Günlük detay · ${days.getOrNull(selectedDayIndex)?.shortLabel.orEmpty()}", "Daily detail · ${days.getOrNull(selectedDayIndex)?.shortLabel.orEmpty()}")
                    } else {
                        tvUiTr("Tüm zamanların özeti", "All-time summary")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvActionPill(
                    label = tvUiTr("Genel", "All"),
                    containerColor = if (!showDaily) scheme.primary else scheme.surfaceContainerHigh,
                    contentColor = if (!showDaily) scheme.onPrimary else scheme.onSurface,
                    onClick = { showDaily = false },
                    modifier = Modifier.focusRequester(topBarFocus),
                )
                TvActionPill(
                    label = tvUiTr("Günlük", "Daily"),
                    containerColor = if (showDaily) scheme.primary else scheme.surfaceContainerHigh,
                    contentColor = if (showDaily) scheme.onPrimary else scheme.onSurface,
                    onClick = { showDaily = true },
                )
                if (store.snapshot.overall.totalCount > 0) {
                    TvActionPill(
                        label = if (confirmClear) tvUiTr("Emin misin?", "Confirm?") else tvUiTr("Sıfırla", "Reset"),
                        icon = Icons.Filled.Delete,
                        containerColor = if (confirmClear) scheme.error else scheme.errorContainer,
                        contentColor = if (confirmClear) scheme.onError else scheme.onErrorContainer,
                        onClick = {
                            if (!confirmClear) confirmClear = true
                            else {
                                store.clear()
                                confirmClear = false
                            }
                        },
                    )
                }
            }
        }

        if (!statsEnabled) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = scheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = tvUiTr("İstatistik kaydı şu an kapalı.", "Statistics tracking is currently off."),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSecondaryContainer,
                    )
                    TvActionPill(
                        label = tvUiTr("Aç", "Enable"),
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        onClick = onEnableStats,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TvMetricCard(
                title = tvUiTr("Aktarılan Veri", "Data Transferred"),
                value = tvFormatBytes(bucket.totalBytes),
                subtitle = tvUiTr("${bucket.totalCount} aktarım", "${bucket.totalCount} transfers"),
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            TvMetricCard(
                title = tvUiTr("Ortalama Hız", "Average Speed"),
                value = tvFormatSpeed(bucket.avgSpeedBps),
                subtitle = tvUiTr("Maks: ${tvFormatSpeed(bucket.maxSpeedBps)}", "Peak: ${tvFormatSpeed(bucket.maxSpeedBps)}"),
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TvMetricCard(
                title = tvUiTr("Başarı Oranı", "Success Rate"),
                value = if (bucket.totalCount > 0) "%${(bucket.successRate * 100f).toInt()}" else "—",
                subtitle = "${bucket.successCount} ✓ · ${bucket.failedCount} ✕",
                containerColor = scheme.tertiaryContainer,
                contentColor = scheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
        }

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val maxBytes = remember(days) { days.maxOfOrNull { it.bucket.totalBytes }?.coerceAtLeast(1L) ?: 1L }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = tvUiTr("Son 7 Gün (Detay için gün seç)", "Last 7 Days (Select a day for details)"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    days.forEachIndexed { idx, point ->
                        val isSel = showDaily && idx == selectedDayIndex
                        val ratio = if (point.bucket.totalBytes > 0L) {
                            (point.bucket.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.14f, 1f)
                        } else {
                            0.08f
                        }
                        val barColor = when {
                            isSel -> scheme.primary
                            point.bucket.totalBytes > 0L -> lerp(
                                scheme.primaryContainer.copy(alpha = 0.55f),
                                scheme.primary,
                                ratio,
                            )
                            else -> scheme.surfaceContainerHighest
                        }

                        TvFocusableCard(
                            onClick = {
                                selectedDayIndex = idx
                                showDaily = true
                            },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = Color.Transparent,
                            focusedContainerColor = scheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .focusProperties { up = topBarFocus },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.68f)
                                            .fillMaxHeight(ratio)
                                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                                            .background(barColor),
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = point.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) scheme.primary else scheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
