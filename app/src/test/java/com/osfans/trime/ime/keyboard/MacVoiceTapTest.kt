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
    })
