/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.symbol

import android.content.Context
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import com.chad.library.adapter4.BaseQuickAdapter
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.data.theme.model.LiquidKeyboard
import com.osfans.trime.ime.core.AutoScaleTextView
import splitties.dimensions.dp
import splitties.views.gravityCenter

class LiquidAdapter(
    private val scope: ThemeScope,
    private val onItemClick: LiquidKeyboard.KeyItem.(Int) -> Unit,
) : BaseQuickAdapter<LiquidKeyboard.KeyItem, LiquidAdapter.ViewHolder>() {
    inner class ViewHolder(
        val ui: LiquidItemUi,
    ) : RecyclerView.ViewHolder(ui.root)

    override fun onCreateViewHolder(
        context: Context,
        parent: ViewGroup,
        viewType: Int,
    ): ViewHolder {
        parentWidth = parent.width
        val ui = LiquidItemUi(context, scope)
        ui.mainText.apply {
            setPadding(0, 0, 0, 0)
            scaleMode = AutoScaleTextView.Mode.Proportional
            gravity = gravityCenter
            updateLayoutParams {
                width = context.dp(scope.theme.liquidKeyboard.singleWidth)
                // jj：key_height 原本沒用到，格子會被字撐高 → 照設定固定高度
                scope.theme.liquidKeyboard.keyHeight.takeIf { it > 0 }?.let { height = context.dp(it) }
            }
        }
        return ViewHolder(ui)
    }

    private var parentWidth = 0

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int,
        item: LiquidKeyboard.KeyItem?,
    ) {
        item ?: return
        holder.ui.refreshColors()
        holder.ui.mainText.text = item.text
        // jj：超過 2 個字的（常用語、顏文字）像搜狗一樣一條一列、靠左
        val long = (item.text.length > 2 || (item.text.length == 2 && item.text.all { Character.isLetter(it) })) && parentWidth > 0
        val ctx = holder.ui.mainText.context
        holder.ui.mainText.updateLayoutParams {
            width = if (long) parentWidth - ctx.dp(scope.theme.liquidKeyboard.marginX * 2 + 8).toInt() else ctx.dp(scope.theme.liquidKeyboard.singleWidth).toInt()
        }
        holder.ui.mainText.gravity = if (long) (android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL) else android.view.Gravity.CENTER
        holder.ui.mainText.setPadding(if (long) ctx.dp(12).toInt() else 0, 0, 0, 0)
        holder.ui.root.setOnClickListener {
            onItemClick.invoke(item, position)
        }
    }
}
