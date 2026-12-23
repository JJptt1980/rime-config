/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import com.osfans.trime.core.data.DataManager
import com.osfans.trime.data.opencc.OpenCCDictManager
import com.osfans.trime.util.appContext

/**
 * Qwen 聽出來是簡體、數字寫國字，打上去之前換成台灣繁體和阿拉伯數字。
 * 數字規則照搬 Mac 中鍵語音的 voice-server/qw/cnnum.py，兩邊用同一份題目驗（test/resources/num-cases.tsv），要改一起改。
 * 原則：寧可不轉，也不能改掉意思。
 */
object VoiceText {
    /**
     * 只換字、不換詞：s2twp 會把講的「權限、支持、對象」改成「許可權、支援、物件」（12-22 使用者在 Mac 上遇到）。
     * 自己的設定檔：內建 s2tw.json 指到一個沒有附的字典。
     */
    private const val OPENCC = "voice_s2tw.json"

    /** 台灣講法和大陸寫法音很近，Qwen 會寫成大陸的詞，只補這兩個（跟 Mac 的 qw/server.py 一樣） */
    internal fun nearSound(s: String) = s.replace("網絡", "網路").replace("登錄", "登入").replace("臺", "台").replace(DRY) { it.groupValues[1] + "乾" }

    /** 字典把「干了」一律猜成「幹了」；前面是會晾乾、吹乾的東西時改回「乾」 */
    private val DRY = Regex("((?:頭髮|衣服|褲子|裙子|襪子|鞋子|外套|毛巾|被子|床單|地板|碗盤|油漆|嘴巴|喉嚨|皮膚)(?:都|也|已經|快|還沒|全|很|太|好|會|有點)*)幹(?!嘛|什麼|麼|活|部)")

    /** A P P → APP */
    private val SPELLED = Regex("(?<![A-Za-z])[A-Z](?: [A-Z])+(?![A-Za-z])")

    /** 沒講話、只有雜音時 Qwen 固定回一個「嗯。」（12-22 靜音和雜音都測過）；整句只有嗯就當作沒講話 */
    private val ONLY_HUM = Regex("[嗯唔，。、！？,.!?\\s]*")

    internal fun isSilence(raw: String) = ONLY_HUM.matches(raw)

    fun fromQwen(raw: String): String {
        if (isSilence(raw)) return ""
        val tw = try {
            ensureConfig()
            OpenCCDictManager.convertLine(raw, OPENCC)
        } catch (_: Exception) {
            raw
        }
        return numbers(nearSound(tw)).replace(SPELLED) { it.value.replace(" ", "") }
    }

    /**
     * App 更新後，新的設定檔要等重新部署才會解到手機上；沒有它 convertLine 會原樣還回簡體
     * （12-22 家人手機原地更新後真的打出簡體）。所以每次先看在不在，不在就自己從 App 裡拿。
     */
    private fun ensureConfig() {
        val f = java.io.File(DataManager.sharedDataDir, "opencc/$OPENCC")
        if (f.length() > 0) return
        f.parentFile?.mkdirs()
        appContext.assets.open("shared/opencc/$OPENCC").use { i -> f.outputStream().use { i.copyTo(it) } }
    }

    private val DIGITS = "零〇一二兩三四五六七八九".toList().zip(listOf(0, 0, 1, 2, 2, 3, 4, 5, 6, 7, 8, 9)).toMap()
    private val UNITS = mapOf('十' to 10L, '百' to 100L, '千' to 1000L)
    private const val N = "零〇一二兩三四五六七八九十百千萬"
    private const val MEASURE =
        "美金|美元|塊|元|台幣|%|倍|月|號|日|年|歲|小時|分鐘|秒|週|天|台|GB|MB|TB|K|B|G|成|折|度|公里|公斤|分|億"
    private val IDIOMS = listOf(
        "三三兩兩", "一五一十", "百百種", "亂七八糟", "七七八八", "一一", "一百八十度", "百分百", "一天到晚",
        "一年到頭", "十之八九", "八九不離十", "三七二十一", "一分一秒",
    )

    /** 「一」後面接這些才轉；一天、一塊、一台保留國字 */
    private val ONE_OK = setOf(
        "美金", "美元", "元", "%", "倍", "月", "號", "小時", "分鐘", "秒", "公里", "公斤", "GB", "MB", "TB", "K", "B", "G", "億",
    )

    /** 後面接「幾」或沒講完的「點」就不動：百分之十幾、百分之三點多 */
    private val PERCENT = Regex("百分之([$N]+)(?:點([零〇一二三四五六七八九]+))?(?![幾點$N])")
    private val POINT = Regex("([$N]+)點(?![點心子])([零〇一二三四五六七八九十]*)([0-9]*)")
    private val NUMBER = Regex("([$N]+)($MEASURE)?")
    private val TWO_DIGITS = Regex("[一二兩三四五六七八九]{2}")

