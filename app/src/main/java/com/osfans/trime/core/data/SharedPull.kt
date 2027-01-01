/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.core.data

import android.net.Uri
import android.provider.DocumentsContract
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.util.appContext
import java.io.File

/**
 * 01-01 共用短語、錯字對照同步到手機後，不用按「部署」就生效：鍵盤收起來時只看這兩個小檔，有新的才抄進來。
 * 沒選外部資料夾（給別人用的版本）就什麼都不做。整個資料夾的同步還是 [UserDataManager.sync]；它看到兩邊內容一樣會跳過。
 */
object SharedPull {
    private const val PHRASE = "custom_phrase.txt"
    private const val EVERY_MS = 60_000L
    private val seen = HashMap<String, Pair<Long, Long>>()
    private var last = 0L

    /** 要不要拿外面那份：內容不同、而且外面比較新（手機上剛改、還沒送出去的不蓋掉） */
    internal fun wanted(remote: ByteArray, remoteTime: Long, local: File) = remote.isNotEmpty() && (!local.exists() || local.lastModified() < remoteTime && !local.readBytes().contentEquals(remote))

    /** 在背景叫。回傳 true＝短語有變，要重新載入引擎 */
    @Synchronized
    fun pull(now: Long = System.currentTimeMillis()): Boolean {
        if (!UserDataManager.useExternalSync() || !UserDataManager.hasExternalAccess() || now - last < EVERY_MS) return false
        last = now
        val tree = Uri.parse(AppPrefs.defaultInstance().profile.externalRimeTreeUri.getValue())
        return listOf(PHRASE, "voice_fix.tsv").count { name -> pullOne(tree, name) && name == PHRASE } > 0
    }

    private fun pullOne(tree: Uri, name: String): Boolean = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree) + "/sync/shared/$name")
        val cols = arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_SIZE)
        val stamp = appContext.contentResolver.query(doc, cols, null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else null } ?: return false
        if (seen[name] == stamp) return false
        val bytes = appContext.contentResolver.openInputStream(doc)?.use { it.readBytes() } ?: return false
        if (bytes.size.toLong() != stamp.second) return false // 正在寫，下次再看
        seen[name] = stamp
        val local = File(UserDataManager.userDataDir, "sync/shared/$name")
        if (!wanted(bytes, stamp.first, local)) return false
        local.parentFile?.mkdirs()
        val tmp = File(local.path + ".tmp")
        tmp.writeBytes(bytes)
        tmp.renameTo(local)
    }.getOrDefault(false)
}
