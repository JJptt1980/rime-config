/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import com.osfans.trime.BuildConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * App 內更新（12-22 使用者：隔空更新）。清單格式跟「LINE 保活」的 app-updates/index.json 一樣，安裝檔放在清單旁邊。
 * 自己用的版本和家人版：清單網址放 local.properties 的 update.urls，不進 git。公開的注音鍵盤：讀 GitHub 最新的正式版。
 */
object AppUpdater {
    data class Info(val code: Long, val name: String, val apkUrl: String, val sha: String)

    val enabled get() = BuildConfig.UPDATE_URLS.isNotEmpty()

    /** 來源在家裡的網路，Android 17 起要另外要權限；同時也預設自動檢查 */
    val onLan get() = BuildConfig.UPDATE_URLS.startsWith("http://")

    /** 最近一次安裝的結果，給設定頁顯示；null＝沒事 */
    @Volatile var installMessage: String? = null

    fun myCode(ctx: Context) = PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))

    /** 給人看的版本：公開版寫 1.1.0；自己用的版本名稱一直是 3.3.13，改寫編號才分得出新舊 */
    fun label(name: String, code: Long) = if (onLan) code.toString() else name

    fun myLabel(ctx: Context) = label(ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty(), myCode(ctx))

    /** 清單裡沒有這個 App 回 null */
    internal fun parse(json: String, pkg: String, listUrl: String): Info? {
        val app = Json.parseToJsonElement(json).jsonObject.getValue("apps").jsonArray.map { it.jsonObject }
            .firstOrNull { it.getValue("pkg").jsonPrimitive.content == pkg } ?: return null
        val sha = app.getValue("sha256").jsonPrimitive.content.lowercase()
        require(sha.matches(Regex("[0-9a-f]{64}"))) { "檢查碼格式不對" }
        return Info(app.getValue("versionCode").jsonPrimitive.long, app.getValue("versionName").jsonPrimitive.content, listUrl.substringBeforeLast('/') + "/" + app.getValue("apk").jsonPrimitive.content, sha)
    }

    /** 有新版回 Info，已是最新回 null；所有來源都連不上才丟例外 */
    fun check(ctx: Context): Info? {
        for (url in BuildConfig.UPDATE_URLS.split(',')) {
            val info = try {
                val conn = open(url, if (onLan) 3000 else 10_000)
                try {
                    parse(conn.inputStream.bufferedReader().readText(), ctx.packageName, url)
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                continue
            }
            return info?.takeIf { it.code > myCode(ctx) }
        }
        throw IllegalStateException("更新來源暫時無法使用")
    }

    /** 下載、核對檢查碼，再交給系統安裝。能免按就免按，系統要確認時會自己跳畫面 */
    fun install(ctx: Context, info: Info, onProgress: (Int) -> Unit) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                val md = MessageDigest.getInstance("SHA-256")
                val conn = open(info.apkUrl, 8000)
                try {
                    val total = conn.contentLength
                    session.openWrite("base.apk", 0, -1).use { out ->
                        conn.inputStream.use { input ->
                            val buf = ByteArray(256 * 1024)
                            var done = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                md.update(buf, 0, n)
                                done += n
                                if (total > 0) onProgress((done * 100 / total).toInt())
                            }
                        }
                        session.fsync(out)
                    }
                } finally {
                    conn.disconnect()
                }
                check(md.digest().joinToString("") { "%02x".format(it) } == info.sha) { "檔案不完整，沒有安裝，請再試一次" }
                installMessage = "正在安裝，裝好後畫面會自己關掉，再打開就是新版"
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getBroadcast(ctx, id, Intent(ctx, ResultReceiver::class.java), flags).intentSender)
            }
        } catch (e: Exception) {
            installMessage = null
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private fun open(url: String, connectMs: Int) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = connectMs
        readTimeout = 30_000
        setRequestProperty("Cache-Control", "no-cache")
        if (responseCode != 200) {
            disconnect()
            throw java.io.IOException("HTTP $responseCode")
        }
    }

    class ResultReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    installMessage = "請在跳出的畫面按安裝"
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                        ?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }

                PackageInstaller.STATUS_SUCCESS -> installMessage = null

                PackageInstaller.STATUS_FAILURE_ABORTED -> installMessage = "沒有安裝，點這裡可以再試一次"

                else -> installMessage = "沒裝成功（${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}），點這裡再試"
            }
        }
    }
}
