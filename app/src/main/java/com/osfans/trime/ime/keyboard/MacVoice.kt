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
 * 上面的🎤點一下開始、再點一下結束；空白鍵按住講、放開結束。錄完送到 Mac 的語音服務（Breeze-ASR-25＋自訂詞），回傳台灣繁體直接打上。
 * Mac 連不上就退回原本的系統語音輸入（fallback）。
 */
object MacVoice {
    /** 互傳沒開＝null，聲音不離開手機 */
    private fun server(): String? = com.osfans.trime.data.prefs.AppPrefs.defaultInstance().advanced.shareHostOrNull()?.let { "http://$it:8791/asr" }

    private const val RATE = 16000

    @Volatile private var recording = false
        set(value) {
            if (field == value) return
            field = value
            main.post { recordingListeners.toList().forEach { it(recording) } }
        }

    /** 12-23 使用者：錄音中上面的麥克風要變色，停了恢復。只在主執行緒增減和通知 */
    private val recordingListeners = mutableListOf<(Boolean) -> Unit>()

    /** 登記並馬上告知目前狀態（鍵盤重畫後顏色才不會錯） */
    fun addRecordingListener(listener: (Boolean) -> Unit) {
        recordingListeners += listener
        listener(recording)
    }

    fun removeRecordingListener(listener: (Boolean) -> Unit) {
        recordingListeners -= listener
    }

    private var recorder: AudioRecord? = null
    private val pcm = ByteArrayOutputStream()
    private val main by lazy { Handler(Looper.getMainLooper()) }

    val isRecording get() = recording
    private var startedAt = 0L

    private var tapMode = false
    private const val DOUBLE_TAP_MS = 800L // 12-11 發生過一次點擊來兩下，第二下馬上把錄音停掉
    private const val MAX_TAP_MS = 120_000L // 點一下的錄法忘了關：2 分鐘自動送出

    /** 12-20 上面的麥克風被點：該不該處理這一下（開始錄後 0.8 秒內的第二下不算） */
    fun acceptTap(ctx: Context): Boolean {
        val ok = !isGhostTap(recording, System.currentTimeMillis() - startedAt)
        if (ok) tapMode = !recording else log(ctx, "tap 太快的第二下，不理")
        return ok
    }

    internal fun isGhostTap(recording: Boolean, sinceStartMs: Long) = recording && sinceStartMs < DOUBLE_TAP_MS

    /** 鍵盤收起來還在錄：停掉不送（字已經沒地方打） */
    fun cancelIfRecording(ctx: Context) {
        if (!recording) return
        releaseRecorder()
        dropWarm()
        log(ctx, "cancel 鍵盤收起，沒送出")
        toast(ctx, "鍵盤收起，錄音取消")
    }

    private fun releaseRecorder() {
        recording = false
        tapMode = false
        recorder?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        recorder = null
    }

    fun toggle(
        ctx: Context,
        commit: (String) -> Unit,
        fallback: () -> Unit,
    ) {
        // 12-16 13～15 點使用者錄音完全沒紀錄（連「太短」都沒有）→ 記下每次按鍵有沒有進來，下次分得出是按鍵沒到還是後面壞
        log(ctx, if (recording) "key 結束，送出" else "key 開始錄（${if (tapMode) "點一下" else "按住"}）")
        if (recording) stopAndSend(ctx, commit, fallback) else start(ctx, commit, fallback)
    }

    private fun toast(ctx: Context, s: String) = main.post { Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show() }

