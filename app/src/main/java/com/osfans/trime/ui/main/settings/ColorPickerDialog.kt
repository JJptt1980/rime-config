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
    // 12-29 只列自己做的樣式。原作者附的二十幾種跟這個鍵盤的按鍵不合（功能鍵沒底色），不列；主題裡沒有自己的才全列
    private val OWN = listOf("default", "emboss_light", "emboss_dark", "sogou_dark", "iphone_light")

    internal fun <T> selectable(schemes: Map<String, T>): List<Map.Entry<String, T>> =
        schemes.entries.filter { it.key in OWN }.sortedBy { OWN.indexOf(it.key) }.takeIf { it.size > 1 } ?: schemes.entries.toList()

    fun build(
        scope: LifecycleCoroutineScope,
        context: Context,
        afterConfirm: (suspend () -> Unit)? = null,
    ): AlertDialog {
        val presetSchemes = selectable(ThemeManager.activeTheme.presetColorSchemes)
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
    }
}
