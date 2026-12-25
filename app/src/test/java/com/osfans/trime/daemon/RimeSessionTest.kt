/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.daemon

import com.osfans.trime.core.RimeApi
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope

/** 12-25 Y21 實機：鍵盤剛出來就切走，30 次閃退 24 次（Session … is not established）。 */
class RimeSessionTest :
    StringSpec({
        class FakeSession : RimeSession {
            var open = true
            override val isActive get() = open
            override fun <T> run(block: suspend RimeApi.() -> T): T = error("Session is not established")
            override suspend fun <T> runOnReady(block: suspend RimeApi.() -> T): T = error("unused")
            override fun runIfReady(block: suspend RimeApi.() -> Unit) = Unit
            override val lifecycleScope: CoroutineScope get() = error("unused")
        }

        "鍵盤還開著，排好的動作照跑" {
            var ran = 0
            val session = FakeSession()
            Runnable { session.ifActive { ran++ } }.run()
            ran shouldBe 1
        }
        "排好之後鍵盤被切走，動作略過、不碰引擎" {
            val session = FakeSession()
            val delayed = Runnable { session.ifActive { session.run { statusCached } } }
            session.open = false
            delayed.run()
        }
        "沒有先檢查的話真的會丟例外" {
            shouldThrow<IllegalStateException> { FakeSession().run { statusCached } }
        }
    })
