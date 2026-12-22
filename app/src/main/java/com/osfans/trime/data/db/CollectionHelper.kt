/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

object CollectionHelper : CoroutineScope by CoroutineScope(SupervisorJob() + Dispatchers.Default) {
    private lateinit var cltDb: Database
    private lateinit var cltDao: DatabaseDao

    private val mutex = Mutex()

    private var lastBean: DatabaseBean? = null

    fun init(context: Context) {
        cltDb =
            Room
                .databaseBuilder(context, Database::class.java, "collection.db")
                .addMigrations(Database.MIGRATION_3_4)
                .build()
        cltDao = cltDb.databaseDao()
    }

    suspend fun insert(bean: DatabaseBean) = cltDao.insert(bean)

    suspend fun get(id: Int) = cltDao.get(id)

    suspend fun haveUnpinned() = cltDao.haveUnpinned()

    fun allBeans() = cltDao.allBeans()

    suspend fun pin(id: Int) = cltDao.updatePinned(id, true)

    suspend fun unpin(id: Int) = cltDao.updatePinned(id, false)

    suspend fun delete(id: Int) = cltDao.delete(id)

    suspend fun deleteAll(skipPinned: Boolean = true) {
        if (skipPinned) {
            cltDao.deleteAllUnpinned()
        } else {
            cltDao.deleteAll()
        }
    }

    suspend fun updateText(
        id: Int,
        text: String,
    ) {
        lastBean?.let {
            if (id == it.id) lastBean = it.copy(text = text)
        }
        cltDao.updateText(id, text)
    }

    // jj 12-11：收藏夾跟 sync/shared/收藏夾.txt 雙向同步（Mac 編檔、各手機跟著變）
    // 用上次同步的快照判斷誰改了：檔案新增→加進收藏；檔案刪掉→收藏也刪；手機新增→寫回檔案；手機刪掉→檔案也刪
    // 回傳 true 表示檔案有改，需要再推一次到外部資料夾
    suspend fun syncWithFile(file: java.io.File, snapshot: java.io.File): Boolean = mutex.withLock {
        fun enc(t: String) = t.replace("\\", "\\\\").replace("\n", "\\n")
        fun dec(l: String): String {
            val sb = StringBuilder()
            var i = 0
            while (i < l.length) {
                val c = l[i]
                if (c == '\\' && i + 1 < l.length) {
                    when (l[i + 1]) {
                        'n' -> sb.append('\n')

                        '\\' -> sb.append('\\')

                        else -> {
                            sb.append(c)
                            sb.append(l[i + 1])
                        }
                    }
                    i += 2
                } else {
                    sb.append(c)
                    i++
                }
            }
            return sb.toString()
        }
        fun readList(f: java.io.File): List<String>? = if (!f.exists()) {
            null
        } else {
            f.readLines().map { it.trimEnd('\r') }.filter { it.isNotBlank() && !it.startsWith("#") }.map { dec(it) }.distinct()
        }

        val fileList = readList(file)
        val snap = readList(snapshot)?.toSet()
        val dbBeans = cltDao.getAllList()
        val dbList = dbBeans.map { it.text ?: "" }.filter { it.isNotEmpty() }
        val result: List<String> = if (snap == null) {
            // 第一次：兩邊聯集，不刪任何東西
            ((fileList ?: emptyList()) + dbList).distinct()
        } else {
            val f = fileList ?: emptyList()
            val removedInFile = if (fileList == null) emptySet() else snap - f.toSet()
            val removedInDb = snap - dbList.toSet()
            val addedInDb = dbList.filter { it !in snap && it !in f }
            (addedInDb + f + (if (fileList == null) dbList else emptyList()))
                .distinct().filter { it !in removedInFile && it !in removedInDb }
        }
        // 收藏夾整份換成 result（照檔案順序，第一行排最上面；保留置頂）
        if (result != dbList) {
            val pinned = dbBeans.filter { it.pinned }.mapNotNull { it.text }.toSet()
            val now = System.currentTimeMillis()
            cltDb.withTransaction {
                cltDao.deleteAll()
                result.forEachIndexed { i, t ->
                    cltDao.insert(DatabaseBean(text = t, time = now - i * 1000L, pinned = t in pinned))
                }
            }
            Timber.i("collection sync: db %d -> %d", dbList.size, result.size)
        }
        val header = "# 收藏夾：一行一則，第一行排最上面；換行寫 \\n。Mac 改完存檔，手機同步時會跟著變。\n"
        val body = result.joinToString("\n") { enc(it) }
        val newText = header + body + "\n"
        val changed = !file.exists() || file.readText() != newText
        if (changed) {
            file.parentFile?.mkdirs()
            file.writeText(newText)
        }
        snapshot.parentFile?.mkdirs()
        snapshot.writeText(body + "\n")
        changed
    }

    // jj：照順序匯入（第一行排最上面）；已經有的先刪掉再加，順序才會對
    fun importOrdered(lines: List<String>) {
        launch {
            mutex.withLock {
                val now = System.currentTimeMillis()
                lines.forEachIndexed { i, text ->
                    cltDao.find(text)?.let { cltDao.delete(it.id) }
                    cltDao.insert(DatabaseBean(text = text, time = now - i * 1000L))
                }
            }
        }
    }

    fun addNewBean(text: String) {
        launch {
            mutex.withLock {
                val bean = DatabaseBean(text = text)
                if (bean.text.isNullOrBlank()) return@withLock
                try {
                    cltDao.find(text)?.let {
                        lastBean = it.copy(time = bean.time)
                        cltDao.updateTime(it.id, bean.time)
                        return@withLock
                    }
                    val insertedBean = cltDb.withTransaction {
                        val rowId = cltDao.insert(bean)
                        cltDao.get(rowId) ?: bean
                    }
                    lastBean = insertedBean
                } catch (e: Exception) {
                    Timber.w("Failed to update collection database: $e")
                    lastBean = bean
                }
            }
        }
    }
}
