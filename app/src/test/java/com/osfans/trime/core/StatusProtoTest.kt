/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

/** 12-25 Y21：剛裝好第一次叫出鍵盤，注音鍵顯示成 q w e r。 */
class StatusProtoTest :
    StringSpec({
        "引擎還沒準備好，鍵上顯示注音" {
            StatusProto().showsChineseLabel shouldBe true
        }
        "準備好以後照真的中英狀態" {
            val zh = StatusProto(isDisabled = false, isAsciiMode = false, isAsciiPunct = false)
            zh.showsChineseLabel shouldBe true
            zh.copy(isAsciiMode = true).showsChineseLabel shouldBe false
            zh.copy(isAsciiPunct = true).showsChineseLabel shouldBe false
        }
    })
