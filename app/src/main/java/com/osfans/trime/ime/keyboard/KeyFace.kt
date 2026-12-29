/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import kotlin.math.max
import kotlin.math.min

/**
 * 12-29 使用者：大字母正上方的符號、下方韻母各自一樣大、排在同一條線、都不碰到大字母。
 * 每支手機的字級和鍵寬比例不同，寫死數字總有一支會碰到，所以照字的筆畫邊界算。
 * 鍵盤設定 `key_face_fit: true` 才用；長度單位都是像素，字的邊界以字級 1 為準、相對基準線（上負下正）。
 */
class KeyFace(
    val hintSize: Float,
    val hintBaseline: Float,
    val symbolSize: Float,
    val symbolCenterY: Float,
    val letterBaseline: Float,
    val margin: Float,
    /** 注音、數字頁：大字不排在同一條底線，改成各自以這個高度為中心；null＝用 [letterBaseline] */
    val letterCenterY: Float? = null,
) {
    class Ink(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
    }

    interface Glyphs {
        fun ink(text: String): Ink

        fun advance(text: String): Float

        /** 一般畫法的基準線在字框中心下方多少（字級 1） */
        val centerToBaseline: Float
    }

    /** 一顆字母鍵：鍵面寬、大字母、上方符號、下方小字 */
    class Cell(val width: Float, val letter: String, val symbol: String, val hint: String)

    companion object {
        /** 小字略窄、兩個韻母中間的空格縮小，才能全部同一個字級又看得清楚 */
        const val HINT_SCALE_X = 0.92f
        private const val HINT_SPACE = 0.62f
        private const val HINT_MAX = 0.5f

        /** 太大的符號（@ % &、括號）縮到這個外框，看起來才會一樣大 */
        private const val SYMBOL_BOX = 0.72f
        private const val SYMBOL_MAX = 0.55f
        private const val SYMBOL_MIN = 0.2f

        fun hintParts(hint: String) = hint.trim().split(' ').filter { it.isNotEmpty() }

        fun hintGap(g: Glyphs) = g.advance(" ") * HINT_SPACE * HINT_SCALE_X

        fun hintWidth(g: Glyphs, hint: String): Float {
            val parts = hintParts(hint)
            return parts.sumOf { g.advance(it).toDouble() }.toFloat() * HINT_SCALE_X + (parts.size - 1).coerceAtLeast(0) * hintGap(g)
        }

        fun symbolScale(ink: Ink): Float = min(1f, SYMBOL_BOX / max(max(ink.width, ink.height), 0.01f))

        /** 照看得到的筆畫左右置中，要比照預留寬度置中多移多少；j 會往右、r p 會往左 */
        fun centerShift(advance: Float, inkLeft: Float, inkRight: Float): Float = advance / 2 - (inkLeft + inkRight) / 2

        /** 標點在字框裡有高有低，要連上下一起置中；底線例外，置中會跟減號分不出來 */
        fun isCenteredPunctuation(label: String) = label.length == 1 && !label[0].isLetterOrDigit() && label[0] != '_'

        /** 沒有英文字母的鍵盤（注音、數字頁）：符號在上面一條線，大字在剩下的地方置中 */
        fun fitCentered(g: Glyphs, cells: List<Cell>, height: Float, letterSize: Float, unit: Float): KeyFace? {
            if (cells.isEmpty() || height <= 0 || letterSize <= 0) return null
            val margin = 2.6f * unit
            val gap = 2f * unit
            val tallest = cells.maxOf { g.ink(it.letter).height } * letterSize
            var ratio = SYMBOL_MAX
            while (ratio >= SYMBOL_MIN) {
                val size = letterSize * ratio
                val top = margin + unit + SYMBOL_BOX * size + gap
                if (top + tallest <= height - margin) {
                    return KeyFace(0f, 0f, size, margin + unit + SYMBOL_BOX * size / 2, 0f, margin, (top + height - margin) / 2)
                }
                ratio -= 0.01f
            }
            return null
        }

        /** 符號在大字母正上方，中間要留空 */
        internal fun clear(g: Glyphs, c: Cell, f: KeyFace, letterSize: Float, gap: Float): Boolean {
            if (c.symbol.isBlank()) return true
            val s = g.ink(c.symbol)
            val symbolBottom = f.symbolCenterY + s.height * f.symbolSize * symbolScale(s) / 2
            return f.letterBaseline + g.ink(c.letter).top * letterSize - symbolBottom >= gap
        }

        /** [unit]＝畫面寬 720 時的 1 像素 */
        fun fit(g: Glyphs, cells: List<Cell>, height: Float, letterSize: Float, letterOffsetY: Float, unit: Float): KeyFace? {
            if (cells.isEmpty() || height <= 0 || letterSize <= 0) return null
            val margin = 2.6f * unit
            val gap = 2f * unit
            val hints = cells.map { it.hint }.filter { it.isNotBlank() }
            val hintSize = cells.filter { it.hint.isNotBlank() }
                .minOfOrNull { (it.width - 2 * margin) / hintWidth(g, it.hint) }
                ?.coerceAtMost(HINT_MAX * letterSize) ?: 0f
            val hintBaseline = height - margin - unit - (hints.maxOfOrNull { g.ink(it).bottom } ?: 0f) * hintSize
            val hintTop = hintBaseline + (hints.minOfOrNull { g.ink(it).top } ?: 0f) * hintSize
            // 大字母只在尾巴（q p g y j）會碰到小字時才往上讓
            val descent = cells.maxOf { g.ink(it.letter).bottom } * letterSize
            val letterBaseline = min(height / 2 + g.centerToBaseline * letterSize + letterOffsetY, hintTop - gap - descent)
            var ratio = SYMBOL_MAX
            while (ratio >= SYMBOL_MIN) {
                val size = letterSize * ratio
                val f = KeyFace(hintSize, hintBaseline, size, margin + unit + SYMBOL_BOX * size / 2, letterBaseline, margin)
                if (cells.all { clear(g, it, f, letterSize, gap) }) return f
                ratio -= 0.01f
            }
            return null
        }
    }
}
