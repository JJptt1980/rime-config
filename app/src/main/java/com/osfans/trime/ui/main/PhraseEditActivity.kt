/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.osfans.trime.core.data.UserDataManager
import com.osfans.trime.daemon.RimeDaemon
import com.osfans.trime.daemon.launchOnReady
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 12-14 使用者：手機上編輯「快速片語」（custom_phrase.txt）和「收藏夾」（收藏夾.txt）。
 * 清單＋欄位（最新加的在最上面；新的寫在檔案最後）：點一則跳出欄位改（片語分「代碼」「文字」兩格），不直接改原始檔，格式不會跑掉。
 * 每次改完馬上存檔；離開畫面時才部署一次（部署先同步回 /sdcard/rime，Syncthing 再送 Mac）。
 */
class PhraseEditActivity : Activity() {
    private data class Item(var code: String, var text: String, val rest: List<String>? = null) // rest＝原檔權重欄，原本沒有就不加

    private val scope = MainScope()
    private var isPhrase = true
    private val items = mutableListOf<Item>()
    private var header = listOf<String>()
    private var dirty = false
    private lateinit var adapter: BaseAdapter
    private lateinit var empty: TextView

    private val sharedDir get() = File(UserDataManager.userDataDir, "sync/shared")
    private val file get() = File(sharedDir, if (isPhrase) "custom_phrase.txt" else "收藏夾.txt")
    private val dp get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isPhrase = intent.getStringExtra(EXTRA_KIND) != KIND_COLLECTION
        title = if (isPhrase) "快速片語" else "收藏夾"
        val pad = (16 * dp).toInt()
        val hint = TextView(this).apply {
            setPadding(pad, pad, pad, pad / 2)
            text = if (isPhrase) "打代碼，候選字第一個就是這段文字。點一則可以修改或刪除。" else "點一則可以修改或刪除。"
        }
        val add = Button(this).apply {
            text = if (isPhrase) "＋ 新增片語" else "＋ 新增一則"
            setOnClickListener { edit(-1) }
        }
        empty = TextView(this).apply {
            setPadding(pad, pad, pad, pad)
            text = "讀取中…"
        }
        adapter = object : BaseAdapter() {
            override fun getCount() = items.size
            override fun getItem(p: Int) = items[items.size - 1 - p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, convertView: View?, parent: ViewGroup): View {
                val row = (convertView as? LinearLayout) ?: LinearLayout(this@PhraseEditActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(pad, (12 * dp).toInt(), pad, (12 * dp).toInt())
                    addView(
                        TextView(context).apply {
                            minWidth = (72 * dp).toInt()
                            textSize = 15f
                            alpha = 0.6f
                        },
                    )
                    addView(
                        TextView(context).apply {
                            textSize = 17f
                            maxLines = 2
                            ellipsize = TextUtils.TruncateAt.END
                        },
                    )
                }
                val it = items[items.size - 1 - p]
                (row.getChildAt(0) as TextView).apply {
                    visibility = if (isPhrase) View.VISIBLE else View.GONE
                    text = it.code
                }
                (row.getChildAt(1) as TextView).text = it.text
                return row
            }
        }
        val list = ListView(this).apply {
            adapter = this@PhraseEditActivity.adapter
            emptyView = empty
            setOnItemClickListener { _, _, p, _ -> edit(items.size - 1 - p) }
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                fitsSystemWindows = true // 不要被狀態列蓋住
                addView(hint)
                addView(add, LinearLayout.LayoutParams(-1, -2).apply { setMargins(pad, 0, pad, 0) })
                addView(empty, LinearLayout.LayoutParams(-1, -2))
                addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
            },
        )
        scope.launch {
            // 先同步一次，拿到 Mac 剛改的版本
            runCatching { UserDataManager.sync() }
            withContext(Dispatchers.IO) { load() }
            empty.text = "還沒有內容，按上面「新增」"
            adapter.notifyDataSetChanged()
        }
    }

    private fun load() {
        items.clear()
        if (!file.exists()) {
            header = if (isPhrase) DEFAULT_PHRASE_HEADER else listOf(COLLECTION_HEADER)
            return
        }
        val lines = file.readLines()
        header = lines.takeWhile { it.startsWith("#") || (isPhrase && it.isBlank()) }
        lines.drop(header.size).filter { it.isNotBlank() && !it.startsWith("#") }.forEach {
            if (isPhrase) {
                val p = it.split('\t')
                if (p.size >= 2) items += Item(p[1], p[0], p.drop(2))
            } else {
                items += Item("", unescape(it))
            }
        }
    }

    private fun field(label: String, value: String, ascii: Boolean): Pair<View, EditText> {
        val pad = (20 * dp).toInt()
        val edit = EditText(this).apply {
            setText(value)
            inputType = if (ascii) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            }
            if (!ascii) maxLines = 6
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * dp).toInt(), pad, 0)
            addView(
                TextView(context).apply {
                    text = label
                    alpha = 0.7f
                },
            )
            addView(edit)
        }
        return box to edit
    }

    /** p = -1 表示新增 */
    private fun edit(p: Int) {
        val old = items.getOrNull(p)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val codeEdit = if (isPhrase) {
            field("代碼（只能英文字母或數字，例：xsj）", old?.code ?: "", true).also { box.addView(it.first) }.second
        } else {
            null
        }
        val textEdit = field(if (isPhrase) "文字（例：鹹酥雞）" else "內容", old?.text ?: "", false).also { box.addView(it.first) }.second
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (old == null) "新增" else "修改")
            .setView(box)
            .setPositiveButton("儲存", null)
            .setNegativeButton("取消", null)
            .apply {
                if (old != null) {
                    setNeutralButton("刪除") { _, _ ->
                        AlertDialog.Builder(this@PhraseEditActivity)
                            .setMessage("刪除「${old.text.take(20)}」？")
                            .setPositiveButton("刪除") { _, _ ->
                                items.removeAt(p)
                                save()
                            }
                            .setNegativeButton("取消", null)
                            .show()
                    }
                }
            }
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val code = codeEdit?.text?.toString()?.trim()?.lowercase() ?: ""
                val text = textEdit.text.toString().let { if (isPhrase) it.replace(Regex("[\\t\\r\\n]+"), " ").trim() else it.trim() }
                val err = when {
                    isPhrase && !CODE.matches(code) -> "代碼只能用英文字母或數字，不能空白"
                    text.isEmpty() -> if (isPhrase) "文字不能空白" else "內容不能空白"
                    else -> null
                }
                if (err != null) {
                    Toast.makeText(this, err, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (old == null) {
                    items.add(Item(code, text))
                } else {
                    old.apply {
                        this.code = code
                        this.text = text
                    }
                }
                save()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun save() {
        adapter.notifyDataSetChanged()
        dirty = true
        val snapshot = items.map { it.copy() }
        scope.launch(Dispatchers.IO) {
            sharedDir.mkdirs()
            val body = snapshot.map { if (isPhrase) (listOf(it.text, it.code) + (it.rest ?: listOf("1000"))).joinToString("\t") else escape(it.text) }
            file.writeText((header + body).joinToString("\n", postfix = "\n"))
        }
    }

    override fun onPause() {
        super.onPause()
        if (dirty) {
            dirty = false
            Toast.makeText(this, "已儲存，輸入法重新載入中（幾秒）", Toast.LENGTH_SHORT).show()
            RimeDaemon.getFirstSessionOrNull()?.launchOnReady { it.deploy() }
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
        private val CODE = Regex("[a-z0-9]+")
        private const val COLLECTION_HEADER = "# 收藏夾：一行一則，第一行排最上面；換行寫 \\n。Mac 改完存檔，手機同步時會跟著變。"
        private val DEFAULT_PHRASE_HEADER = listOf(
            "# Rime table",
            "# coding: utf-8",
            "#@/db_name\tcustom_phrase.txt",
            "#@/db_type\ttabledb",
            "#@/db_version\t1",
            "# ---",
        )

        // 跟 CollectionHelper.syncWithFile 的寫法一致：\ → \\，換行 → \n
        private fun escape(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n")

        private fun unescape(s: String): String {
            val sb = StringBuilder()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        'n' -> {
                            sb.append('\n')
                            i += 2
                            continue
                        }

                        '\\' -> {
                            sb.append('\\')
                            i += 2
                            continue
                        }
                    }
                }
                sb.append(c)
                i++
            }
            return sb.toString()
        }
    }
}
