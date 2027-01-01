// SPDX-FileCopyrightText: 2015 - 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ime.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class InlinePreeditModeTest :
    StringSpec({
        "打字中：只放字母" { InlinePreeditMode.forField("yi‸") shouldBe "yi" }
        "游標移到中間：記號也拿掉" { InlinePreeditMode.forField("ni‸ hk") shouldBe "ni hk" }
        "選完字出聯想詞：輸入框什麼都不放" { InlinePreeditMode.forField("‸") shouldBe "" }
        "沒有在打字" { InlinePreeditMode.forField(null) shouldBe "" }
    })
