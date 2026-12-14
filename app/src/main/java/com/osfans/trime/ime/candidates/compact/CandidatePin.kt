/*
 * SPDX-FileCopyrightText: 2026 JJptt
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.candidates.compact

import com.osfans.trime.core.data.UserDataManager
import java.io.File

/**
 * 12-14 使用者：候選字長按拖到想要的位置，以後打同一個代碼就照這個順序。
 * 做法：把拖完後「從第一個到放下位置」的字依序寫進快速片語（sync/shared/custom_phrase.txt，手機和 Mac 同步），
 * 權重由大到小；快速片語永遠排在一般候選字前面，所以這幾個字會固定在前面、照這個順序。
 */
object CandidatePin {
    private const val TOP = 1_000_000

    private val file get() = File(UserDataManager.userDataDir, "sync/shared/custom_phrase.txt")

    /** 回傳 true＝有寫入。code＝目前打的原碼，ordered＝從第一個到放下位置的字（已照新順序）。 */
    fun pin(code: String, ordered: List<String>): Boolean {
        if (code.isBlank() || ordered.isEmpty() || code.any { it == '\t' || it == '\n' }) return false
        val texts = ordered.filter { it.isNotEmpty() && '\t' !in it && '\n' !in it }
        if (texts.isEmpty()) return false
        val lines = if (file.exists()) file.readLines() else emptyList()
        val header = lines.takeWhile { it.startsWith("#") || it.isBlank() }
        val body = lines.drop(header.size).filter { it.isNotBlank() }
        // 同一個代碼、同一個字的舊紀錄先拿掉，避免重複
        val kept = body.filterNot { line ->
            val p = line.split('\t')
            p.size >= 2 && p[1] == code && p[0] in texts
        }
        val added = texts.mapIndexed { i, t -> "$t\t$code\t${TOP - i}" }
        file.parentFile?.mkdirs()
        file.writeText((header + kept + added).joinToString("\n", postfix = "\n"))
        return true
    }
}
