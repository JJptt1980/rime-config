/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.core

import kotlinx.coroutines.delay

/** [attempt] 回 null 表示還在忙，隔一下再試；試超過 [limitMs] 就走 [giveUp]，不會一直卡著。 */
internal suspend fun <T : Any> retryWhileBusy(
    limitMs: Long = 60_000L,
    stepMs: Long = 30L,
    attempt: suspend () -> T?,
    giveUp: suspend () -> T,
): T {
    var waited = 0L
    while (true) {
        attempt()?.let { return it }
        if (waited >= limitMs) return giveUp()
        delay(stepMs)
        waited += stepMs
    }
}
