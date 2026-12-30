/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.draw

/** 畫板的筆劃（不碰畫面，才測得到）。一筆是 x、y、x、y…… */
class Sketch {
    data class Box(val left: Int, val top: Int, val width: Int, val height: Int)

    private val lines = mutableListOf<MutableList<Float>>()

    val strokes: List<List<Float>> get() = lines
    val isEmpty: Boolean get() = lines.isEmpty()

    fun start(x: Float, y: Float) {
        lines += mutableListOf(x, y)
    }

    fun move(x: Float, y: Float) {
        lines.lastOrNull()?.run {
            add(x)
            add(y)
        }
    }

    fun undo() {
        lines.removeLastOrNull()
    }

    fun clear() = lines.clear()

    /** 輸出的圖只留有畫的地方，四周留 [pad]；沒畫回 null */
    fun box(pad: Float): Box? {
        if (isEmpty) return null
        val xs = lines.flatMap { l -> l.filterIndexed { i, _ -> i % 2 == 0 } }
        val ys = lines.flatMap { l -> l.filterIndexed { i, _ -> i % 2 == 1 } }
        val left = kotlin.math.floor(xs.min() - pad).toInt()
        val top = kotlin.math.floor(ys.min() - pad).toInt()
        return Box(
            left,
            top,
            kotlin.math.ceil(xs.max() + pad).toInt() - left,
            kotlin.math.ceil(ys.max() + pad).toInt() - top,
        )
    }

    companion object {
        /** 輸入框說它收的格式裡，有沒有 PNG */
        fun acceptsPng(types: Array<String>): Boolean = types.any { it == "image/png" || it == "image/*" || it == "*/*" }
    }
}
