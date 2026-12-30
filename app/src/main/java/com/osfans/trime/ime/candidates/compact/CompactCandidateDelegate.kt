/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.candidates.compact

import android.content.res.Configuration
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import android.view.ContextThemeWrapper
import android.widget.Toast
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.osfans.trime.R
import com.osfans.trime.core.Candidates
import com.osfans.trime.daemon.RimeSession
import com.osfans.trime.daemon.launchOnReady
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.theme.Theme
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.bar.InputBarDelegate
import com.osfans.trime.ime.bar.UnrollButtonStateMachine
import com.osfans.trime.ime.broadcast.InputBroadcastReceiver
import com.osfans.trime.ime.candidates.unrolled.decoration.FlexboxVerticalDecoration
import com.osfans.trime.ime.core.InputView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance
import splitties.dimensions.dp
import splitties.views.dsl.recyclerview.recyclerView
import kotlin.math.max

class CompactCandidateDelegate(override val di: DI) :
    DIAware,
    InputBroadcastReceiver {
    private val context: ContextThemeWrapper by instance()
    private val rime: RimeSession by instance()
    private val scope: ThemeScope by instance()
    private val inputView: InputView by instance()
    private val bar: InputBarDelegate by instance()

    private val theme: Theme
        get() = scope.theme

    private val fillStyle by AppPrefs.defaultInstance().keyboard.horizontalCandidateMode

    private val maxSpanCountPref by lazy {
        AppPrefs.defaultInstance().keyboard.run {
            if (context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
                maxSpanCount
            } else {
                maxSpanCountLandscape
            }
        }
    }

    private var layoutMinWidth = 0
    private var layoutFlexGrow = 0f

    /**
     * (for [CompactCandidateMode.AUTO_FILL] only)
     * Second layout pass is needed when:
     * [^1] total candidates count < maxSpanCount && [^2] RecyclerView cannot display all of them
     * In that case, displayed candidates should be stretched evenly (by setting flexGrow to 1.0f).
     */
    private var secondLayoutPassNeeded = false
    private var secondLayoutPassDone = false

    private val _unrolledCandidateOffset =
        MutableSharedFlow<Int>(
            replay = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    val unrolledCandidateOffset = _unrolledCandidateOffset.asSharedFlow()

    fun refreshUnrolled(childCount: Int) {
        val offset = UnrollButtonStateMachine.unrollOffset(bar.isComposing, adapter.total, childCount)
        _unrolledCandidateOffset.tryEmit(offset)
        bar.unrollButtonStateMachine.push(
            UnrollButtonStateMachine.TransitionEvent.UnrolledCandidatesUpdated,
            UnrollButtonStateMachine.BooleanKey.UnrolledCandidatesEmpty to
                (offset <= 0),
        )
    }

    /** 組字狀態變了（開始打、打完）再算一次要不要展開；排到後面，等輸入框的組字也更新完 */
    fun recheckUnrolled() {
        view.post { refreshUnrolled(wholeCount()) }
    }

    /** 12-30 使用者：「候選字尾巴被箭頭蓋住」。停下來時只露完整的詞，被切到的整個藏起來（也點不到） */
    private fun showWholeOnly(moving: Boolean) {
        val show = CandidateRowFit.whole(childEdges(), view.width)
        show.forEachIndexed { i, whole ->
            layoutManager.getChildAt(i)?.visibility =
                if (moving || whole) android.view.View.VISIBLE else android.view.View.INVISIBLE
        }
    }

    private fun childEdges(): List<Pair<Int, Int>> = (0 until layoutManager.childCount).mapNotNull { i ->
        layoutManager.getChildAt(i)?.let { it.left to it.right }
    }

    private fun wholeCount(): Int = CandidateRowFit.whole(childEdges(), view.width).count { it }

    private val rowScrollListener =
        object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE) {
                    showWholeOnly(moving = true)
                    return
                }
                // 停下來時對齊到一個詞的開頭，左邊也不留半個字；已經滑到底就不動
                val dx = CandidateRowFit.snap(childEdges())
                if (dx != 0 && recyclerView.canScrollHorizontally(1)) {
                    recyclerView.smoothScrollBy(dx, 0)
                } else {
                    showWholeOnly(moving = false)
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (recyclerView.scrollState != RecyclerView.SCROLL_STATE_IDLE) showWholeOnly(moving = true)
            }
        }

    /** Restyles the compact list after a scheme switch; visible rows re-bind. */
    fun refreshColors() {
        separatorDrawable.paint.color = scope.colors.candidateSeparatorColor
        adapter.notifyDataSetChanged()
    }

    val adapter: CompactCandidateViewAdapter by lazy {
        CompactCandidateViewAdapter(scope).apply {
            setOnItemClickListener { _, _, position ->
                rime.launchOnReady { it.selectCandidate(position, global = true) }
            }
            // 12-14 使用者：長按候選字可以拖動調位置；長按不拖、直接放開，才跳原本的選單（刪除等）
            setOnItemLongClickListener { _, itemView, position ->
                val holder = this@CompactCandidateDelegate.view.findContainingViewHolder(itemView)
                if (holder == null) {
                    inputView.showCandidateActionMenu(position, items[position].text, itemView, global = true)
                } else {
                    dragFrom = position
                    dragTo = position
                    dragView = itemView
                    touchHelper.startDrag(holder)
                }
                true
            }
        }
    }

    private var dragFrom = -1
    private var dragTo = -1
    private var dragView: android.view.View? = null

    private val touchHelper: ItemTouchHelper by lazy {
        ItemTouchHelper(
            object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT, 0) {
                override fun isLongPressDragEnabled() = false

                override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                    val f = vh.bindingAdapterPosition
                    val t = target.bindingAdapterPosition
                    if (f < 0 || t < 0) return false
                    adapter.move(f, t)
                    dragTo = t
                    return true
                }

                override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {}

                override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                    super.clearView(rv, vh)
                    val from = dragFrom
                    val to = dragTo
                    val anchor = dragView
                    dragFrom = -1
                    dragTo = -1
                    dragView = null
                    if (from < 0) return
                    if (from == to) {
                        anchor?.let { inputView.showCandidateActionMenu(from, adapter.items[from].text, it, global = true) }
                        return
                    }
                    val ordered = adapter.items.take(to + 1).map { it.text }
                    rime.launchOnReady { api ->
                        val code = api.getRawInput()
                        val ok = withContext(Dispatchers.IO) { runCatching { CandidatePin.pin(code, ordered) }.getOrDefault(false) }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, if (ok) "已記住順序：打 $code 會照這樣排（重新載入幾秒）" else "這組候選字沒辦法記順序", Toast.LENGTH_SHORT).show()
                        }
                        if (ok) api.deploy()
                    }
                }
            },
        )
    }

    fun updateLayoutParams(minWidth: Int, flexGrow: Float) {
        layoutMinWidth = minWidth
        layoutFlexGrow = flexGrow
    }

    // JJ：候選字列改成可以左右滑（原本 Flexbox 寫死不能滑）
    val layoutManager by lazy {
        object : LinearLayoutManager(context, HORIZONTAL, false) {
            override fun onLayoutCompleted(state: RecyclerView.State?) {
                super.onLayoutCompleted(state)
                showWholeOnly(moving = dragFrom >= 0 || view.scrollState != RecyclerView.SCROLL_STATE_IDLE)
                refreshUnrolled(wholeCount())
            }
        }
    }

    private val separatorDrawable by lazy {
        ShapeDrawable(RectShape()).apply {
            val spacing = theme.style.candidateSpacing
            val intrinsicSize = max(spacing, context.dp(spacing)).toInt()
            intrinsicWidth = intrinsicSize
            intrinsicHeight = intrinsicSize
            paint.color = scope.colors.candidateSeparatorColor
        }
    }

    val view: RecyclerView by lazy {
        object : RecyclerView(context) {
            override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                super.onSizeChanged(w, h, oldw, oldh)
                if (fillStyle == CompactCandidateMode.AUTO_FILL) {
                    val maxSpanCount = maxSpanCountPref.getValue()
                    layoutMinWidth = w / maxSpanCount - separatorDrawable.intrinsicWidth
                }
            }
        }
        context.recyclerView(R.id.candidate_view) {
            itemAnimator = null
            // jj：左右滑時不要出現會淡出的捲軸／底色
            isHorizontalScrollBarEnabled = false
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            isFocusable = false
            isFocusableInTouchMode = false
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                defaultFocusHighlightEnabled = false
            }
            adapter = this@CompactCandidateDelegate.adapter
            layoutManager = this@CompactCandidateDelegate.layoutManager
            addItemDecoration(FlexboxVerticalDecoration(separatorDrawable))
            addOnScrollListener(rowScrollListener)
        }.also { touchHelper.attachToRecyclerView(it) }
    }

    override fun onCandidateListUpdate(data: Candidates.Bulk) {
        val (total, highlighted, candidates) = data

        val maxSpanCount = maxSpanCountPref.getValue()

        when (fillStyle) {
            CompactCandidateMode.NEVER_FILL -> {
                layoutMinWidth = 0
                layoutFlexGrow = 0f
                secondLayoutPassNeeded = false
            }

            CompactCandidateMode.AUTO_FILL -> {
                layoutMinWidth = view.width / maxSpanCount - separatorDrawable.intrinsicWidth
                layoutFlexGrow = if (candidates.size < maxSpanCount) 0f else 1f
                // [^1] total candidates count < maxSpanCount
                secondLayoutPassNeeded = candidates.size < maxSpanCount
                secondLayoutPassDone = false
            }

            CompactCandidateMode.ALWAYS_FILL -> {
                layoutMinWidth = 0
                layoutFlexGrow = 1f
                secondLayoutPassNeeded = false
            }
        }

        adapter.updateLayoutParams(layoutMinWidth, layoutFlexGrow)
        adapter.updateCandidates(candidates, total, highlighted)
        layoutManager.scrollToPosition(0) // JJ：新的一批候選字從頭顯示

        // not sure why empty candidates won't trigger `FlexboxLayoutManager#onLayoutCompleted()`
        if (candidates.isEmpty()) {
            refreshUnrolled(0)
        }
    }
}
