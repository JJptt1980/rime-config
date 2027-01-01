// SPDX-FileCopyrightText: 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ime.candidates.compact

import kotlin.math.abs

/**
 * 01-01 使用者：「同音異字的字很多…可不可以一次就出現兩排候選字」。
 * 一頁有 [rows] 排、寬 [width]；詞照順序排，放不下整個詞就換下一排，排滿換下一頁，所以不會露半個字。
 */
class CandidatePages(private val width: Int, private val rows: Int) {
    class Slot(val page: Int, val row: Int, val x: Int)

    private var page = 0
    private var row = 0
    private var x = 0

    val slots = mutableListOf<Slot>()

    val lastPage get() = slots.lastOrNull()?.page ?: 0

    /** 第一頁放了幾個詞；展開的那一片從這個詞接著排 */
    val firstPageCount get() = slots.count { it.page == 0 }

    /** 全部只用到一排：位置照舊，不要跑到上面那排 */
    val singleRow get() = slots.all { it.page == 0 && it.row == 0 }

    /** 比整排還寬的詞自己佔一排 */
    fun add(itemWidth: Int): Slot {
        if (x > 0 && x + itemWidth > width) {
            x = 0
            row++
            if (row == rows) {
                row = 0
                page++
            }
        }
        return Slot(page, row, x).also {
            slots += it
            x += itemWidth
        }
    }

    companion object {
        /** 放手後停在哪一頁：滑超過八分之一頁就翻過去，一次最多翻一頁 */
        fun settle(from: Int, scroll: Int, width: Int): Int {
            val moved = scroll - from * width
            return if (width > 0 && abs(moved) > width / 8) from + (if (moved > 0) 1 else -1) else from
        }
    }
}
