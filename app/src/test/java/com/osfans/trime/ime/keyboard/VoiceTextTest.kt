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
        cases.forEach { line ->
            val (said, want) = line.split("\t")
            "$said → $want" { VoiceText.numbers(said) shouldBe want }
        }
    })
