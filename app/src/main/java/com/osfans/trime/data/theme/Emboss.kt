/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.theme

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import com.osfans.trime.util.ColorUtils

/**
 * 12-29 浮雕鍵盤：配色裡有寫 emboss_shadow_color 的才有浮雕，沒寫的照原本畫。
 * 長度單位是「鍵盤寬度的 1/720」（定稿縮圖的點數），換手機、轉橫向比例都一樣。
 */
data class Emboss(
    val base: Int,
    val panel: Int,
    val highlight: Int,
    val shadow: Int,
    val rim: Int,
    val corner: Int,
    val shadowOffset: Float,
    val shadowBlur: Float,
) {
    /** 凸起來的影子：左上亮、右下暗。[unit] 是 1/720 寬。 */
    fun drawShadows(canvas: Canvas, rects: List<RectF>, radius: Float, unit: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun pass(color: Int, offset: Float, blur: Float) {
            paint.color = color
            paint.maskFilter = blurRadius(blur * unit)?.let { BlurMaskFilter(it, BlurMaskFilter.Blur.NORMAL) }
            rects.forEach { r ->
                canvas.drawRoundRect(RectF(r).apply { offset(offset * unit, offset * unit) }, radius, radius, paint)
            }
        }
        pass(shadow, shadowOffset, shadowBlur)
        pass(highlight, -HIGHLIGHT_OFFSET, HIGHLIGHT_BLUR)
    }

    /** 內側一條細邊：平常在左上（凸），按下去改成暗色（凹）。 */
    fun drawRim(canvas: Canvas, rect: RectF, radius: Float, unit: Float, pressed: Boolean, paint: Paint) {
        val w = maxOf(1f, if (pressed) unit * 2 else unit)
        val outer = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val inner = Path().apply { addRoundRect(RectF(rect).apply { offset(w, w) }, radius, radius, Path.Direction.CW) }
        outer.op(inner, Path.Op.DIFFERENCE)
        paint.color = if (pressed) shadow else rim
        canvas.drawPath(outer, paint)
    }

    companion object {
        const val WIDTH_UNITS = 720f
        private const val HIGHLIGHT_OFFSET = 3f
        private const val HIGHLIGHT_BLUR = 6f

        /** 網頁的模糊值換成 Android 的（網頁 sigma＝值/2；Android sigma＝0.57735×值＋0.5）。 */
        internal fun blurRadius(cssBlur: Float): Float? = ((cssBlur / 2f - 0.5f) / 0.57735f).takeIf { it > 0f }

        /** 從配色讀出浮雕設定；少一個顏色就當作不是浮雕，不會畫一半。 */
        internal fun from(scheme: ColorScheme, parse: (String) -> Int?): Emboss? {
            fun color(key: String) = scheme[key]?.let(parse)
            return Emboss(
                base = color("keyboard_back_color") ?: return null,
                panel = color("key_back_color") ?: return null,
                highlight = color("emboss_highlight_color") ?: return null,
                shadow = color("emboss_shadow_color") ?: return null,
                rim = color("emboss_rim_color") ?: return null,
                corner = color("emboss_corner_color") ?: return null,
                shadowOffset = scheme["emboss_shadow_offset"]?.toFloatOrNull() ?: 3f,
                shadowBlur = scheme["emboss_shadow_blur"]?.toFloatOrNull() ?: 6f,
            )
        }

        private var generation = -1L
        private var cached: Emboss? = null

        /** 現在用的配色的浮雕設定；不是浮雕就是 null。 */
        val current: Emboss?
            get() {
                val now = ColorManager.colorGeneration
                if (generation != now) {
                    cached = from(ColorManager.activeColorScheme) { runCatching { ColorUtils.parseColor(it) }.getOrNull() }
                    generation = now
                }
                return cached
            }
    }
}

/** 候選列／工具列：鍵盤底色上面浮一塊圓角板子。影子先畫成一張圖，之後每次只貼圖。 */
class EmbossPanelDrawable(private val emboss: Emboss, private val radius: Float) : Drawable() {
    private var bitmap: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun draw(canvas: Canvas) {
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) return
        val image = bitmap?.takeIf { it.width == w && it.height == h } ?: render(w, h).also { bitmap = it }
        canvas.drawBitmap(image, bounds.left.toFloat(), bounds.top.toFloat(), paint)
    }

    private fun render(w: Int, h: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        val unit = w / Emboss.WIDTH_UNITS
        val canvas = Canvas(it)
        canvas.drawColor(emboss.base)
        val rect = RectF(6 * unit, 5 * unit, w - 6 * unit, h - 5 * unit)
        emboss.drawShadows(canvas, listOf(rect), radius, unit)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = emboss.panel }
        canvas.drawRoundRect(rect, radius, radius, fill)
        emboss.drawRim(canvas, rect, radius, unit, pressed = false, paint = fill)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
