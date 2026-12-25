/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 12-25 Y21：第一次建詞庫時打 ㄋㄧˇㄏㄠˇ 變成「腦ㄧ」，忙的時候按鍵被丟掉。 */
class RetryWhileBusyTest :
    StringSpec({
        "沒在忙就馬上送，不等" {
            var tries = 0
            retryWhileBusy(attempt = { (++tries).toString() }, giveUp = { "放棄" }) shouldBe "1"
        }
        "忙的時候排隊的鍵一個都不漏，順序不變" {
            var busy = true
            val typed = StringBuilder()
            launch {
                delay(80)
                busy = false
            }
            for (k in "ㄋㄧˇㄏㄠˇ") {
                retryWhileBusy(stepMs = 5, attempt = { if (busy) null else typed.append(k) }, giveUp = { typed })
            }
            typed.toString() shouldBe "ㄋㄧˇㄏㄠˇ"
        }
        "一直忙就放棄，不會永遠卡住" {
            retryWhileBusy(limitMs = 20, stepMs = 5, attempt = { null }, giveUp = { "放棄" }) shouldBe "放棄"
        }
    })
