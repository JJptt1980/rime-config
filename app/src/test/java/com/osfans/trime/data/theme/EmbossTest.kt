/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.theme

import com.osfans.trime.ui.main.settings.ColorPickerDialog
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

class EmbossTest :
    FunSpec({
        val parse: (String) -> Int? = { it.removePrefix("0x").toLongOrNull(16)?.toInt() }
        val light =
            mapOf(
                "keyboard_back_color" to "0xdce3ed",
                "key_back_color" to "0xeef1f6",
                "emboss_highlight_color" to "0xffffff",
                "emboss_shadow_color" to "0xb4c0d2",
                "emboss_rim_color" to "0xb8ffffff",
                "emboss_corner_color" to "0xd95d0f",
                "emboss_shadow_offset" to "4",
                "emboss_shadow_blur" to "8",
            )

        test("淺色浮雕讀得到影子的顏色和大小") {
            val e = Emboss.from(light, parse).shouldNotBeNull()
            e.shadow shouldBe 0xb4c0d2
            e.shadowOffset shouldBe 4f
            e.shadowBlur shouldBe 8f
        }

        test("原本的配色沒有浮雕，少一個顏色也不畫一半") {
            Emboss.from(light.filterKeys { !it.startsWith("emboss") }, parse).shouldBeNull()
            Emboss.from(light - "emboss_rim_color", parse).shouldBeNull()
        }

        test("陶瓷質感：三個顏色都有才畫漸層和字的浮雕，少一個就照平的畫") {
            val glazed = light + mapOf("emboss_face_end_color" to "0xe5e7ee", "emboss_text_light_color" to "0xffffff", "emboss_text_shadow_color" to "0xc6c7cf", "emboss_highlight_blur" to "7")
            val e = Emboss.from(glazed, parse).shouldNotBeNull()
            e.glaze shouldBe Emboss.Glaze(0xe5e7ee, 0xffffff, 0xc6c7cf)
            e.highlightBlur shouldBe 7f
            e.shadowOffsetY shouldBe 4f
            Emboss.from(glazed + ("emboss_shadow_offset_y" to "6"), parse).shouldNotBeNull().shadowOffsetY shouldBe 6f
            Emboss.from(light, parse).shouldNotBeNull().glaze.shouldBeNull()
            Emboss.from(glazed - "emboss_text_shadow_color", parse).shouldNotBeNull().glaze.shouldBeNull()
        }

        test("設定選單：只列自己的樣式、照固定順序；主題沒有自己的才全列") {
            ColorPickerDialog.selectable(mapOf("aqua" to 1, "sogou_dark" to 2, "dota" to 3, "emboss_dark" to 4, "default" to 5))
                .map { it.key } shouldBe listOf("default", "emboss_dark", "sogou_dark")
            ColorPickerDialog.selectable(mapOf("default" to 1, "aqua" to 2)).map { it.key } shouldBe listOf("default", "aqua")
        }

        test("模糊值換算；太小就不模糊") {
            Emboss.blurRadius(8f).shouldNotBeNull() shouldBe (6.06f plusOrMinus 0.01f)
            Emboss.blurRadius(0.5f).shouldBeNull()
        }
    })
