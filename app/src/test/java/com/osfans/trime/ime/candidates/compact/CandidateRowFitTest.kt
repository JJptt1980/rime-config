// SPDX-FileCopyrightText: 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ime.candidates.compact

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class CandidateRowFitTest :
    StringSpec({
        "被箭頭切到的最後一個詞不露" {
            CandidateRowFit.whole(listOf(0 to 300, 300 to 600, 600 to 900), 800) shouldBe listOf(true, true, false)
        }
        "剛好放得下的照樣露" {
            CandidateRowFit.whole(listOf(0 to 400, 400 to 800), 800) shouldBe listOf(true, true)
        }
        "滑到一半左邊被切的也不露" {
            CandidateRowFit.whole(listOf(-50 to 250, 250 to 550), 800) shouldBe listOf(false, true)
        }
        "一個詞就比整排寬，還是要露" {
            CandidateRowFit.whole(listOf(0 to 1200, 1200 to 1500), 800) shouldBe listOf(true, false)
        }
        "沒有候選字" {
            CandidateRowFit.whole(emptyList(), 800) shouldBe emptyList()
            CandidateRowFit.snap(emptyList()) shouldBe 0
        }
        "停下來對齊到最近的詞" {
            CandidateRowFit.snap(listOf(0 to 300)) shouldBe 0
            CandidateRowFit.snap(listOf(-50 to 250)) shouldBe -50
            CandidateRowFit.snap(listOf(-200 to 100)) shouldBe 100
        }
    })
