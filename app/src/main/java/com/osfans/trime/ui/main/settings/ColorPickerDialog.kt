// SPDX-FileCopyrightText: 2024 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ui.main.settings

import android.app.AlertDialog
import android.content.Context
import androidx.lifecycle.LifecycleCoroutineScope
import com.osfans.trime.R
import com.osfans.trime.data.theme.ColorManager
import com.osfans.trime.data.theme.ThemeManager
import kotlinx.coroutines.launch

object ColorPickerDialog {
    // 12-29 自己的樣式排最上面，原作者附的二十幾種排後面
    private val OWN = listOf("default", "emboss_light", "emboss_dark", "sogou_dark")

    internal fun <T> ownFirst(schemes: Map<String, T>): List<Map.Entry<String, T>> =
        schemes.entries.sortedBy { OWN.indexOf(it.key).let { i -> if (i < 0) OWN.size else i } }

    fun build(
        scope: LifecycleCoroutineScope,
        context: Context,
        afterConfirm: (suspend () -> Unit)? = null,
    ): AlertDialog {
        val presetSchemes = ownFirst(ThemeManager.activeTheme.presetColorSchemes)
        val currentScheme = ColorManager.activeColorScheme
        val currentIndex = presetSchemes.indexOfFirst { it.value == currentScheme }
        return AlertDialog
            .Builder(context)
            .apply {
                setTitle(R.string.normal_mode_color)
                if (presetSchemes.isEmpty()) {
                    setMessage(R.string.no_color_to_select)
                } else {
                    setSingleChoiceItems(
                        presetSchemes.map { it.value["name"] }.toTypedArray(),
                        currentIndex,
                    ) { dialog, which ->
                        scope.launch {
                            afterConfirm?.invoke()
                            if (which != currentIndex) {
                                ColorManager.setColorScheme(presetSchemes[which].key)
                            }
                            dialog.dismiss()
                        }
                    }
                }
                setNegativeButton(android.R.string.cancel, null)
            }.create()
            .apply {
                // 系統會捲到目前選的那個，把第一個藏在上面；選的是自己的樣式就從頭顯示
                if (currentIndex in 0 until OWN.size) setOnShowListener { listView?.post { listView?.setSelection(0) } }
            }
    }
}
