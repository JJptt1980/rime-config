/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.io.File

class VoiceEditTest :
    StringSpec({
        "只記換掉的字" {
            VoiceEdit.diff("我在去一次好了", "我再去一次好了") shouldBe listOf("我在去" to "我再去")
            VoiceEdit.diff("明天開會。", "明天開會") shouldBe emptyList()
            VoiceEdit.diff("現在完全不能用", "你去看歌單怎麼分") shouldBe emptyList()
        }

        "在輸入框裡找回那一段" {
            VoiceEdit.middle("前面我再去後面", "前面", "後面") shouldBe "我再去"
            VoiceEdit.middle("", "前面", "") shouldBe null
            VoiceEdit.middle("別的對話", "前面", "後面") shouldBe null
        }

        "送出後接著打下一句，不算還在改" {
            VoiceEdit.sameLine("測試我在去一次好了", "測試我再去一次好了") shouldBe true
            VoiceEdit.sameLine("測試我在去一次好了", "") shouldBe false
            VoiceEdit.sameLine("測試我在去一次好了", "加") shouldBe false
        }

        // 跟電腦同一份題目，電腦上沒有就跳過
        val cases = File(System.getProperty("user.home").orEmpty(), "Projects/voice-server/edit-cases.tsv")
        "跟電腦的題目結果一樣".config(enabled = cases.exists()) {
            val rows = cases.readLines().filter { !it.startsWith("#") && '\t' in it }.map { it.split('\t') }
            (rows.size > 8) shouldBe true
            rows.forEach { r -> r[0] to VoiceEdit.diff(r[0], r[1]).joinToString("｜") { "${it.first}=${it.second}" } shouldBe (r[0] to r.getOrElse(2) { "" }) }
        }
    })
