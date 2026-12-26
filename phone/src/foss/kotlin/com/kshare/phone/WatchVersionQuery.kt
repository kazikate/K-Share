package com.kshare.phone

import android.content.Context

internal suspend fun queryWatchVersion(ctx: Context): WatchQueryResult = WatchQueryResult.Disconnected
