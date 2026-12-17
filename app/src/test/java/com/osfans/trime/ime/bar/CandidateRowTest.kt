/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.bar

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class CandidateRowTest :
    StringSpec({
        fun hide(candidates: Boolean, preedit: Boolean, clip: Boolean) = QuickBarStateMachine.hideCandidateRow(!candidates, !preedit, clip)

        "打 beliv：有字母、沒有候選字，字母要看得到" { hide(candidates = false, preedit = true, clip = false) shouldBe false }
        "剛複製完又開始打沒有的字，字母還是要看得到" { hide(candidates = false, preedit = true, clip = true) shouldBe false }
        "平常打字有候選字" { hide(candidates = true, preedit = true, clip = false) shouldBe false }
        "沒在打字就顯示工具列" { hide(candidates = false, preedit = false, clip = false) shouldBe true }
        "聯想字照常顯示" { hide(candidates = true, preedit = false, clip = false) shouldBe false }
        "剛複製完，剪貼簿蓋過聯想字" { hide(candidates = true, preedit = false, clip = true) shouldBe true }
        "狀態真的會停在候選列" {
            var now = QuickBarStateMachine.State.Always
            val m = QuickBarStateMachine.new { now = it }
            fun push(hide: Boolean) = m.push(QuickBarStateMachine.TransitionEvent.CandidatesUpdated, QuickBarStateMachine.BooleanKey.CandidateEmpty to hide)
            push(hide(candidates = true, preedit = true, clip = false))
            now shouldBe QuickBarStateMachine.State.Candidate
            push(hide(candidates = false, preedit = true, clip = false))
            now shouldBe QuickBarStateMachine.State.Candidate
            push(hide(candidates = false, preedit = false, clip = false))
            now shouldBe QuickBarStateMachine.State.Always
        }
    })
