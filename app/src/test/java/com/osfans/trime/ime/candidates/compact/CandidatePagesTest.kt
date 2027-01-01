// SPDX-FileCopyrightText: 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ime.candidates.compact

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class CandidatePagesTest :
    StringSpec({
        fun places(width: Int, rows: Int, vararg items: Int) = CandidatePages(width, rows).let { p -> items.map { w -> p.add(w).let { listOf(it.page, it.row, it.x) } } }

        "第一排放滿接第二排，兩排滿了換下一頁" {
            places(200, 2, 100, 100, 100, 100, 100) shouldBe
                listOf(listOf(0, 0, 0), listOf(0, 0, 100), listOf(0, 1, 0), listOf(0, 1, 100), listOf(1, 0, 0))
        }
        "放不下整個詞就換排，不露半個字" {
            places(250, 2, 100, 100, 100) shouldBe listOf(listOf(0, 0, 0), listOf(0, 0, 100), listOf(0, 1, 0))
        }
        "一個詞比整排寬，自己佔一排" {
            places(200, 2, 500, 100) shouldBe listOf(listOf(0, 0, 0), listOf(0, 1, 0))
        }
        "只有一排高時，滿了直接換頁" {
            places(200, 1, 200, 100) shouldBe listOf(listOf(0, 0, 0), listOf(1, 0, 0))
        }
        "字少只用一排" {
            CandidatePages(200, 2).apply { add(100) }.singleRow shouldBe true
            CandidatePages(200, 2).apply { repeat(3) { add(100) } }.singleRow shouldBe false
        }
        "展開的那片從第一頁之後接著排" {
            CandidatePages(200, 2).apply { repeat(7) { add(100) } }.firstPageCount shouldBe 4
        }
        "滑一點點彈回來，滑多了翻一頁，往回也一樣" {
            CandidatePages.settle(0, 50, 800) shouldBe 0
            CandidatePages.settle(0, 300, 800) shouldBe 1
            CandidatePages.settle(1, 500, 800) shouldBe 0
            CandidatePages.settle(1, 800, 800) shouldBe 1
        }
    })
