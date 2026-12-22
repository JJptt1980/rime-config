/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class VoiceTextTest :
    StringSpec({
        val cases = VoiceTextTest::class.java.getResource("/num-cases.tsv")!!.readText().lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
        "題目有讀到" { (cases.size > 90) shouldBe true }
        "沒講話的「嗯。」不輸出" {
            VoiceText.isSilence("嗯。") shouldBe true
            VoiceText.isSilence("") shouldBe true
            VoiceText.isSilence("嗯，好啊。") shouldBe false
        }
        "近音詞改台灣說法" { VoiceText.nearSound("網絡登錄權限") shouldBe "網路登入權限" }
        "臺統一成台" { VoiceText.nearSound("臺灣的後臺") shouldBe "台灣的後台" }
        "東西乾了不寫成幹" { VoiceText.nearSound("頭髮幹了，衣服都還沒幹") shouldBe "頭髮乾了，衣服都還沒乾" }
        "做事的幹不動" { VoiceText.nearSound("你幹了什麼，拿衣服幹嘛") shouldBe "你幹了什麼，拿衣服幹嘛" }
        cases.forEach { line ->
            val (said, want) = line.split("\t")
            "$said → $want" { VoiceText.numbers(said) shouldBe want }
        }
    })
