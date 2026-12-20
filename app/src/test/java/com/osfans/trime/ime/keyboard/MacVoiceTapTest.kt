/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class MacVoiceTapTest :
    StringSpec({
        "沒在錄音時，點一下一定算" { MacVoice.isGhostTap(recording = false, sinceStartMs = 100) shouldBe false }
        "剛開始錄就來的第二下不算" { MacVoice.isGhostTap(recording = true, sinceStartMs = 300) shouldBe true }
        "錄了一陣子再點，算結束" { MacVoice.isGhostTap(recording = true, sinceStartMs = 1500) shouldBe false }
        "聲音長度：短句至少 512，長句留 6 秒餘裕，最多 1500" {
            MacVoice.audioCtx(1) shouldBe 512
            MacVoice.audioCtx(9) shouldBe 750
            MacVoice.audioCtx(60) shouldBe 1500
        }
        "同一段連續重複 3 次以上只留一次" {
            MacVoice.collapseLoops("今天好" + "我們等一下去公園".repeat(5)) shouldBe "今天好我們等一下去公園"
        }
        "正常的疊字和重複兩次不動" {
            MacVoice.collapseLoops("哈哈哈哈哈好的好的沒問題沒問題") shouldBe "哈哈哈哈哈好的好的沒問題沒問題"
        }
    })
