/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import androidx.core.content.edit
import androidx.core.net.toUri
import com.osfans.trime.BuildConfig
import java.io.File
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * 12-20 使用者：公開版要主打中英文混講的語音。模型 1.6GB 不能放進安裝檔，改成在 App 裡按一下下載。
 * 用系統的下載管理員：離開 App 照樣下載、斷線會續傳、通知列看得到進度。下載完核對 SHA-256 才啟用。
 */
object VoiceModel {
    const val BYTES = 1_656_129_708L
    const val SHA256 = "669eb226a0e23b42465a6d2f60ce1902fbd534e19faab59511730420eb25e90d"

    /** 一個來源失敗，下次就換下一個。內容都要符合上面的 SHA-256，換來源不會換到別的檔案 */
    private val SOURCES = listOf(
        "https://huggingface.co/talkyon/breeze-asr-25-whisper-cpp/resolve/746250942669bcd137b19a30ded3bf6723618d58/ggml-breeze-asr-25-q8_0.bin",
        "https://github.com/JJptt1980/zhuyin-keyboard/releases/download/voice-model/ggml-breeze-asr-25-q8_0.bin",
    )
    private const val PART = "breeze.download"
    private const val KEY_ID = "voice_model_download_id"
    private const val KEY_SOURCE = "voice_model_source"

    sealed class State {
        data object None : State()

        data object Ready : State()

        data object Checking : State()

        data class Loading(val percent: Int, val waiting: Boolean) : State()

        data class Failed(val why: String) : State()
    }

    @Volatile
    private var checking = false

    @Volatile
    private var lastError: String? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("voice_model", Context.MODE_PRIVATE)

    private fun dm(ctx: Context) = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private fun part(ctx: Context) = File(ctx.getExternalFilesDir(null), PART)

    fun state(ctx: Context): State {
        if (checking) return State.Checking
        if (MacVoice.hasLocalModel(ctx)) return State.Ready
        val id = prefs(ctx).getLong(KEY_ID, -1)
        if (id < 0) return lastError?.let { State.Failed(it) } ?: State.None
        dm(ctx).query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (c.moveToFirst()) {
                fun long(k: String) = c.getLong(c.getColumnIndexOrThrow(k))
                return when (long(DownloadManager.COLUMN_STATUS).toInt()) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        finish(ctx)
                        State.Checking
                    }

                    DownloadManager.STATUS_FAILED -> {
                        fail(ctx, "下載失敗，再按一次會換一個來源")
                        State.Failed(lastError.orEmpty())
                    }

                    else -> State.Loading(
                        (long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR).coerceAtLeast(0) * 100 / BYTES).toInt(),
                        long(DownloadManager.COLUMN_STATUS).toInt() != DownloadManager.STATUS_RUNNING,
                    )
                }
            }
        }
        // 使用者從通知列取消了
        prefs(ctx).edit { remove(KEY_ID) }
        return State.None
    }

    /** 開始下載；不能下載時回傳原因 */
    fun start(ctx: Context): String? {
        val dir = ctx.getExternalFilesDir(null) ?: return "找不到可以放檔案的空間"
        part(ctx).delete()
        if (StatFs(dir.path).availableBytes < BYTES + 500_000_000L) return "手機空間不夠，要先空出約 2.2 GB"
        lastError = null
        val url = SOURCES[prefs(ctx).getInt(KEY_SOURCE, 0) % SOURCES.size]
        return try {
            val id = dm(ctx).enqueue(
                DownloadManager.Request(url.toUri())
                    .setTitle("${BuildConfig.APP_LABEL}：中英文語音")
                    .setAllowedOverMetered(false)
                    .setAllowedOverRoaming(false)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                    .setDestinationUri(Uri.fromFile(part(ctx))),
            )
            prefs(ctx).edit { putLong(KEY_ID, id) }
            null
        } catch (e: Exception) {
            "下載沒有開始：${e.message}"
        }
    }

    /** 取消下載，或刪掉已經裝好的模型 */
    fun remove(ctx: Context) {
        val id = prefs(ctx).getLong(KEY_ID, -1)
        if (id >= 0) dm(ctx).remove(id)
        prefs(ctx).edit { remove(KEY_ID) }
        lastError = null
        part(ctx).delete()
        for (name in listOf("breeze.bin", "qwen.gguf", "qwen-mmproj.gguf")) {
            File(ctx.getExternalFilesDir(null), name).delete()
            File(ctx.filesDir, name).delete()
        }
    }

    /** Breeze 辨識時約占 1.6GB 記憶體，只在記憶體大的手機試過 */
    fun lowMemory(ctx: Context): Boolean {
        val mi = ActivityManager.MemoryInfo()
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        return mi.totalMem < 7_000_000_000L // 標 8GB 的手機實際約 7.3～7.8
    }

    private fun fail(ctx: Context, why: String) {
        lastError = why
        val id = prefs(ctx).getLong(KEY_ID, -1)
        if (id >= 0) dm(ctx).remove(id)
        prefs(ctx).edit {
            remove(KEY_ID)
            putInt(KEY_SOURCE, prefs(ctx).getInt(KEY_SOURCE, 0) + 1)
        }
        part(ctx).delete()
    }

    /** 下載完：核對內容、改名啟用。畫面和廣播都會叫，只做一次 */
    fun finish(ctx: Context, done: () -> Unit = {}) {
        val app = ctx.applicationContext
        synchronized(this) {
            if (checking) return done()
            checking = true
        }
        thread(name = "voice-model-check") {
            try {
                val f = part(app)
                if (f.length() == BYTES && sha256(f) == SHA256 && f.renameTo(File(app.getExternalFilesDir(null), "breeze.bin"))) {
                    prefs(app).edit { remove(KEY_ID) } // 不叫下載管理員 remove，它會連檔案一起刪
                } else {
                    fail(app, "檔案不完整，再按一次會換一個來源")
                }
            } catch (e: Exception) {
                fail(app, "檔案讀不到：${e.message}")
            } finally {
                checking = false
                done()
            }
        }
    }

    internal fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i ->
            val b = ByteArray(1 shl 20)
            while (true) {
                val n = i.read(b)
                if (n < 0) break
                md.update(b, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** 下載完成時 App 沒開著也會啟用 */
    class DoneReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -2) != prefs(ctx).getLong(KEY_ID, -1)) return
            val r = goAsync()
            thread {
                when (state(ctx)) { // 成功的話 state() 會開始核對
                    State.Checking -> while (checking) Thread.sleep(200)

                    else -> {}
                }
                r.finish()
            }
        }
    }
}
