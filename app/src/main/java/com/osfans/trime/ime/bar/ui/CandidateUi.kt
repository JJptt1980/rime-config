// SPDX-FileCopyrightText: 2024 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ime.bar.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.updateLayoutParams
import com.osfans.trime.R
import com.osfans.trime.data.theme.Theme
import com.osfans.trime.data.theme.ThemeScope
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.before
import splitties.views.dsl.constraintlayout.bottomOfParent
import splitties.views.dsl.constraintlayout.centerVertically
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.wrapContent

class CandidateUi(
    override val ctx: Context,
    private val scope: ThemeScope,
    private val compatView: View,
) : Ui {
    private val theme: Theme get() = scope.theme

    val unrollButton =
        ToolButton(ctx, R.drawable.ic_baseline_expand_more_24, scope).apply {
            visibility = View.INVISIBLE
        }

    // jj：正在打的拼音放在候選字上方左上角（像搜狗），候選字位置固定不跟著動
    val preeditView =
        TextView(ctx).apply {
            textSize = 20f // 12-10 使用者：tw 要兩倍大
            includeFontPadding = true // 12-10 y 下緣被切 1～2 點：留字型上下空間
            translationZ = 10f // 12-10 畫在候選字上面，y／g 尾巴不被候選列蓋掉
            setTextColor(scope.colors.commentTextColor)
            isSingleLine = true
            visibility = View.GONE
        }

    fun setPreedit(text: String?) {
        preeditView.text = text ?: ""
        preeditView.visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
        // 01-01 使用者要兩排候選字：字母顯示在輸入框時，上面這條空著，讓給第二排；整條高度不變
        val top = if (text.isNullOrEmpty()) 0 else ctx.dp(theme.style.commentHeight)
        compatView.updateLayoutParams<ViewGroup.MarginLayoutParams> { if (topMargin != top) topMargin = top }
    }

    override val root =
        ctx.constraintLayout {
            add(
                preeditView,
                lParams(wrapContent, wrapContent) {
                    topOfParent(dp(1))
                    startOfParent(dp(8))
                },
            )
            add(
                unrollButton,
                lParams(dp(40)) {
                    centerVertically()
                    endOfParent()
                },
            )
            add(
                compatView,
                lParams {
                    topOfParent()
                    bottomOfParent()
                    startOfParent(dp(theme.style.candidatePadding / 2))
                    before(unrollButton)
                },
            )
        }

    /** Restyles the candidate bar after a scheme switch. */
    fun refreshColors() {
        unrollButton.refreshColors()
    }
}
