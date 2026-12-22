/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.db

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.osfans.trime.R
import timber.log.Timber

/**
 * 12-16 實測：鍵盤收起來後系統會把同文整個凍結（執行緒停在 do_freezer_trap），
 * 剪貼簿直傳的輪詢跟著停。開一個最低等級通知的前景服務，讓程序不被凍結。
 */
class ClipSyncService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val ch = "clipsync"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(ch, "剪貼簿同步 Mac", NotificationManager.IMPORTANCE_MIN))
        }
        val n =
            NotificationCompat
                .Builder(this, ch)
                .setSmallIcon(R.drawable.ic_clipboard_24)
                .setContentTitle("剪貼簿同步 Mac")
                .setOngoing(true)
                .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1216, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1216, n)
            }
        } catch (e: Exception) {
            Timber.w(e, "ClipSyncService startForeground failed")
            ClipSync.note("前景服務開不起來 ${e.javaClass.simpleName}")
        }
        return START_STICKY
    }

    companion object {
        @Volatile private var running = false

        /** 在鍵盤畫面出現時呼叫（這時同文有可見視窗，系統允許開前景服務） */
        fun ensure(ctx: Context) {
            if (!ClipSync.enabled()) {
                if (running) ctx.stopService(Intent(ctx, ClipSyncService::class.java))
                running = false
                return
            }
            ClipSync.start(ctx.applicationContext) // 剛在設定裡打開互傳時，這裡才開始
            if (running) return
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, ClipSyncService::class.java))
                running = true
                ClipSync.note("前景服務啟動")
            } catch (e: Exception) {
                ClipSync.note("前景服務開不起來 ${e.javaClass.simpleName}")
            }
        }
    }
}
