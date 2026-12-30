/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.draw

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SketchTest :
    StringSpec({
        "輸出的框包住每一筆，四周留白" {
            val s = Sketch()
            s.box(10f) shouldBe null
            s.start(100f, 50f)
            s.move(200f, 80f)
            s.start(40f, 300f)
            s.box(10f) shouldBe Sketch.Box(30, 40, 180, 270)
        }

        "退一筆只退最後那一筆" {
            val s = Sketch()
            s.start(1f, 2f)
            s.move(3f, 4f)
            s.start(5f, 6f)
            s.undo()
            s.strokes shouldBe listOf(listOf(1f, 2f, 3f, 4f))
            s.undo()
            s.undo()
            s.isEmpty shouldBe true
        }

        "輸入框收圖才直接放進去" {
            Sketch.acceptsPng(arrayOf("image/gif", "image/png")) shouldBe true
            Sketch.acceptsPng(arrayOf("image/*")) shouldBe true
            Sketch.acceptsPng(emptyArray()) shouldBe false
            Sketch.acceptsPng(arrayOf("image/gif")) shouldBe false
        }
    })
