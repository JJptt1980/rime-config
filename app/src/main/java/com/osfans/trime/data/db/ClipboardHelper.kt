/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.db

import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.annotation.Keep
import androidx.room.Room
import androidx.room.withTransaction
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.PreferenceDelegate
import com.osfans.trime.util.WeakHashSet
import com.osfans.trime.util.matchesAny
import com.osfans.trime.util.removeRegexSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import splitties.systemservices.clipboardManager
import timber.log.Timber

object ClipboardHelper :
    ClipboardManager.OnPrimaryClipChangedListener,
    CoroutineScope by CoroutineScope(SupervisorJob() + Dispatchers.Default) {
    private lateinit var clbDb: Database
    private lateinit var clbDao: DatabaseDao

    fun interface OnClipboardUpdateListener {
        fun onUpdate(bean: DatabaseBean)
    }

    private val mutex = Mutex()

    var itemCount: Int = 0
        private set

    private suspend fun updateItemCount() {
        itemCount = clbDao.itemCount()
    }

    private val onUpdateListeners = WeakHashSet<OnClipboardUpdateListener>()

    fun addOnUpdateListener(listener: OnClipboardUpdateListener) {
        onUpdateListeners.add(listener)
    }

    fun removeOnUpdateListener(listener: OnClipboardUpdateListener) {
        onUpdateListeners.remove(listener)
    }

    private val clipPref = AppPrefs.defaultInstance().clipboard

    private val enabledPref = clipPref.clipboardListening

    @Keep
    private val enabledListener = PreferenceDelegate.OnChangeListener<Boolean> { _, value ->
        if (value) {
            clipboardManager.addPrimaryClipChangedListener(this)
        } else {
            clipboardManager.removePrimaryClipChangedListener(this)
        }
    }

    private val limitPref = clipPref.clipboardLimit

    @Keep
    private val limitListener = PreferenceDelegate.OnChangeListener<Int> { _, _ ->
        launch { removeOutdated() }
    }

    private val compareRules: Set<Regex> by lazy {
        val rules by clipPref.clipboardCompareRules
        rules
            .split('\n')
            .map { Regex(it.trim()) }
            .toSet()
    }

    private val outputRules: Set<Regex> by lazy {
        val rules by clipPref.clipboardOutputRules
        rules
            .split('\n')
            .map { Regex(it) }
            .toSet()
    }

    var lastBean: DatabaseBean? = null

    private fun updateLastBean(bean: DatabaseBean) {
        lastBean = bean
        com.osfans.trime.ime.core.DiagLog.log("clip 通知鍵盤 listeners=${onUpdateListeners.size}")
        onUpdateListeners.forEach { it.onUpdate(bean) }
    }

    fun init(context: Context) {
        clipboardManager.addPrimaryClipChangedListener(this)
        clbDb =
            Room
                .databaseBuilder(context, Database::class.java, "clipboard.db")
                .addMigrations(Database.MIGRATION_3_4)
                .build()
        clbDao = clbDb.databaseDao()
        enabledListener.onChange(enabledPref.key, enabledPref.getValue())
        enabledPref.registerOnChangeListener(enabledListener)
        limitListener.onChange(limitPref.key, limitPref.getValue())
        limitPref.registerOnChangeListener(limitListener)
        launch { updateItemCount() }
        ClipSync.start(context)
    }

    suspend fun get(id: Int) = clbDao.get(id)

    suspend fun haveUnpinned() = clbDao.haveUnpinned()

    fun allBeans() = clbDao.allBeans()

    suspend fun pin(id: Int) = clbDao.updatePinned(id, true)

    suspend fun unpin(id: Int) = clbDao.updatePinned(id, false)

    suspend fun updateText(
        id: Int,
        text: String,
    ) {
        lastBean?.let {
            // 編輯內容不算重新複製，不通知鍵盤（不然剪貼簿建議會又跳出來）
            if (id == it.id) lastBean = it.copy(text = text)
        }
        clbDao.updateText(id, text)
    }

    suspend fun delete(id: Int) {
        clbDao.delete(id)
        updateItemCount()
    }

    suspend fun deleteAll(skipUnpinned: Boolean = true) {
        if (skipUnpinned) {
            clbDao.deleteAllUnpinned()
        } else {
            clbDao.deleteAll()
        }
        updateItemCount()
    }

    private var lastClipTimestamp = -1L
    private var lastClipHash = 0
    private var lastHandledAt = 0L

    /*
     * 此方法设置监听剪贴板变化，如有新的剪贴内容，就启动选定的剪贴板管理器
     *
     * - [compareRules] 比较规则。每次通知剪贴板管理器，都会保存 ClipBoardCompare 处理过的 string。
     * 如果两次处理过的内容不变，则不通知。
     *
     * - [outputRules] 输出规则。如果剪贴板内容与规则匹配，则不通知剪贴板管理器。
     */

    /**
     * 12-19 使用者：「複製後隔兩三秒切到輸入法，出現的是候選字，不是剪貼簿」。
     * 同文在背景被系統暫停／關掉時會漏收剪貼簿變更通知；鍵盤出現時自己再看一次，
     * 剛複製（maxAgeMs 內）而且還沒處理過的，就照一般複製流程處理（會通知剪貼簿建議）。
     */
    fun catchUpRecentClip(maxAgeMs: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val clip = runCatching { clipboardManager.primaryClip }.getOrNull()
        if (clip == null) {
            com.osfans.trime.ime.core.DiagLog.log("clip 補看：讀不到剪貼簿")
            return
        }
        val timestamp = clip.description.timestamp
        val age = System.currentTimeMillis() - timestamp
        if (timestamp == lastClipTimestamp) {
            com.osfans.trime.ime.core.DiagLog.log("clip 補看：${age / 1000} 秒前那筆已處理過")
            return
        }
        if (age < 0 || age > maxAgeMs) {
            com.osfans.trime.ime.core.DiagLog.log("clip 補看：${age / 1000} 秒前複製，超過 ${maxAgeMs / 1000} 秒不顯示")
            return
        }
        com.osfans.trime.ime.core.DiagLog.log("clip 補看：漏收 ${age / 1000} 秒前的複製，補上")
        Timber.i("clipboard catch-up: missed change %d ms ago", age)
        onPrimaryClipChanged()
    }

    override fun onPrimaryClipChanged() {
        val clip = clipboardManager.primaryClip
        if (clip == null) {
            com.osfans.trime.ime.core.DiagLog.log("clip 收到變更但讀不到內容")
            return
        }
        com.osfans.trime.ime.core.DiagLog.log("clip 收到變更")
        if (clip.description.label == com.osfans.trime.ime.draw.DrawBoardWindow.CLIP_LABEL) return // 畫板的圖，不當文字存、不傳 Mac
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val timestamp = clip.description.timestamp
            if (timestamp == lastClipTimestamp) return
            lastClipTimestamp = timestamp
        } else {
            val timestamp = System.currentTimeMillis()
            val hash = clip.hashCode()
            if (timestamp - lastClipTimestamp < 100L && hash == lastClipHash) return
            lastClipTimestamp = timestamp
            lastClipHash = hash
        }
        launch {
            mutex.withLock {
                val bean = DatabaseBean.fromClipData(clip) ?: return@withLock
                if (bean.text.isNullOrBlank()) {
                    com.osfans.trime.ime.core.DiagLog.log("clip 不是文字或空白，不顯示")
                    return@withLock
                }
                if (bean.text.matchesAny(outputRules) ||
                    bean.text.removeRegexSet(compareRules).isEmpty()
                ) {
                    com.osfans.trime.ime.core.DiagLog.log("clip 符合排除規則，不顯示")
                    return@withLock
                }
                // 12-22：同一段字被反覆寫回剪貼簿（Mac／vivo 同步來回）時，60 秒內不當成新複製
                val now = System.currentTimeMillis()
                if (bean.text == lastBean?.text && now - lastHandledAt < 60_000L) {
                    lastHandledAt = now
                    return@withLock
                }
                lastHandledAt = now
                ClipSync.onLocalCopy(bean.text) // 12-16 手機複製 → 同步到 Mac
                try {
                    clbDao.find(bean.text)?.let {
                        updateLastBean(it.copy(time = bean.time))
                        clbDao.updateTime(it.id, bean.time)
                        return@withLock
                    }
                    val insertedBean =
                        clbDb.withTransaction {
                            val rowId = clbDao.insert(bean)
                            removeOutdated()
                            updateItemCount()
                            clbDao.get(rowId) ?: bean
                        }
                    updateLastBean(insertedBean)
                    updateItemCount()
                } catch (exception: Exception) {
                    Timber.w("Failed to update clipboard database: $exception")
                    updateLastBean(bean)
                }
            }
        }
    }

    private suspend fun removeOutdated() {
        val limit = limitPref.getValue()
        val unpinned = clbDao.getAllUnpinned()
        if (unpinned.size > limit) {
            val outdated =
                unpinned
                    .sortedBy { it.id }
                    .getOrNull(unpinned.size - limit)
            clbDao.deletedUnpinnedEarlierThan(outdated?.time ?: System.currentTimeMillis())
        }
    }
}
