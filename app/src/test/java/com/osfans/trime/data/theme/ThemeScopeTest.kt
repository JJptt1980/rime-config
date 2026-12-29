/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.theme

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

/**
 * ThemeScope lifecycle semantics: colors stay unreadable until the first
 * scheme activation, and every activation replaces the typed colors view so
 * views that re-read it pick up the new scheme.
 */
class ThemeScopeTest :
    BehaviorSpec({
        val theme = ThemeTestSupport.decodeBuiltinTheme("trime.yaml")

        fun scope() = ThemeScope(theme) { value ->
            val digits =
                when {
                    value.startsWith("#") -> value.substring(1)
                    value.startsWith("0x", ignoreCase = true) -> value.substring(2)
                    else -> null
                }
            digits?.let { runCatching { java.lang.Long.parseLong(it, 16).toInt() }.getOrNull() }
        }

        val schemeA = mapOf("candidate_text_color" to "#112233")
        val schemeB = mapOf("candidate_text_color" to "#445566")

        Given("a fresh scope before any activation") {
            val fresh = scope()
            Then("colors is not readable yet") {
                shouldThrow<IllegalArgumentException> { fresh.colors }
            }
        }
        Given("a scope after activating scheme A") {
            val s = scope()
            s.updateScheme(schemeA)
            Then("colors resolves through the scheme") {
                s.activeColorScheme shouldBe schemeA
                s.colors.candidateTextColor shouldBe 0x112233
                shouldThrow<IllegalArgumentException> { s.colors.backColor }
            }
        }
        Given("a scope whose scheme switches from A to B") {
            val s = scope()
            s.updateScheme(schemeA)
            val colorsBefore = s.colors
            s.updateScheme(schemeB)
            Then("the colors view is replaced with the new scheme's values") {
                s.activeColorScheme shouldBe schemeB
                s.colors shouldNotBe colorsBefore
                s.colors.candidateTextColor shouldBe 0x445566
            }
        }
        Given("工具列用的顏色名稱，這個配色沒寫") {
            // 12-29 選「碧水」時 tool_fg 找不到，整個 App 當掉
            val s = scope()
            s.updateScheme(schemeA)
            Then("改用替代色，不當機") {
                s.colorOr("tool_fg", ColorKey.CANDIDATE_TEXT_COLOR) shouldBe 0x112233
                s.colorOr("", ColorKey.CANDIDATE_TEXT_COLOR) shouldBe 0x112233
            }
            Then("有寫就用寫的") {
                s.updateScheme(schemeA + ("tool_fg" to "#778899"))
                s.colorOr("tool_fg", ColorKey.CANDIDATE_TEXT_COLOR) shouldBe 0x778899
            }
        }
        Given("a scope with an unresolvable scheme key") {
            val s = scope()
            s.updateScheme(mapOf("candidate_text_color" to "not-a-color"))
            Then("activation succeeds and the key throws when read") {
                shouldThrow<IllegalArgumentException> { s.colors.candidateTextColor }
            }
        }
    })
