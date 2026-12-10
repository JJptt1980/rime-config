/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * 12-11 使用者：手機語音要跟 Mac 一樣準。
 * 按一下🎤開始錄音，再按一下送到 Mac 的語音服務（Breeze-ASR-25＋自訂詞），回傳台灣繁體直接打上。
 * Mac 連不上就退回原本的系統語音輸入（fallback）。
 */
object MacVoice {
    private const val SERVER = "http://192.168.1.119:8791/asr"
    private const val RATE = 16000

    @Volatile private var recording = false
    private var recorder: AudioRecord? = null
    private val pcm = ByteArrayOutputStream()
    private val main = Handler(Looper.getMainLooper())

    val isRecording get() = recording
    private var startedAt = 0L

    /** 12-11 按太短（誤觸）：停掉不送 */
    fun cancel(ctx: Context) {
        recording = false
        recorder?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        recorder = null
        toast(ctx, "按住🎤講話，放開送出")
    }

    fun heldMs() = System.currentTimeMillis() - startedAt

    fun toggle(
        ctx: Context,
        commit: (String) -> Unit,
        fallback: () -> Unit,
    ) {
        try { // 12-11 查「自己停」是誰叫的：寫檔（logcat 讀不到）
            java.io.File(ctx.getExternalFilesDir(null), "macvoice.log").appendText(
                "${System.currentTimeMillis()} toggle recording=$recording\n" + android.util.Log.getStackTraceString(Throwable()).lines().take(14).joinToString("\n") + "\n\n",
            )
        } catch (_: Exception) {
        }
        if (recording) stopAndSend(ctx, commit, fallback) else start(ctx, fallback)
    }

    private fun toast(ctx: Context, s: String) = main.post { Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show() }

    private fun start(ctx: Context, fallback: () -> Unit) {
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            toast(ctx, "同文。改沒有麥克風權限，先用系統語音")
            fallback()
            return
        }
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec =
            try {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 4)
            } catch (e: Exception) {
                fallback()
                return
            }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            fallback()
            return
        }
        synchronized(pcm) { pcm.reset() }
        recorder = rec
        recording = true
        startedAt = System.currentTimeMillis()
        rec.startRecording()
        toast(ctx, "🎤 錄音中，放開送出")
        thread(name = "mac-voice-rec") {
            val buf = ByteArray(min)
            while (recording) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) synchronized(pcm) { pcm.write(buf, 0, n) }
            }
        }
    }

    private fun stopAndSend(ctx: Context, commit: (String) -> Unit, fallback: () -> Unit) {
        recording = false
        recorder?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        recorder = null
        val data = synchronized(pcm) { pcm.toByteArray() }
        if (data.size < RATE) { // 不到 0.5 秒
            toast(ctx, "太短了，沒送出")
            return
        }
        toast(ctx, "辨識中…")
        thread(name = "mac-voice-send") {
            try {
                val conn = URL(SERVER).openConnection() as HttpURLConnection
                conn.connectTimeout = 3000
                conn.readTimeout = 60000
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "audio/wav")
                conn.outputStream.use { it.write(wav(data)) }
                if (conn.responseCode != 200) throw RuntimeException("HTTP ${conn.responseCode}")
                val text = conn.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
                main.post { if (text.isNotEmpty()) commit(text) else toast(ctx, "沒聽到內容") }
            } catch (e: Exception) {
                toast(ctx, "Mac 語音連不上，改用系統語音")
                main.post { fallback() }
            }
        }
    }

    private fun wav(pcmData: ByteArray): ByteArray {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + pcmData.size).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        h.put("data".toByteArray()).putInt(pcmData.size)
        return h.array() + pcmData
    }
}
