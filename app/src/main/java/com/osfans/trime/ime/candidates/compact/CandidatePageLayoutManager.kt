// SPDX-FileCopyrightText: 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ime.candidates.compact

import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView

/**
 * 候選列：高度夠就排兩排，左右滑一次換一頁。排法在 [CandidatePages]。
 * 只有滑到的頁才建立，建立後留到下一批候選字才回收（一批最多幾十個）。
 * @param singleRowHeight 只有一排時的高度，貼著下緣，跟原本的位置一樣
 */
class CandidatePageLayoutManager(
    private val singleRowHeight: Int,
    private val onLaidOut: () -> Unit,
) : RecyclerView.LayoutManager() {
    private var pages = CandidatePages(0, 1)
    private var scroll = 0

    val firstPageCount get() = pages.firstPageCount
    val scrollOffset get() = scroll

    override fun generateDefaultLayoutParams() = RecyclerView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)

    private val rows get() = if (height >= singleRowHeight * 3 / 2) 2 else 1

    override fun canScrollHorizontally() = pages.lastPage > 0 || pages.slots.size < itemCount

    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        detachAndScrapAttachedViews(recycler)
        pages = CandidatePages(width, rows)
        if (state.itemCount == 0 || width <= 0 || height <= 0) {
            scroll = 0
            return
        }
        scroll -= scroll % width
        fill(recycler, state.itemCount, scroll / width)
        scroll = scroll.coerceAtMost(pages.lastPage * width)
        for (i in 0 until childCount) place(i)
    }

    override fun onLayoutCompleted(state: RecyclerView.State?) {
        super.onLayoutCompleted(state)
        onLaidOut()
    }

    /** 從還沒建立的那個詞接著排，直到超過第 [page] 頁 */
    private fun fill(recycler: RecyclerView.Recycler, count: Int, page: Int) {
        while (pages.slots.size < count && pages.lastPage <= page) {
            val view = recycler.getViewForPosition(pages.slots.size)
            addView(view)
            measure(view, height / rows)
            pages.add(getDecoratedMeasuredWidth(view))
        }
    }

    private fun measure(view: View, rowHeight: Int) {
        val heightSpec = View.MeasureSpec.makeMeasureSpec(rowHeight, View.MeasureSpec.EXACTLY)
        view.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), heightSpec)
        val most = width - getLeftDecorationWidth(view) - getRightDecorationWidth(view)
        if (view.measuredWidth > most) view.measure(View.MeasureSpec.makeMeasureSpec(most, View.MeasureSpec.EXACTLY), heightSpec)
    }

    private fun place(index: Int) {
        val view = getChildAt(index) ?: return
        val slot = pages.slots[index]
        val single = pages.singleRow
        val rowHeight = if (single) minOf(singleRowHeight, height) else height / rows
        if (view.measuredHeight != rowHeight) measure(view, rowHeight)
        val left = slot.page * width + slot.x - scroll
        val top = if (single) height - rowHeight else slot.row * rowHeight
        layoutDecorated(view, left, top, left + getDecoratedMeasuredWidth(view), top + rowHeight)
    }

    override fun scrollHorizontallyBy(dx: Int, recycler: RecyclerView.Recycler, state: RecyclerView.State): Int {
        if (width <= 0) return 0
        val wanted = (scroll + dx).coerceAtLeast(0)
        val had = childCount
        fill(recycler, state.itemCount, (wanted + width - 1) / width)
        for (i in had until childCount) place(i)
        val moved = wanted.coerceAtMost(pages.lastPage * width) - scroll
        scroll += moved
        offsetChildrenHorizontal(-moved)
        return moved
    }

    override fun scrollToPosition(position: Int) {
        scroll = (pages.slots.getOrNull(position)?.page ?: 0) * width
        requestLayout()
    }
}
