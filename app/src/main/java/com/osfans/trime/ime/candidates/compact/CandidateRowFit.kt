// SPDX-FileCopyrightText: 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ime.candidates.compact

/** 候選列一排要露哪些詞：放得下整個詞才露，不留半個字。每一格給 (左, 右)。 */
object CandidateRowFit {
    /** 每一格是不是完整露出來；第一格比整排還寬時照樣露，不然什麼都看不到 */
    fun whole(edges: List<Pair<Int, Int>>, width: Int): List<Boolean> {
        val fit = edges.map { (left, right) -> left >= 0 && right <= width }
        return if (fit.none { it }) edges.indices.map { it == 0 } else fit
    }

    /** 停下來時要再滑多少，才會對齊到最近一個詞的開頭；0 表示已經對齊 */
    fun snap(edges: List<Pair<Int, Int>>): Int {
        val (left, right) = edges.firstOrNull() ?: return 0
        if (left >= 0 || right <= 0) return 0
        return if (-left > right) right else left
    }
}
