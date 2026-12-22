/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class AppUpdaterTest :
    StringSpec({
        val sha = "AB".repeat(32)
        fun list(s: String) = """{"apps":[{"pkg":"a.other","versionCode":9,"versionName":"0.9","apk":"o.apk","sha256":"$sha"},{"pkg":"a.me","versionCode":29970000,"versionName":"1.2.0","apk":"me.apk","sha256":"$s"}]}"""

        "只拿自己的那一筆" {
            AppUpdater.parse(list(sha), "a.me", "http://x/app-updates/index.json") shouldBe
                AppUpdater.Info(29970000, "1.2.0", "http://x/app-updates/me.apk", sha.lowercase())
        }
        "清單裡沒有自己" { AppUpdater.parse(list(sha), "a.none", "http://x/app-updates/index.json") shouldBe null }
        "檢查碼格式不對就不用" { shouldThrow<IllegalArgumentException> { AppUpdater.parse(list("123"), "a.me", "http://x/app-updates/index.json") } }
    })
