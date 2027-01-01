/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import com.osfans.trime.core.data.SharedPull
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.io.File

class SharedPullTest :
    StringSpec({
        fun local(text: String, time: Long) = File.createTempFile("pull", ".txt").apply {
            deleteOnExit()
            writeText(text)
            setLastModified(time)
        }
        "外面比較新、內容不同才拿" { SharedPull.wanted("新".toByteArray(), 20_000, local("舊", 10_000)) shouldBe true }
        "內容一樣不拿" { SharedPull.wanted("舊".toByteArray(), 20_000, local("舊", 10_000)) shouldBe false }
        "手機上剛改的不蓋掉" { SharedPull.wanted("舊".toByteArray(), 10_000, local("手機剛加", 20_000)) shouldBe false }
        "外面是空的不拿" { SharedPull.wanted(ByteArray(0), 20_000, local("舊", 10_000)) shouldBe false }
        "手機上還沒有就拿" { SharedPull.wanted("新".toByteArray(), 20_000, File("/不存在/x")) shouldBe true }
    })
