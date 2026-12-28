/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.osfans.trime.BuildConfig

/**
 * 12-18 使用者：說明要放進手機 App，不然會忘記。
 * 內容跟 Mac「片語收藏」的使用說明（rime-config/mac/phrase-app/Help.swift）對應，改按法時兩邊一起改。
 */
class HelpActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "使用說明"
        val dp = resources.displayMetrics.density
        val pad = (16 * dp).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad * 2)
        }
        fun line(s: String, size: Float, top: Int, dim: Boolean = false, bold: Boolean = false) = box.addView(
            TextView(this).apply {
                text = s
                textSize = size
                if (dim) alpha = 0.65f
                if (bold) typeface = Typeface.DEFAULT_BOLD
                setLineSpacing(0f, 1.15f)
            },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = (top * dp).toInt() },
        )
        line("使用說明", 26f, 0, bold = true) // 這個 App 的主題沒有標題列，自己放
        (if (BuildConfig.ZHUYIN) ZHUYIN_SECTIONS else SECTIONS).forEach { s ->
            line(s.title, 20f, 32, bold = true)
            s.rows.forEach { (what, how) ->
                line(what, 14f, 14, dim = true)
                line(how, 17f, 2)
            }
            if (s.note.isNotEmpty()) line(s.note, 14f, 14, dim = true)
        }
        setContentView(
            ScrollView(this).apply {
                fitsSystemWindows = true // 不要被狀態列蓋住
                addView(box)
            },
        )
    }

    private class Section(val title: String, val rows: List<Pair<String, String>>, val note: String = "")

    companion object {
        private val SECTIONS = listOf(
            Section(
                "加入片語",
                listOf(
                    "快速片語（打代碼就出來）" to "同文改首頁 → 快速片語 → 新增片語，填代碼和文字",
                    "收藏夾（常用的句子）" to "同文改首頁 → 收藏夾 → 新增一則",
                    "在 Mac 上圈選加入" to "圈選文字，按 Control ＋ Command ＋ P",
                ),
                "Mac 和手機會互相同步，不會馬上到，要等一下。",
            ),
            Section(
                "刪除輸入法記住的詞",
                listOf(
                    "手機" to "長按候選字，不要拖動，放開後點「忘記該詞」",
                    "Mac" to "打出那個詞，按右方向鍵選到它，先不要送出，按 Shift ＋ 退格鍵",
                ),
                "手機和 Mac 要各刪一次；只刪一邊，同步後可能又出現。輸入法自己學會的詞會消失；內建詞庫本來就有的詞不會消失，只會往後排。",
            ),
            Section(
                "刪除自己加的片語",
                listOf("快速片語、收藏夾" to "同文改首頁 → 快速片語或收藏夾 → 點那一則 → 刪除"),
                "在手機刪，Mac 同步後會跟著刪。「忘記該詞」刪不掉快速片語。",
            ),
            Section(
                "鍵盤用法",
                listOf(
                    "用講的" to "上面的麥克風：點一下開始，再點一下結束。空白鍵：按住講，放開結束",
                    "調候選字順序" to "長按候選字，拖到想要的位置；放開後等十幾秒再打字",
                    "數字和符號" to "長按字母，或在字母上往上滑，打出右上角的小字",
                    "半形逗號、句號" to "長按逗號或句號",
                    "移動游標" to "在空白鍵上往左或往右滑",
                    "切換中英" to "按「中／英」鍵",
                    "剪貼簿、常用語" to "沒在打字時，點鍵盤最上面那排的圖示",
                    "打開同文改的設定" to "長按最上面那排的剪貼簿圖示",
                ),
            ),
        )

        private val ZHUYIN_SECTIONS = listOf(
            Section(
                "打字",
                listOf(
                    *if (BuildConfig.PINYIN) {
                        arrayOf(
                            "打拼音" to "整句連著打，不用打聲調，例如 jintiantianqihenhao；ü 用 v，例如 lvse",
                            "分不清 zh 和 z、en 和 eng" to "照你習慣的打，zongguo 也會出「中國」",
                            "只打第一個字母" to "常用詞可以，例如 tw",
                            "送出第一個字" to "按空白鍵；也可以直接點上面的候選字",
                            "想要英文" to "打完按 Enter，就是剛打的字母",
                        )
                    } else {
                        arrayOf(
                            "打注音" to "照唸的順序按注音，再按聲調；一聲按空白鍵",
                            "送出第一個字" to "再按一次空白鍵；也可以直接點上面的候選字",
                        )
                    },
                    "數字" to "最上面那排",
                    "符號" to "長按按鍵，打出右上角的小字；更多符號按「!?#」",
                    "切換中英" to "按「中／英」鍵",
                    "繁體、簡體" to "沒在打字時，點最上面那排的「繁」",
                    "移動游標" to "在空白鍵上往左或往右滑",
                ),
            ),
            Section(
                "用講的",
                listOf(
                    "上面的麥克風" to "點一下，打開手機內建的語音輸入（例如 Google），講完按返回就回到鍵盤",
                    "空白鍵" to "長按也可以",
                    "中英文一起講" to "${BuildConfig.APP_LABEL}首頁 → 中英文語音，下載後麥克風改成點一下開始、再點一下結束；空白鍵按住講、放開結束",
                ),
            ),
            Section(
                "常用語和剪貼簿",
                listOf(
                    "加常用語" to "${BuildConfig.APP_LABEL}首頁 → 收藏夾 → 新增一則",
                    "拿出來用" to "沒在打字時，點最上面那排的圖示",
                    "忘記記錯的詞" to "長按候選字，不要拖動，放開後點「忘記該詞」",
                ),
                "這些都只存在這支手機裡。",
            ),
        )
    }
}
