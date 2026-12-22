package com.osfans.trime.provider

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LocalAsrPcmTest :
    StringSpec({
        fun wav(pcm: ByteArray, extra: Boolean = false): ByteArray {
            val list = mutableListOf<ByteArray>()
            val h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()).putInt(0).put("WAVE".toByteArray())
            list += h.array()
            val f = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            f.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
            list += f.array()
            if (extra) {
                val l = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                l.put("LIST".toByteArray()).putInt(4).put("INFO".toByteArray())
                list += l.array()
            }
            val d = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            d.put("data".toByteArray()).putInt(pcm.size)
            list += d.array()
            list += pcm
            return list.reduce { a, b -> a + b }
        }
        val pcm = ByteArray(100) { it.toByte() }

        "純 PCM 原樣回傳" { LocalAsrProvider.pcmOf(pcm).toList() shouldBe pcm.toList() }
        "標準 44 位元組檔頭" { LocalAsrProvider.pcmOf(wav(pcm)).toList() shouldBe pcm.toList() }
        "有 LIST 區塊也找得到 data" { LocalAsrProvider.pcmOf(wav(pcm, extra = true)).toList() shouldBe pcm.toList() }
    })
