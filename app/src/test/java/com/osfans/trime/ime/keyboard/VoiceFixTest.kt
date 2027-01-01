/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.io.File

class VoiceFixTest :
    StringSpec({
        val rules = VoiceFix.parse(sequenceOf("# 說明", "試捲\t試卷\t考,測\t筒", "cloud\tClaude\tGoogle \t", "壞行"))

        "前後接到別的詞就不換" {
            VoiceFix.apply("這張試捲", rules) shouldBe "這張試卷"
            VoiceFix.apply("測試捲動", rules) shouldBe "測試捲動"
            VoiceFix.apply("試捲筒紙", rules) shouldBe "試捲筒紙"
            VoiceFix.apply("問 CLOUD，Google Cloud、Cloudflare", rules) shouldBe "問 Claude，Google Cloud、Cloudflare"
        }

        // 跟 Mac 同一份題目；對照表是私人的，不放進專案，電腦上沒有就跳過
        val home = File(System.getProperty("user.home").orEmpty())
        val table = File(home, "Library/Rime/sync/shared/voice_fix.tsv")
        val cases = File(home, "Projects/voice-server/typo-cases.tsv")
        "跟 Mac 的題目結果一樣".config(enabled = table.exists() && cases.exists()) {
            val all = table.useLines { VoiceFix.parse(it) }
            val rows = cases.readLines().filter { !it.startsWith("#") && '\t' in it }.map { it.split('\t') }
            (rows.size > 20) shouldBe true
            rows.map { VoiceFix.apply(it[0], all) } shouldBe rows.map { it[1] }
        }
    })
