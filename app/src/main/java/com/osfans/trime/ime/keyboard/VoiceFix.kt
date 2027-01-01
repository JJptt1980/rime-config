/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import com.osfans.trime.core.data.UserDataManager
import java.io.File

/**
 * 手機自己辨識時（Mac 不通），照使用者自己的錯字對照換字。對照檔由 Mac 產生、經共用資料夾同步過來，沒有這個檔就什麼都不換。
 * 一行：錯<Tab>對<Tab>前面是這些就不換<Tab>後面是這些就不換。規則跟 Mac 的 voice-server/typo.py 一樣，要改一起改。
 */
object VoiceFix {
    internal class Rule(val wrong: Regex, val right: String, val before: List<String>, val after: List<String>)

    private var stamp = 0L to 0L
    private var rules = emptyList<Rule>()

    internal fun parse(lines: Sequence<String>): List<Rule> = lines.mapNotNull { line ->
        val p = line.split('\t')
        if (line.startsWith("#") || p.size != 4 || p[0].isEmpty()) return@mapNotNull null
        val ascii = p[0].all { it.code < 128 }
        val body = Regex.escape(p[0])
        Rule(
            if (ascii) Regex("(?<![A-Za-z0-9])$body(?![A-Za-z0-9])", RegexOption.IGNORE_CASE) else Regex(body),
            p[1],
            p[2].split(',').filter { it.isNotEmpty() },
            p[3].split(',').filter { it.isNotEmpty() },
        )
    }.toList()

    internal fun apply(text: String, rules: List<Rule>): String = rules.fold(text) { s, r ->
        r.wrong.replace(s) { m ->
            val keep = r.before.any { s.startsWith(it, m.range.first - it.length) } || r.after.any { s.startsWith(it, m.range.last + 1) }
            if (keep) m.value else r.right
        }
    }

    /** 檔案一變就重讀，不用重開 App；讀不到就原樣放行 */
    @Synchronized
    fun fix(text: String): String = try {
        val f = File(UserDataManager.userDataDir, "sync/shared/voice_fix.tsv")
        val now = f.lastModified() to f.length()
        if (now != stamp) {
            rules = if (f.exists()) f.useLines { parse(it) } else emptyList()
            stamp = now
        }
        apply(text, rules)
    } catch (_: Exception) {
        text
    }
}
