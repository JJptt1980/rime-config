/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import kotlin.math.abs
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
    /** 01-02 使用者「雙拼符號是不是上下拉長了？」：字形不准壓窄；放不下的（iang uang）整個等比例縮；1＝不用縮 */
    fun hintShrink(g: Glyphs, hint: String, width: Float): Float =
        ((width - 3 * margin / MARGIN) / (hintWidth(g, hint) * hintSize)).coerceAtMost(1f)

    /** 小字要往旁邊讓幾像素，才不會碰到大字母的尾巴（p 的 ie 往右、q 的 iu 往左） */
    fun hintShift(g: Glyphs, letter: String, hint: String, letterSize: Float): Float =
        hintShift(g, letter, hint, letterSize, letterBaseline, hintSize, hintBaseline, HINT_GROWN_GAP * margin / MARGIN)

    class Ink(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
    }

    interface Glyphs {
        fun ink(text: String): Ink

        fun advance(text: String): Float

        /** 只算基準線下面那一截（q p g y j 的尾巴）；沒有就是 null */
        fun tail(text: String): Ink? = ink(text).takeIf { it.bottom > TAIL_MIN }

        /** 一般畫法的基準線在字框中心下方多少（字級 1） */
        val centerToBaseline: Float
    }

    /** 圖示的筆畫在 24×24 格子裡從哪裡到哪裡，對齊要看筆畫、不能看格子 */
    class IconInk(val top: Float, val bottom: Float) {
        /** 筆畫上下要剛好落在 [from]～[to] 時，格子的大小和上緣 */
        fun fitBetween(from: Float, to: Float): Pair<Float, Float> {
            val size = (to - from) * GRID / (bottom - top)
            return size to from - top * size / GRID
        }

        /** 大小不變，筆畫中心落在 [center] 時，格子的上緣 */
        fun centerAt(center: Float, size: Float): Float = center - (top + bottom) / 2 * size / GRID

        private companion object {
            const val GRID = 24f
        }
    }

    /** 一顆字母鍵：鍵面寬、大字母、上方符號、下方小字 */
    class Cell(val width: Float, val letter: String, val symbol: String, val hint: String)

    companion object {
        /** 大字母的位置照這個比例算出來的，他已經看順了，改小字時不准跟著動 */
        private const val LETTER_ROOM = 0.86f

        /** 兩個韻母中間的空格縮小 */
        private const val HINT_SPACE = 0.5f
        private const val HINT_MAX = 0.6f

        /** 放不下的最多縮到幾成；放大後離大字母至少留幾像素（畫面寬 720 時） */
        const val HINT_SHRINK_MIN = 0.69f
        private const val HINT_SHIFT_MAX = 6f

        /** 圓的字母會比基準線低一點點，超過這個才算尾巴 */
        const val TAIL_MIN = 0.05f
        private const val HINT_GROWN_GAP = 1.5f
        private const val MARGIN = 2.6f

        /** 大字母照筆畫左右置中，所以尾巴的位置從筆畫中心算起 */
        private fun hintShift(
            g: Glyphs,
            letter: String,
            hint: String,
            letterSize: Float,
            letterBaseline: Float,
            hintSize: Float,
            hintBaseline: Float,
            gap: Float,
        ): Float {
            val tail = g.tail(letter) ?: return 0f
            if (hint.isBlank()) return 0f
            if (hintBaseline + g.ink(hint).top * hintSize - gap >= letterBaseline + tail.bottom * letterSize) return 0f
            val ink = g.ink(letter)
            val middle = (ink.left + ink.right) / 2
            val half = hintWidth(g, hint) * hintSize / 2
            return if ((tail.left + tail.right) / 2 < middle) {
                max(0f, (tail.right - middle) * letterSize + gap + half)
            } else {
                min(0f, (tail.left - middle) * letterSize - gap - half)
            }
        }

        /** 太大的符號（@ % &、括號）縮到這個外框，看起來才會一樣大 */
        private const val SYMBOL_BOX = 0.72f
        private const val SYMBOL_MAX = 0.8f
        private const val SYMBOL_MIN = 0.2f
        private const val SYMBOL_CENTERED_MIN = 0.45f

        private fun ratios(min: Float) = generateSequence(SYMBOL_MAX) { it - 0.01f }.takeWhile { it >= min }

        fun hintParts(hint: String) = hint.trim().split(' ').filter { it.isNotEmpty() }

        fun hintGap(g: Glyphs) = g.advance(" ") * HINT_SPACE

        fun hintWidth(g: Glyphs, hint: String): Float {
            val parts = hintParts(hint)
            return parts.sumOf { g.advance(it).toDouble() }.toFloat() + (parts.size - 1).coerceAtLeast(0) * hintGap(g)
        }

        fun symbolScale(ink: Ink): Float = min(1f, SYMBOL_BOX / max(max(ink.width, ink.height), 0.01f))

        /** 地球跟 @ % & 一樣大（圖示的筆畫會畫滿整個框，Y21 截圖量過） */
        fun globeSize(symbolSize: Float): Float = SYMBOL_BOX * symbolSize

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
            fun at(ratio: Float, center: Float?): KeyFace? {
                val size = letterSize * ratio
                val top = margin + SYMBOL_BOX * size + gap
                val y = center ?: (top + height - margin) / 2
                val fits = y - tallest / 2 >= top && y + tallest / 2 <= height - margin
                return if (fits) KeyFace(0f, 0f, size, margin + SYMBOL_BOX * size / 2, 0f, margin, y) else null
            }
            // 鍵夠高（數字頁）就放正中間，才會跟旁邊沒有符號的 1 2 3 在同一條線；寧可符號小一點
            return ratios(SYMBOL_CENTERED_MIN).firstNotNullOfOrNull { at(it, height / 2) }
                ?: ratios(SYMBOL_MIN).firstNotNullOfOrNull { at(it, null) }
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
            val widest = cells.filter { it.hint.isNotBlank() }.minOfOrNull { (it.width - 3 * unit) / hintWidth(g, it.hint) } ?: 0f
            val deepest = hints.maxOfOrNull { g.ink(it).bottom } ?: 0f
            fun baselineAt(size: Float) = height - margin - deepest * size
            // 大字母只在自己的尾巴（q p g y j）會碰到自己的小字時才往上讓；12-30 使用者「符號放大」，逐顆算才擠得出空間
            fun room(size: Float, gap: Float) = cells.minOf { c ->
                val hintTop = if (c.hint.isBlank()) height - margin else baselineAt(size) + g.ink(c.hint).top * size - gap
                hintTop - g.ink(c.letter).bottom * letterSize
            }
            val plain = (widest / LETTER_ROOM).coerceAtMost(HINT_MAX * letterSize)
            val letterBaseline = min(height / 2 + g.centerToBaseline * letterSize + letterOffsetY, room(plain, gap))
            // 01-01 使用者「下面那一排還可以大？」：大字母和符號一點都不動，小字長到快碰到為止
            val largest = (widest / HINT_SHRINK_MIN).coerceAtMost(HINT_MAX * letterSize)
            val hintSize = generateSequence(largest) { it - 0.1f * unit }.takeWhile { it > plain }
                .firstOrNull { size ->
                    cells.filter { it.hint.isNotBlank() }.all { c ->
                        val body = if (g.tail(c.letter) == null) g.ink(c.letter).bottom else 0f
                        baselineAt(size) + g.ink(c.hint).top * size - gap >= letterBaseline + body * letterSize &&
                            abs(hintShift(g, c.letter, c.hint, letterSize, letterBaseline, size, baselineAt(size), HINT_GROWN_GAP * unit)) <= HINT_SHIFT_MAX * unit
                    }
                } ?: plain
            val hintBaseline = baselineAt(hintSize)
            var ratio = SYMBOL_MAX
            while (ratio >= SYMBOL_MIN) {
                val size = letterSize * ratio
                val f = KeyFace(hintSize, hintBaseline, size, margin + SYMBOL_BOX * size / 2, letterBaseline, margin)
                if (cells.all { clear(g, it, f, letterSize, gap) }) return f
                ratio -= 0.01f
            }
            return null
        }
    }
}
