/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

class KeyFaceTest :
    FunSpec({
        // 假字型：一般小寫高 0.55，高個子 0.73，有尾巴的往下 0.2；m、w 特別寬
        val glyphs =
            object : KeyFace.Glyphs {
                private fun wide(c: Char) = when (c) {
                    'm', 'w' -> 0.85f
                    'i', 'l', 'j', 'f', 't', 'r', ' ' -> 0.3f
                    '@', '%', '&' -> 0.95f
                    else -> 0.58f
                }

                override fun ink(text: String): KeyFace.Ink {
                    val tall = text.any { it in "bdfhklti@%&「(" }
                    val tail = text.any { it in "qpgyj" }
                    return KeyFace.Ink(0.04f, if (tall) -0.73f else -0.55f, advance(text) - 0.04f, if (tail) 0.2f else 0.01f)
                }

                override fun advance(text: String) = text.sumOf { wide(it).toDouble() }.toFloat()

                override val centerToBaseline = 0.35f
            }
        val phones = listOf(Triple(1260f, 164f, 85f), Triple(1080f, 147f, 70f), Triple(720f, 95f, 49f))

        fun cells(w: Float) = listOf(
            KeyFace.Cell(w * 0.09f, "q", "%", "iu"),
            KeyFace.Cell(w * 0.09f, "w", "~", "ei"),
            KeyFace.Cell(w * 0.09f, "r", "「", "uan van"),
            KeyFace.Cell(w * 0.102f, "a", "@", " "),
            KeyFace.Cell(w * 0.102f, "l", ")", "iang uang"),
            KeyFace.Cell(w * 0.1f, "m", "?", "ian"),
            KeyFace.Cell(w * 0.09f, "p", "&", "ie"),
        )

        phones.forEach { (w, h, em) ->
            test("寬 $w：符號、小字都不碰大字母，也不超出鍵面") {
                val unit = w / 720
                val f = KeyFace.fit(glyphs, cells(w), h, em, 0f, unit).shouldNotBeNull()
                cells(w).forEach { c ->
                    KeyFace.clear(glyphs, c, f, em, 2 * unit) shouldBe true
                    if (c.hint.isNotBlank()) {
                        val squeeze = f.hintSqueeze(glyphs, c.hint, c.width)
                        squeeze shouldBeGreaterThan KeyFace.HINT_SQUEEZE_MIN - 0.001f
                        KeyFace.hintWidth(glyphs, c.hint) * f.hintSize * squeeze shouldBeLessThanOrEqual c.width - 3 * (f.margin / 2.6f) + 0.01f
                        val hintTop = f.hintBaseline + glyphs.ink(c.hint).top * f.hintSize
                        hintTop shouldBeGreaterThan f.letterBaseline + glyphs.ink(c.letter).bottom * em
                        f.hintBaseline + glyphs.ink(c.hint).bottom * f.hintSize shouldBeLessThanOrEqual h
                    }
                }
            }
        }

        test("p 的尾巴在左邊：ie 往右讓開就能放大，不會碰到") {
            val tailed = object : KeyFace.Glyphs by glyphs {
                override fun tail(text: String) = if (text == "p") KeyFace.Ink(0.04f, 0.05f, 0.12f, 0.2f) else null
            }
            val p = KeyFace.Cell(68f, "p", "&", "ie")
            val f = KeyFace.fit(tailed, listOf(p, KeyFace.Cell(68f, "l", ")", "iang uang")), 95f, 49f, 0f, 1f).shouldNotBeNull()
            val shift = f.hintShift(tailed, "p", "ie", 49f)
            val left = shift - KeyFace.hintWidth(tailed, "ie") * f.hintSize / 2
            val hintTop = f.hintBaseline + tailed.ink("ie").top * f.hintSize
            val apart = left >= (0.12f - 0.29f) * 49f + 1.49f || hintTop >= f.letterBaseline + 0.2f * 49f + 1.49f
            apart shouldBe true
            shift shouldBeLessThanOrEqual 4f
        }

        test("小字放大時，大字母、符號的位置和大小都不動") {
            // 沒有寬的小字當對照：大字母本來該在的地方
            val wide = KeyFace.Cell(68f, "l", ")", "iang uang")
            val f = KeyFace.fit(glyphs, listOf(wide), 110f, 49f, 0f, 1f).shouldNotBeNull()
            val bare = KeyFace.fit(glyphs, listOf(KeyFace.Cell(68f, "l", ")", " ")), 110f, 49f, 0f, 1f).shouldNotBeNull()
            f.letterBaseline shouldBe bare.letterBaseline
            f.symbolSize shouldBe bare.symbolSize
            f.symbolCenterY shouldBe bare.symbolCenterY
            f.hintSize shouldBeGreaterThan (68f - 3) / KeyFace.hintWidth(glyphs, "iang uang")
        }

        test("字母照筆畫置中：左邊空比較多的往左移") {
            KeyFace.centerShift(0.4f, 0.1f, 0.4f) shouldBe (-0.05f plusOrMinus 0.0001f)
            KeyFace.centerShift(0.4f, 0.1f, 0.3f) shouldBe (0f plusOrMinus 0.0001f)
        }

        test("圖示的筆畫要剛好落在字母的上緣和底線，不是格子落在那裡") {
            val ink = KeyFace.IconInk(4f, 20f)
            val (size, top) = ink.fitBetween(100f, 148f)
            size shouldBe 72f
            top + 4f * size / 24 shouldBe 100f
            top + 20f * size / 24 shouldBe 148f
            val t = ink.centerAt(50f, 48f)
            t + (4f + 20f) / 2 * 48f / 24 shouldBe 50f
        }

        test("鍵夠高時，有符號的大字也放正中間，跟旁邊沒符號的數字同一條線") {
            val f = KeyFace.fitCentered(glyphs, listOf(KeyFace.Cell(180f, "/", "%", "")), 250f, 60f, 1.5f).shouldNotBeNull()
            f.letterCenterY shouldBe 125f
        }

        test("標點要連上下一起置中，字母、數字、注音、底線不用") {
            listOf("，", "。", ",", "-", "(").all { KeyFace.isCenteredPunctuation(it) } shouldBe true
            listOf("q", "1", "123", "#+=", "中", "ㄅ", "_").none { KeyFace.isCenteredPunctuation(it) } shouldBe true
        }

        phones.forEach { (w, _, _) ->
            test("寬 $w 的注音鍵盤：符號在上、注音字在下，不碰到也不超出") {
                val unit = w / 720
                val cells = listOf("ㄅ" to "@", "ㄆ" to "%", "g" to "&").map { (z, s) -> KeyFace.Cell(w * 0.08f, z, s, "") }
                val h = 88 * unit
                val em = 44 * unit
                val f = KeyFace.fitCentered(glyphs, cells, h, em, unit).shouldNotBeNull()
                val center = f.letterCenterY.shouldNotBeNull()
                cells.forEach { c ->
                    val half = glyphs.ink(c.letter).height * em / 2
                    val s = glyphs.ink(c.symbol)
                    center - half shouldBeGreaterThan f.symbolCenterY + s.height * KeyFace.symbolScale(s) * f.symbolSize / 2
                    center + half shouldBeLessThanOrEqual h - f.margin
                }
            }
        }

        test("太大的符號縮到同一個外框，小的不放大") {
            KeyFace.symbolScale(KeyFace.Ink(0f, -0.73f, 0.96f, 0f)) * 0.96f shouldBeLessThanOrEqual 0.7201f
            KeyFace.symbolScale(KeyFace.Ink(0f, -0.7f, 0.1f, -0.5f)) shouldBe 1f
        }
    })
