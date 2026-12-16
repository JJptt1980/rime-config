/*
 * SPDX-FileCopyrightText: 2015 - 2024 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * 12-16 使用者：「很多時候我沒辦法重現，要裝一個 log 記錄我打字的模式」。
 * 打字診斷紀錄：寫到 外部 files/ime-diag.log（滿 1MB 換到 ime-diag.1.log）。
 * 只記按了哪種鍵、Rime 有沒有處理、組字長度、候選幾個、畫面有沒有收到；不記打出來的內容，密碼欄連按鍵都不記。
 * 寫檔在背景執行緒，不拖慢打字。
 */
object DiagLog {
    private val io = Executors.newSingleThreadExecutor { Thread(it, "ime-diag").apply { isDaemon = true } }
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Volatile private var dir: File? = null

    /** 目前輸入框是不是密碼欄（onStartInputView 設定） */
    @Volatile var inPassword = false

    fun init(ctx: Context) {
        if (dir == null) dir = ctx.getExternalFilesDir(null)
    }

    fun log(msg: String) {
        val d = dir ?: return
        val line = "${fmt.format(Date())} [${Thread.currentThread().name}] $msg\n"
        io.execute {
            runCatching {
                val f = File(d, "ime-diag.log")
                if (f.length() > 1_000_000) {
                    f.renameTo(File(d, "ime-diag.1.log"))
                }
                File(d, "ime-diag.log").appendText(line)
            }
        }
    }

    /** 按鍵：密碼欄只記「密碼欄按鍵」 */
    fun key(what: String) = log(if (inPassword) "key (密碼欄)" else "key $what")
}