    /** 五六個、三四十歲、六七百塊、三五天：大概的數，不能當 56、40、700 */
    private fun approx(s: String): Boolean {
        if (s.any { it in "十百千萬" }) return TWO_DIGITS.containsMatchIn(s)
        return s.length == 2 && '零' !in s && '〇' !in s &&
            (DIGITS.getValue(s[1]) == DIGITS.getValue(s[0]) + 1 || s == "三五" || s == "三兩")
    }

    private fun digits(s: String) = s.map { DIGITS.getValue(it) }.joinToString("")

    private fun value(s: String): String {
        if (s.all { it in DIGITS }) return digits(s) // 一五零二 → 1502
        var total = 0L
        var sec = 0L
        var num = 0L
        var last = 1L
        for (c in s) {
            when (c) {
                in DIGITS -> {
                    num = DIGITS.getValue(c).toLong()
                    if (num == 0L) last = 1 // 一百零五 → 105
                }

                in UNITS -> {
                    last = UNITS.getValue(c)
                    sec += (if (num == 0L) 1 else num) * last
                    num = 0
                }

                else -> { // 萬
                    total += (sec + num) * 10000
                    sec = 0
                    num = 0
                    last = 10000
                }
            }
        }
        if (num != 0L && last >= 100) num *= last / 10 // 一百五 → 150、兩萬五 → 25000
        return (total + sec + num).toString()
    }

    private fun inIdiom(t: String, from: Int, to: Int) = IDIOMS.any { k ->
        generateSequence(t.indexOf(k)) { t.indexOf(k, it + 1) }.takeWhile { it >= 0 }.any { it < to && from < it + k.length }
    }

    /** 兩萬五→25000、百分之十→10%、一點七→1.7、八點→8點、三月五號→3月5號；五六個、一下、一點點、十分好用不動 */
    internal fun numbers(text: String): String {
        val p = PERCENT.replace(text) { percent(it) }
        val t = POINT.replace(p) { point(it, p) }
        return NUMBER.replace(t) { number(it, t) }
    }

    private fun percent(m: MatchResult): String {
        val (x, y) = m.destructured
        if (approx(x) || x[0] in "百千萬") return m.value // 百分之百、百分之五六不動
        return value(x) + (if (y.isEmpty()) "" else "." + digits(y)) + "%"
    }

    private fun point(m: MatchResult, t: String): String {
        val (x, y, d) = m.destructured
        val start = m.range.first
        val next = t.getOrNull(m.range.last + 1)
        if (approx(x) || x[0] in "百千萬" || t.getOrNull(start - 1).let { it == '幾' || it == '數' }) return m.value
        if (start >= 3 && t.startsWith("百分之", start - 3)) return m.value // 百分之三點多
        if (x == "一" && y == "一" && next != null && next in "起下些樣直定個次般") return m.value // 晚一點一起去
        if (y.isEmpty() && d.isEmpty()) { // 八點 → 8點；一點點、有一點不動
            return if (x == "一" && (next == null || next !in "鐘半整")) m.value else value(x) + "點"
        }
        val clock = (next != null && next in "分半鐘") || '十' in y || (y.isEmpty() && d.length == 2 && x[0] !in "零〇")
        if (clock) { // 八點三十分
            return value(x) + "點" + (if (y.isEmpty() || approx(y)) y else value(y)) + d
        }
        return value(x) + "." + digits(y) + d // 零點四、零點9
    }

    private fun number(m: MatchResult, t: String): String {
        val s = m.groupValues[1]
        val after = m.groupValues[2]
        val start = m.range.first
        val end = start + s.length
        if (inIdiom(t, start, m.range.last + 1) || approx(s) || s[0] in "百千萬") return m.value
        if (t.getOrNull(start - 1).let { it == '幾' || it == '數' }) return m.value // 好幾百塊
        if (t.startsWith("分之", end)) return m.value // 三分之一
        if (start >= 2 && t.startsWith("分之", start - 2)) return m.value // 百分之十幾：percent 沒轉的整個不動
        // 兩百一直在閃 → 200一直在閃
        val next = t.getOrNull(end)
        if (s.length > 1 && s.last() == '一' && s[s.length - 2] in "百千萬" && after.isEmpty() && next != null && next in "直起下些樣定") {
            return value(s.dropLast(1)) + "一"
        }
        if (s.length == 1) {
            val keep = after.isEmpty() || (s == "一" && after !in ONE_OK) || (s in listOf("十", "兩") && after == "分")
            return if (keep) m.value else value(s) + after
        }
        if (s.endsWith("萬") && s.count { it == '萬' } == 1) return value(s.dropLast(1)) + "萬" + after // 3000萬
        return value(s) + after
    }
}
