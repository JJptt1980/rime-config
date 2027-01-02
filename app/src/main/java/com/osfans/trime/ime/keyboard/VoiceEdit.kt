/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import android.content.Context
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import com.osfans.trime.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * 語音打出來的字，他自己改掉哪幾個 → 記「原本幾個字、改成幾個字」，讓語音下次聽對。
 * 只有自己編、有開 voice.learn 的版本才有（預設關，公開版不會有）。密碼欄不看；整句只在記憶體裡比，不寫檔。
 */
object VoiceEdit {
    private const val MAX = 6 // 一次改超過這麼多字＝重寫，不算改字
    private const val LIMIT = 4000

    /** 貼進去那一句前後的字，用來在輸入框裡找回那一段 */
    private class Track(val said: String, val before: String, val after: String) {
        var now = said
    }

    private var track: Track? = null
    private val lock = Any()

    fun on(ctx: Context) = BuildConfig.VOICE_LEARN && !com.osfans.trime.ime.core.DiagLog.inPassword

    /** 要貼語音的字之前叫：記下前後文 */
    fun inserted(ctx: Context, ic: InputConnection?, text: String, commit: () -> Unit) {
        flush(ctx)
        val old = if (on(ctx)) read(ic) else null
        commit()
        if (old == null || text.length < 2) return
        track = Track(text, old.first, old.second)
    }

    /** 輸入框有變就看一眼；正在組字（拼音還沒選）不看 */
    fun changed(ctx: Context, ic: InputConnection?, composing: Boolean) {
        val t = track ?: return
        if (composing) return
        if (!on(ctx)) {
            track = null
            return
        }
        val all = read(ic)?.let { it.first + it.second } ?: return
        val part = middle(all, t.before, t.after)
        if (part == null || !sameLine(t.said, part)) {
            flush(ctx) // 送出後清空、又接著打下一句、或前後文整個換掉：用最後看到的那份比
        } else {
            t.now = part
        }
    }

    /** 收尾：比一次、記下來。收鍵盤、換格子、講下一句都會叫 */
    fun flush(ctx: Context) {
        val t = track ?: return
        track = null
        val d = diff(t.said, t.now)
        if (d.isEmpty() || !BuildConfig.VOICE_LEARN) return
        val app = ctx.applicationContext
        thread(name = "voice-edit") {
            synchronized(lock) {
                val f = File(app.filesDir, "voice-edit.tsv")
                f.appendText(d.joinToString("") { "${it.first}\t${it.second}\n" })
                send(f)
            }
        }
    }

    /** 送到自己的電腦，收到才刪；連不上就留著下次一起送 */
    private fun send(f: File) {
        val host = com.osfans.trime.data.prefs.AppPrefs.defaultInstance().advanced.shareHostOrNull() ?: return
        runCatching {
            val c = URL("http://$host:8791/fix").openConnection() as HttpURLConnection
            c.connectTimeout = 3000
            c.readTimeout = 5000
            c.requestMethod = "POST"
            c.doOutput = true
            c.outputStream.use { it.write(f.readBytes()) }
            if (c.responseCode == 200) f.delete()
        }
    }

    /** (游標前, 游標後)；太長或讀不到就不做 */
    private fun read(ic: InputConnection?): Pair<String, String>? {
        val e = ic?.getExtractedText(ExtractedTextRequest(), 0) ?: return null
        val s = e.text?.toString() ?: return null
        if (s.length > LIMIT || e.startOffset != 0) return null
        val a = e.selectionStart.coerceIn(0, s.length)
        val b = e.selectionEnd.coerceIn(0, s.length)
        return s.substring(0, minOf(a, b)) to s.substring(maxOf(a, b))
    }

    internal fun middle(all: String, before: String, after: String): String? = if (all.length >= before.length + after.length && all.startsWith(before) && all.endsWith(after)) {
        all.substring(before.length, all.length - after.length)
    } else {
        null
    }

    private val token = Regex("[A-Za-z0-9.+]+|\\p{IsHan}")

    /** 還是同一句（一半以上的字還在）。送出後系統不一定通知清空，下一句的字會直接進來 */
    internal fun sameLine(said: String, now: String): Boolean {
        val a = token.findAll(said).map { it.value }.toList()
        val b = token.findAll(now).map { it.value }.toList()
        return a.size <= 300 && b.size <= 400 && common(a, b)[0][0] * 2 >= a.size
    }

    private fun common(a: List<String>, b: List<String>): Array<IntArray> {
        val n = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) n[i][j] = if (a[i] == b[j]) n[i + 1][j + 1] + 1 else maxOf(n[i + 1][j], n[i][j + 1])
        return n
    }

    /** 換掉的那幾個字。規則和 Mac 的點講、電腦的 learn.py 一樣，同一份題目 edit-cases.tsv */
    internal fun diff(said: String, now: String): List<Pair<String, String>> {
        val a = token.findAll(said).map { it.value }.toList()
        val b = token.findAll(now).map { it.value }.toList()
        if (a == b || a.isEmpty() || b.isEmpty() || a.size > 300 || b.size > 400) return emptyList()
        val n = common(a, b)
        if (n[0][0] * 2 < a.size) return emptyList() // 一半以上不一樣＝重講，不是改字
        val out = mutableListOf<Pair<String, String>>()
        var i = 0
        var j = 0
        while (i < a.size || j < b.size) {
            if (i < a.size && j < b.size && a[i] == b[j]) {
                i++
                j++
                continue
            }
            val i0 = i
            val j0 = j
            while ((i < a.size || j < b.size) && !(i < a.size && j < b.size && a[i] == b[j])) {
                if (j >= b.size || (i < a.size && n[i + 1][j] >= n[i][j + 1])) i++ else j++
            }
            if (i == i0 || j == j0 || i - i0 > MAX || j - j0 > MAX) continue // 只多打或只刪掉不算
            var x = a.subList(i0, i)
            var y = b.subList(j0, j)
            if (x.size == 1 && y.size == 1 && x[0].length == 1 && y[0].length == 1) { // 只換一個字時帶前兩個、後一個字，不然看不出是哪個詞
                var l = 0
                while (l < 2 && i0 - l > 0 && j0 - l > 0 && a[i0 - l - 1].length == 1 && a[i0 - l - 1] == b[j0 - l - 1]) l++
                val r = if (i < a.size && a[i].length == 1) 1 else 0
                x = a.subList(i0 - l, i + r)
                y = b.subList(j0 - l, j + r)
            }
            out += join(x) to join(y)
        }
        return out
    }

    /** 英文字和英文字中間才留空格 */
    private fun join(w: List<String>) = w.reduce { s, x -> if (s.last().code < 128 && x[0].code < 128) "$s $x" else s + x }
}
