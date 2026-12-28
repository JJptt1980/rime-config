/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.bar

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class UnrollOffsetTest :
    StringSpec({
        "打字中、還有很多字沒顯示，可以展開" { UnrollButtonStateMachine.unrollOffset(true, 60, 9) shouldBe 9 }
        "總數不知道時照樣可以展開" { UnrollButtonStateMachine.unrollOffset(true, -1, 9) shouldBe 9 }
        "選完字只剩一個聯想字，回到按鍵" { UnrollButtonStateMachine.unrollOffset(false, 1, 1) shouldBe 0 }
        "選完字有很多聯想字，也回到按鍵" { UnrollButtonStateMachine.unrollOffset(false, 60, 9) shouldBe 0 }
        "打字中但一列就放得下，不展開一片空白" { UnrollButtonStateMachine.unrollOffset(true, 3, 3) shouldBe 0 }
        "沒有候選字，回到按鍵" { UnrollButtonStateMachine.unrollOffset(true, 0, 0) shouldBe 0 }
    })
