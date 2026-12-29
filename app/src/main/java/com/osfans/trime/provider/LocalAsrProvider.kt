// SPDX-FileCopyrightText: 2015 - 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import com.osfans.trime.ime.keyboard.MacVoice
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 12-19 GB子 App（com.jjptt.chatbubble）借用輸入法的手機本機 Breeze 辨識，模型只放一份。
 * 呼叫：contentResolver.call("content://<applicationId>.localasr", "transcribe", null, Bundle{ "wav" = ParcelFileDescriptor })
 * 回傳：ok、text、ms、error（no_model／busy／fail／bad_input／denied）；"status" 回 model、busy。
 * 權限：com.jjptt.permission.LOCAL_ASR（signature，同一把簽章的 App 才能叫）。call() 不會自動檢查 provider 權限，這裡自己查。
 */
class LocalAsrProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context!!
        val out = Bundle()
        if (ctx.checkCallingPermission(PERM) != PackageManager.PERMISSION_GRANTED) {
            out.putBoolean("ok", false)
            out.putString("error", "denied")
            return out
        }
        when (method) {
            "status" -> {
                out.putBoolean("ok", true)
                out.putBoolean("model", MacVoice.hasLocalModel(ctx))
                out.putBoolean("busy", MacVoice.isLocalBusy())
            }

            // dictate＝跟鍵盤麥克風一樣先 Mac、不通才手機（12-29 浮動語音按鈕）；transcribe＝只用手機
            "transcribe", "dictate" -> {
                val t0 = System.currentTimeMillis()
                extras?.classLoader = ParcelFileDescriptor::class.java.classLoader
                @Suppress("DEPRECATION")
                val pfd = extras?.getParcelable<ParcelFileDescriptor>("wav")
                val raw = pfd?.let { p -> ParcelFileDescriptor.AutoCloseInputStream(p).use { it.readBytes() } }
                val pcm = raw?.let { pcmOf(it) }
                if (pcm == null || pcm.size < 3200) {
                    out.putBoolean("ok", false)
                    out.putString("error", "bad_input")
                    return out
                }
                val (text, err) = if (method == "dictate") MacVoice.dictateForApp(ctx, pcm) else MacVoice.transcribeForApp(ctx, pcm)
                out.putBoolean("ok", err == null)
                text?.let { out.putString("text", it) }
                err?.let { out.putString("error", it) }
                out.putLong("ms", System.currentTimeMillis() - t0)
            }

            else -> {
                out.putBoolean("ok", false)
                out.putString("error", "unknown_method")
            }
        }
        return out
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0

    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    companion object {
        /** 公開的注音、拼音鍵盤用 VOICE_PACK，自己用的雙拼用 LOCAL_ASR；要跟 manifest 一致 */
        val PERM = if (com.osfans.trime.BuildConfig.BUILD_TYPE in setOf("zhuyin", "pinyin")) "com.jjptt.permission.VOICE_PACK" else "com.jjptt.permission.LOCAL_ASR"

        /** 有 WAV 檔頭就找 data 區塊；沒有就當成純 PCM。 */
        fun pcmOf(b: ByteArray): ByteArray {
            if (b.size < 12 || String(b, 0, 4) != "RIFF" || String(b, 8, 4) != "WAVE") return b
            var i = 12
            val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
            while (i + 8 <= b.size) {
                val id = String(b, i, 4)
                val len = bb.getInt(i + 4)
                if (id == "data") return b.copyOfRange(i + 8, minOf(b.size, i + 8 + len.coerceAtLeast(0)))
                i += 8 + len + (len and 1)
                if (len < 0) break
            }
            return b.copyOfRange(minOf(44, b.size), b.size)
        }
    }
}
