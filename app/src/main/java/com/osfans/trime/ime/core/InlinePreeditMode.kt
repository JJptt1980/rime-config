/*
 * SPDX-FileCopyrightText: 2015 - 2024 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.core

import androidx.annotation.StringRes
import com.osfans.trime.R
import com.osfans.trime.data.prefs.PreferenceDelegateEnum

enum class InlinePreeditMode(
    @StringRes override val stringRes: Int,
) : PreferenceDelegateEnum {
    DISABLE(R.string.disable),
    COMPOSING_TEXT(R.string.composing_text),
    COMMIT_TEXT_PREVIEW(R.string.commit_text_preview),
    ;

    companion object {
        /**
         * 放進輸入框的字母不能帶鍵盤自己的游標記號「‸」。
         * 01-01 選完字出聯想詞時只剩這個記號，留在輸入框，跟著訊息送出去了。
         */
        fun forField(preedit: String?): String = preedit?.replace("‸", "") ?: ""
    }
}
