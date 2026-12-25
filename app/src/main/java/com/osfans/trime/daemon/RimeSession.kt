// SPDX-FileCopyrightText: 2015 - 2024 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.daemon

import com.osfans.trime.core.RimeApi
import kotlinx.coroutines.CoroutineScope

/**
 * A interface to run different operations on RimeApi
 */
interface RimeSession {
    /** 輸入法服務還在用這條連線。服務關掉後變 false，這時再呼叫 [run] 會丟例外。 */
    val isActive: Boolean

    /**
     * Run an operation immediately
     * The suspended [block] will be executed in caller's thread.
     * Use this function only for non-blocking operations like
     * accessing [RimeApi.messageFlow].
     */
    fun <T> run(block: suspend RimeApi.() -> T): T

    /**
     * Run an operation immediately if rime is at ready state.
     * Otherwise, caller will be suspended until rime is ready and operation is done.
     * The [block] will be executed in caller's thread.
     * Client should use this function in most cases.
     */
    suspend fun <T> runOnReady(block: suspend RimeApi.() -> T): T

    /**
     * Run an operation if rime is at ready state.
     * Otherwise, do nothing.
     * The [block] will be executed in executed in thread pool.
     * This function does not block or suspend the caller.
     */
    fun runIfReady(block: suspend RimeApi.() -> Unit)

    val lifecycleScope: CoroutineScope
}

/** 12-25 排到主執行緒晚點才跑的動作用這個包：鍵盤剛出來就切走時服務已經關了，直接略過，不要閃退。 */
inline fun RimeSession.ifActive(action: () -> Unit) {
    if (isActive) action()
}
