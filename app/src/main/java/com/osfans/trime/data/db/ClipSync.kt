/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.db

import android.content.ClipData
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.osfans.trime.data.prefs.AppPrefs
import org.json.JSONArray
import org.json.JSONObject
import splitties.systemservices.clipboardManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * 12-16 手機↔Mac 剪貼簿直傳（取代 vivo 辦公套件那條）。
 * 一般 App 不能在背景讀剪貼簿，輸入法可以，所以由同文送。
 * - 手機複製 → POST 到 Mac clip-sync（8798），失敗排隊（存檔），30 秒後重送
 * - Mac 複製 → 手機長輪詢 GET /clip?since=N 拿到後寫進手機剪貼簿
 * - 防迴圈：從 Mac 拿來寫進手機的那筆，剪貼簿監聽看到時不送回去
 * 通行碼放 App 內部 files/clipsync.token（adb run-as 寫入，不進 git）。
 */
object ClipSync {
    /** 互傳沒開＝null，收送都不做 */
    private fun clipUrl(): String? =
        AppPrefs.defaultInstance().advanced.shareHostOrNull()?.let { "http://$it:8798/clip" }

    fun enabled() = clipUrl() != null

    private const val MAX_QUEUE = 20

    private lateinit var dir: File
    private lateinit var logFile: File
    private val queue = LinkedBlockingDeque<String>()
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var fromMac: String? = null
    @Volatile private var lastPushed: String? = null
    @Volatile private var lastSyncAt = 0L

    @Volatile private var started = false

    private fun token(): String? =
        try {
            File(dir, "clipsync.token").readText().trim().ifEmpty { null }
        } catch (_: Exception) {
            null
        } ?: AppPrefs.defaultInstance().advanced.deviceShareToken.getValue().trim().ifEmpty { null }

    fun start(ctx: Context) {
        if (started || !enabled()) return
        started = true
        dir = ctx.filesDir
        logFile = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "clipsync.log")
        loadQueue()
        thread(name = "clipsync-push", isDaemon = true) { pushLoop() }
        thread(name = "clipsync-poll", isDaemon = true) { pollLoop() }
        log("start queue=${queue.size} token=${token() != null}")
    }

    /** 剪貼簿監聽通過過濾後呼叫 */
    fun onLocalCopy(text: String) {
        if (!started || !enabled()) return
        // 12-22：同一段字 60 秒內只傳一次。vivo 辦公套件也在同步剪貼簿時，Mac 會把同一段字再寫回手機，
        // 原本只擋第一次，之後每 1.2 秒來回一次（一小時近 3000 次），剪貼簿建議也一直跳回來。
        val now = System.currentTimeMillis()
        if ((text == fromMac || text == lastPushed) && now - lastSyncAt < 60_000L) {
            lastSyncAt = now // 還在來回就繼續擋
            return
        }
        lastPushed = text
        lastSyncAt = now
        synchronized(queue) {
            while (queue.size >= MAX_QUEUE) queue.pollFirst()
            queue.offerLast(text)
            saveQueue()
        }
    }

    private fun pushLoop() {
        while (true) {
            val text = queue.pollFirst(1, TimeUnit.HOURS) ?: continue
            if (!enabled()) continue // 中途關掉互傳：排隊的也不送
            val code = post(text)
            if (code == 200) {
                synchronized(queue) { saveQueue() }
                log("push ok ${text.length} 字")
            } else {
                queue.offerFirst(text)
                log("push fail $code，排隊 ${queue.size} 筆，30 秒後重送")
                Thread.sleep(if (code == 403 || code == -2) 300_000L else 30_000L)
            }
        }
    }

    private fun post(text: String): Int {
        val t = token() ?: return -2
        return try {
            val c = URL(clipUrl() ?: return -2).openConnection() as HttpURLConnection
            c.connectTimeout = 5000
            c.readTimeout = 10000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("X-Token", t)
            c.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            c.outputStream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            c.responseCode.also { c.disconnect() }
        } catch (e: Exception) {
            -1
        }
    }

    private fun pollLoop() {
        var since = -1
        var fails = 0
        while (true) {
            val t = token()
            val url = clipUrl()
            if (t == null || url == null) {
                Thread.sleep(if (url == null) 60_000L else 300_000L)
                continue
            }
            try {
                val c = URL("$url?since=$since").openConnection() as HttpURLConnection
                c.connectTimeout = 5000
                c.readTimeout = 35000
                c.setRequestProperty("X-Token", t)
                val code = c.responseCode
                if (code == 200) {
                    val o = JSONObject(c.inputStream.bufferedReader().readText())
                    val newSeq = o.optInt("seq", since)
                    val text = if (o.isNull("text")) null else o.optString("text")
                    if (since >= 0 && !text.isNullOrEmpty()) {
                        fromMac = text
                        lastSyncAt = System.currentTimeMillis()
                        main.post {
                            try {
                                clipboardManager.setPrimaryClip(ClipData.newPlainText("Mac", text))
                            } catch (_: Exception) {
                            }
                        }
                        log("pull ok ${text.length} 字 seq=$newSeq")
                    }
                    since = newSeq
                } else if (code != 204) {
                    log("pull http $code")
                    Thread.sleep(if (code == 403) 300_000L else 15_000L)
                }
                c.disconnect()
                if (fails > 0) log("pull 接回（斷了 $fails 次）")
                fails = 0
            } catch (e: Exception) {
                if (fails++ == 0) log("pull fail ${e.javaClass.simpleName}")
                Thread.sleep(15_000L)
            }
        }
    }

    private fun loadQueue() {
        try {
            val a = JSONArray(File(dir, "clipsync.queue").readText())
            for (i in 0 until a.length()) queue.offerLast(a.getString(i))
        } catch (_: Exception) {
        }
    }

    private fun saveQueue() {
        try {
            File(dir, "clipsync.queue").writeText(JSONArray(queue.toList()).toString())
        } catch (_: Exception) {
        }
    }

    fun note(s: String) = log(s)

    private fun log(s: String) {
        if (!::logFile.isInitialized) return
        try {
            if (logFile.length() > 200_000) logFile.delete()
            logFile.appendText("${java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())} $s\n")
        } catch (_: Exception) {
        }
    }
}