    private fun start(ctx: Context, commit: (String) -> Unit, fallback: () -> Unit) {
        val tapped = tapMode
        tapMode = false
        if (server() == null && localModel(ctx) == null) { // 沒有能辨識的地方，不要白錄
            log(ctx, "互傳關著、也沒有語音模型，用系統語音")
            fallback()
            return
        }
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            toast(ctx, "鍵盤沒有麥克風權限，先用系統語音")
            log(ctx, "fail 沒有麥克風權限")
            fallback()
            return
        }
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec =
            try {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 4)
            } catch (e: Exception) {
                log(ctx, "fail 麥克風開不起來 ${e.message}")
                fallback()
                return
            }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            log(ctx, "fail 麥克風被占用（AudioRecord 沒初始化）")
            fallback()
            return
        }
        synchronized(pcm) { pcm.reset() }
        recorder = rec
        recording = true
        startedAt = System.currentTimeMillis()
        rec.startRecording()
        toast(ctx, if (tapped) "🎤 錄音中，再點一下結束" else "🎤 錄音中，放開送出")
        if (server() == null) warmUp(ctx, rec)
        thread(name = "mac-voice-rec") {
            val buf = ByteArray(min)
            while (recording) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) synchronized(pcm) { pcm.write(buf, 0, n) }
                if (tapped && System.currentTimeMillis() - startedAt > MAX_TAP_MS) {
                    main.post { if (recording && recorder === rec) stopAndSend(ctx, commit, fallback) }
                    break
                }
            }
        }
    }

    /** 12-14 失敗時講清楚是哪一段斷掉，並寫進 macvoice.log */
    private class MacFail(val why: String, cause: Exception) : Exception(cause.message, cause)

    /** 送到 Mac 辨識；鍵盤和浮動語音按鈕共用。失敗丟 MacFail。 */
    private fun askMac(server: String, data: ByteArray): String {
        val t0 = System.currentTimeMillis()
        var stage = "連線"
        try {
            val conn = URL(server).openConnection() as HttpURLConnection
            conn.connectTimeout = 3000
            // 12-16 Mac 卡住時不要等滿 60 秒：正常一句 1～3 秒，給 15 秒＋錄音長度，逾時就換手機辨識
            conn.readTimeout = 15000 + (data.size * 1000L / (RATE * 2)).toInt()
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "audio/wav")
            conn.outputStream.use { it.write(wav(data)) }
            stage = "等辨識"
            val code = conn.responseCode
            if (code != 200) throw RuntimeException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
        } catch (e: Exception) {
            val why = when {
                e is java.net.SocketTimeoutException && stage == "連線" -> "手機連不到 Mac（3 秒沒回應：手機網路、Tailscale 或 Mac 睡著）"
                e is java.net.ConnectException || e is java.net.NoRouteToHostException -> "手機連不到 Mac（${e.javaClass.simpleName}：網路或 Tailscale 斷了）"
                e is java.net.SocketTimeoutException -> "Mac 有收到，但 ${(System.currentTimeMillis() - t0) / 1000} 秒沒辨識完（語音服務卡住）"
                e.message?.startsWith("HTTP") == true -> "Mac 語音服務出錯（${e.message}）"
                else -> "$stage 失敗（${e.javaClass.simpleName}）"
            }
            throw MacFail(why, e)
        }
    }

    private fun stopAndSend(ctx: Context, commit: (String) -> Unit, fallback: () -> Unit) {
        releaseRecorder()
        val data = synchronized(pcm) { pcm.toByteArray() }
        if (data.size < RATE) { // 不到 0.5 秒
            dropWarm()
            toast(ctx, "太短了，沒送出")
            log(ctx, "short ${data.size * 1000L / (RATE * 2)}ms 太短沒送出")
            return
        }
        toast(ctx, "辨識中…")
        thread(name = "mac-voice-send") {
            val t0 = System.currentTimeMillis()
            val server = server()
            if (server == null) {
                val text = try {
                    runLocal(ctx, data)
                } catch (le: Exception) {
                    log(ctx, "local fail ${le.message}")
                    null
                }
                log(ctx, "local ${if (text != null) "ok" else "fail"} ${System.currentTimeMillis() - t0}ms ${text?.length ?: 0}字")
                when {
                    text == null -> {
                        toast(ctx, "手機辨識失敗，改用系統語音")
                        main.post { fallback() }
                    }

                    text.isEmpty() -> toast(ctx, "沒聽到內容")

                    else -> main.post { commit(text) }
                }
                return@thread
            }
            try {
                val text = askMac(server, data)
                log(ctx, "ok ${System.currentTimeMillis() - t0}ms ${text.length}字")
                main.post { if (text.isNotEmpty()) commit(text) else toast(ctx, "沒聽到內容") }
            } catch (e: MacFail) {
                val why = e.why
                log(ctx, "fail ${System.currentTimeMillis() - t0}ms $why ${e.message}")
                if (localModel(ctx) != null) {
                    toast(ctx, "$why，改用手機辨識…")
                    val t1 = System.currentTimeMillis()
                    val text = try {
                        runLocal(ctx, data)
                    } catch (le: Exception) {
                        log(ctx, "local fail ${le.message}")
                        null
                    }
                    if (text != null) {
                        log(ctx, "local ok ${System.currentTimeMillis() - t1}ms ${text.length}字")
                        main.post { if (text.isNotEmpty()) commit(text) else toast(ctx, "沒聽到內容") }
                        return@thread
                    }
                }
                main.post { Toast.makeText(ctx, "$why，改用系統語音", Toast.LENGTH_LONG).show() }
                main.post { fallback() }
            }
        }
    }

    // 12-15 使用者：斷線時（出門、Mac 睡著）改在手機上用同一個 Breeze 辨識。
    // 模型 breeze.bin（1.6GB）用 adb 放進 App，不走 Syncthing；X200 以 App 身分實測 5.9 秒的句子 4.7 秒全對。
    // 放 App 內部資料夾（files/breeze.bin，adb 先推到 /data/local/tmp 再 run-as cp）；外部資料夾是備用位置
    private fun modelFile(ctx: Context, name: String): java.io.File? = listOfNotNull(java.io.File(ctx.filesDir, name), ctx.getExternalFilesDir(null)?.let { java.io.File(it, name) })
        .firstOrNull { it.length() > 100_000_000 }

    private fun breezeModel(ctx: Context) = modelFile(ctx, "breeze.bin")

    /**
     * 12-22 使用者：家人手機改用大顆 Qwen（Qwen3-ASR 1.7B，2.5GB）。X200 Pro 實測 26 句錯 45 字、Breeze 錯 66 字，短句也比較快。
     * 兩個模型檔都在、而且是有 i8mm 的新晶片才用；失敗就改用 Breeze。
     */
    private fun qwenCommand(ctx: Context): List<String>? {
        if (!hasI8mm) return null
        val exe = java.io.File(ctx.applicationInfo.nativeLibraryDir, "libqwencli_i8mm.so").takeIf { it.exists() } ?: return null
        val model = modelFile(ctx, "qwen.gguf") ?: return null
        val mmproj = modelFile(ctx, "qwen-mmproj.gguf") ?: return null
        return listOf(exe.path, model.path, mmproj.path, "6")
    }

    private fun localModel(ctx: Context): Any? = qwenCommand(ctx) ?: breezeModel(ctx)

    /** 開著的辨識程式；qwen＝輸出要再轉台灣繁體和阿拉伯數字 */
    private class Engine(val process: Process, val qwen: Boolean) {
        fun destroy() = process.destroy()
    }

    /** 錯誤訊息導到檔案；Android 8 以前沒有 redirectError，改用 sh 導 */
    private fun launch(command: List<String>, err: java.io.File): Process = if (android.os.Build.VERSION.SDK_INT >= 26) {
        ProcessBuilder(command).redirectError(err).start()
    } else {
        ProcessBuilder(listOf("sh", "-c", "exec \"\$@\" 2>\"\$0\"", err.path) + command).start()
    }

    private fun startEngine(ctx: Context): Engine? = qwenCommand(ctx)?.let {
        Engine(launch(it, java.io.File(ctx.cacheDir, "qwen.err")), true)
    } ?: startWhisper(ctx)?.let { Engine(it, false) }

    // 12-19 GB子 App 借用本機辨識（LocalAsrProvider）：同一時間只跑一個 whisper（breeze 約 1.6GB，兩個一起跑會把記憶體吃光）
    private val localLock = java.util.concurrent.locks.ReentrantLock()

    /** 已經開好、正在載模型、等著收聲音的辨識程式 */
    private val warm = java.util.concurrent.atomic.AtomicReference<Engine?>()

    /**
     * 12-20 載模型約 1.5～2 秒（第一次更久）。一開始錄音就先把辨識程式開起來載模型，講完再把聲音交給它，講完只等辨識。
     * 上一句還在辨識就等它做完再開，不要同時放兩份 1.6GB。
     */
    private fun warmUp(ctx: Context, rec: AudioRecord) {
        thread(name = "voice-warm") {
            try {
                while (recording && recorder === rec && isLocalBusy()) Thread.sleep(100)
                if (!recording || recorder !== rec) return@thread
                val p = startEngine(ctx) ?: return@thread
                warm.getAndSet(p)?.destroy()
                // 開的這一瞬間錄音剛好結束、又沒人來拿：關掉，不要留一份 1.6GB 在背景
                if (recorder !== rec && warm.compareAndSet(p, null)) p.destroy()
            } catch (e: Exception) {
                log(ctx, "warm fail ${e.message}")
            }
        }
    }

    private fun dropWarm() {
        warm.getAndSet(null)?.destroy()
    }

    /** 有 i8mm 指令的新晶片用快的那支（實測編碼快約兩成） */
    private val hasI8mm by lazy {
        try {
            java.io.File("/proc/cpuinfo").useLines { l -> l.any { it.startsWith("Features") && " i8mm" in it } }
        } catch (_: Exception) {
            false
        }
    }

    /** 開辨識程式：聲音從標準輸入給（模型載完才會讀），-ac -1＝照聲音長度自己算（見 tools/whisper-cli-android.sh） */
    private fun startWhisper(ctx: Context): Process? {
        val model = breezeModel(ctx) ?: return null
        val dir = ctx.applicationInfo.nativeLibraryDir
        val exe = listOfNotNull(if (hasI8mm) "libwhispercli_i8mm.so" else null, "libwhispercli.so")
            .map { java.io.File(dir, it) }.firstOrNull { it.exists() } ?: return null
        val command = listOf(
            exe.path, "-m", model.path, "-l", "zh", "-nt", "-np",
            "-t", "6", "-bs", "1", "-bo", "1", "-nf", "-ac", "-1",
            "-of", "voice", "-", // 沒給 -of 時，從標準輸入收聲音會變成不印字
        )
        return launch(command, java.io.File(ctx.cacheDir, "whisper.err"))
    }

    fun hasLocalModel(ctx: Context) = localModel(ctx) != null

    fun isLocalBusy() = localLock.isLocked

    /** 給別的 App 用：pcm 是 16kHz 單聲道 16-bit。回傳 (文字, 錯誤碼)；錯誤碼 no_model／busy／fail。 */
    fun transcribeForApp(ctx: Context, pcm: ByteArray, waitMs: Long = 60_000): Pair<String?, String?> {
        if (localModel(ctx) == null) return null to "no_model"
        if (!localLock.tryLock(waitMs, java.util.concurrent.TimeUnit.MILLISECONDS)) return null to "busy"
        return try {
            val t0 = System.currentTimeMillis()
            val text = runLocalUnlocked(ctx, pcm)
            log(ctx, "app-asr ${if (text != null) "ok" else "fail"} ${System.currentTimeMillis() - t0}ms ${text?.length ?: 0}字")
            if (text == null) null to "fail" else text to null
        } catch (e: Exception) {
            log(ctx, "app-asr fail ${e.message}")
            null to "fail"
        } finally {
            localLock.unlock()
        }
    }

    /** 12-29 浮動語音按鈕：跟鍵盤的麥克風同一套，先 Mac、不通才手機。回傳 (文字, 錯誤碼) */
    fun dictateForApp(ctx: Context, pcm: ByteArray): Pair<String?, String?> {
        val server = server() ?: return transcribeForApp(ctx, pcm)
        return try {
            val t0 = System.currentTimeMillis()
            val text = askMac(server, pcm)
            log(ctx, "float ok ${System.currentTimeMillis() - t0}ms ${text.length}字")
            text to null
        } catch (e: MacFail) {
            log(ctx, "float fail ${e.why} ${e.message}")
            val (text, err) = transcribeForApp(ctx, pcm)
            text to (if (err == "no_model") "mac_fail" else err)
        }
    }

    private fun runLocal(ctx: Context, data: ByteArray): String? {
        localLock.lock()
        try {
            return runLocalUnlocked(ctx, data)
        } finally {
            localLock.unlock()
        }
    }

    private fun runLocalUnlocked(ctx: Context, data: ByteArray): String? {
        warm.getAndSet(null)?.let { p ->
            run(p, data)?.let { return it }
            log(ctx, "warm 沒用上，重開一次")
        }
        startEngine(ctx)?.let { p ->
            run(p, data)?.let { return it }
            if (!p.qwen) return null
        }
        log(ctx, "qwen fail，改用 Breeze")
        return startWhisper(ctx)?.let { run(Engine(it, false), data) }
    }

    /** 失敗回 null，程式一定收掉，不留一份模型在記憶體 */
    private fun run(e: Engine, data: ByteArray): String? = try {
        feed(e.process, data)?.let { VoiceFix.fix(if (e.qwen) VoiceText.fromQwen(it) else it) }
    } catch (_: java.io.IOException) {
        null
    } finally {
        e.destroy()
    }

    private fun feed(p: Process, data: ByteArray): String? {
        // readText 要等程式結束才回來，所以卡住時由另一條執行緒到點收掉
        val limitMs = 45_000L + data.size * 2000L / (RATE * 2)
        val watchdog = java.util.Timer(true).apply {
            schedule(
                object : java.util.TimerTask() {
                    override fun run() = p.destroy()
                },
                limitMs,
            )
        }
        val out = try {
            p.outputStream.use { it.write(wav(data)) }
            p.inputStream.bufferedReader(Charsets.UTF_8).readText()
        } finally {
            watchdog.cancel()
        }
        if (p.waitFor() != 0) return null
        return collapseLoops(out.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("[") }.joinToString("").trim())
    }

    /** 保險：同一段（4 字以上）連續出現 3 次以上就只留一次 */
    internal fun collapseLoops(s: String) = s.replace(Regex("(.{4,60}?)\\1{2,}"), "$1")

    private fun log(ctx: Context, s: String) {
        try {
            val f = java.io.File(ctx.getExternalFilesDir(null), "macvoice.log")
            if (f.length() > 200_000) f.delete()
            f.appendText("${java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())} $s\n")
        } catch (_: Exception) {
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
