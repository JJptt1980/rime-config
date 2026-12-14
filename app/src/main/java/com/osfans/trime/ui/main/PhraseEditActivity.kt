/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.osfans.trime.daemon.RimeDaemon
import com.osfans.trime.daemon.launchOnReady
import com.osfans.trime.core.data.UserDataManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 12-14 使用者：在手機上直接編輯「快速片語」（custom_phrase.txt）和「收藏夾」（收藏夾.txt）。
 * 兩個檔都在同步資料夾 sync/shared，存檔後部署：先同步回 /sdcard/rime（Syncthing 再送回 Mac），再重新載入。
 * 快速片語畫面上一行寫「代碼 文字」，存檔時轉回 Rime 的「文字<Tab>代碼<Tab>100」。
 */
class PhraseEditActivity : Activity() {
    private val scope = MainScope()
    private lateinit var editText: EditText
    private lateinit var hint: TextView
    private var isPhrase = true

    private val sharedDir get() = File(UserDataManager.userDataDir, "sync/shared")
    private val phraseFile get() = File(sharedDir, "custom_phrase.txt")
    private val collectionFile get() = File(sharedDir, "收藏夾.txt")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isPhrase = intent.getStringExtra(EXTRA_KIND) != KIND_COLLECTION
        title = if (isPhrase) "快速片語" else "收藏夾"
        val pad = (16 * resources.displayMetrics.density).toInt()
        hint = TextView(this).apply {
            setPadding(pad, pad, pad, pad / 2)
            text = if (isPhrase) {
                "一行一個：代碼 空格 文字。例：xsj 鹹酥雞\n存檔後會同步到 Mac 和其他手機"
            } else {
                "一行一則。存檔後會同步到 Mac 和其他手機"
            }
        }
        editText = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            gravity = Gravity.TOP
            isSingleLine = false
            setHorizontallyScrolling(false)
            setText("讀取中…")
            isEnabled = false
        }
        val save = Button(this).apply {
            text = "儲存"
            setOnClickListener { save() }
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(hint)
                addView(editText, LinearLayout.LayoutParams(-1, 0, 1f))
                addView(save, LinearLayout.LayoutParams(-1, -2))
            },
        )
        scope.launch {
            // 先同步一次，拿到 Mac 剛改的版本
            runCatching { UserDataManager.sync() }
            val text = withContext(Dispatchers.IO) { load() }
            editText.setText(text)
            editText.isEnabled = true
        }
    }

    private fun load(): String {
        if (isPhrase) {
            if (!phraseFile.exists()) return ""
            return phraseFile.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.mapNotNull {
                val p = it.split('\t')
                if (p.size >= 2) "${p[1]} ${p[0]}" else null
            }.joinToString("\n")
        }
        if (!collectionFile.exists()) return ""
        return collectionFile.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.joinToString("\n")
    }

    private fun save() {
        val lines = editText.text.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }
        scope.launch {
            val bad = withContext(Dispatchers.IO) {
                sharedDir.mkdirs()
                if (isPhrase) {
                    val header = phraseFile.takeIf { it.exists() }?.readLines()?.takeWhile { it.startsWith("#") || it.isBlank() }
                        ?: listOf("# Rime table", "# coding: utf-8", "#@/db_name custom_phrase.txt", "#@/db_type tabledb", "#@/db_version 1", "# ---")
                    val bad = mutableListOf<String>()
                    val body = lines.mapNotNull {
                        val sp = it.indexOfFirst { c -> c == ' ' || c == '\t' }
                        if (sp <= 0) {
                            bad += it
                            null
                        } else {
                            "${it.substring(sp + 1).trim()}\t${it.substring(0, sp)}\t100"
                        }
                    }
                    if (bad.isEmpty()) phraseFile.writeText((header + body).joinToString("\n", postfix = "\n"))
                    bad
                } else {
                    val header = collectionFile.takeIf { it.exists() }?.readLines()?.takeWhile { it.startsWith("#") }.orEmpty()
                    collectionFile.writeText((header + lines).joinToString("\n", postfix = "\n"))
                    emptyList()
                }
            }
            if (bad.isNotEmpty()) {
                Toast.makeText(this@PhraseEditActivity, "這幾行少了空格（代碼 文字）：${bad.take(3).joinToString("、")}", Toast.LENGTH_LONG).show()
                return@launch
            }
            Toast.makeText(this@PhraseEditActivity, "已儲存，重新載入中（約幾秒）", Toast.LENGTH_SHORT).show()
            RimeDaemon.getFirstSessionOrNull()?.launchOnReady { it.deploy() }
            finish()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_KIND = "kind"
        const val KIND_PHRASE = "phrase"
        const val KIND_COLLECTION = "collection"
    }
}
