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
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import com.osfans.trime.util.ColorUtils
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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
    val shadowOffsetY: Float = shadowOffset,
    val highlightOffset: Float = HIGHLIGHT_OFFSET,
    val highlightBlur: Float = HIGHLIGHT_BLUR,
    /** 12-30 使用者「更陶瓷浮雕質感」，範例是他理財 App 的月曆（Relief.kt、calendar.js）：鍵面由亮到暗、字也微微凸起；null＝平的 */
    val glaze: Glaze? = null,
) {
    /** [faceEnd]＝鍵面右下的顏色（左上用 [panel]）；字的左上亮邊、右下暗影 */
    data class Glaze(val faceEnd: Int, val textLight: Int, val textShadow: Int)

    /** 網頁 linear-gradient(145deg) 的畫法 */
    fun faceShader(rect: RectF): Shader? = glaze?.let {
        val angle = Math.toRadians(145.0)
        val dx = sin(angle).toFloat()
        val dy = -cos(angle).toFloat()
        val half = (rect.width() * abs(dx) + rect.height() * abs(dy)) / 2
        LinearGradient(
            rect.centerX() - dx * half,
            rect.centerY() - dy * half,
            rect.centerX() + dx * half,
            rect.centerY() + dy * half,
            panel,
            it.faceEnd,
            Shader.TileMode.CLAMP,
        )
    }

    /** 字的浮雕：先畫左上亮邊，再畫右下暗影和字本身。半透明的字不畫，疊兩次會變深。 */
    fun drawRaisedText(paint: Paint, unit: Float, draw: () -> Unit) {
        val g = glaze?.takeIf { paint.alpha == 255 } ?: return draw()
        val d = TEXT_RELIEF * unit
        paint.setShadowLayer(blurRadius(d) ?: MIN_BLUR, -d, -d, g.textLight)
        draw()
        paint.setShadowLayer(blurRadius(d * 2) ?: MIN_BLUR, d, d, g.textShadow)
        draw()
        paint.clearShadowLayer()
    }

    /** 凸起來的影子：左上亮、右下暗。[unit] 是 1/720 寬。 */
    fun drawShadows(canvas: Canvas, rects: List<RectF>, radius: Float, unit: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun pass(color: Int, dx: Float, dy: Float, blur: Float) {
            paint.color = color
            paint.maskFilter = blurRadius(blur * unit)?.let { BlurMaskFilter(it, BlurMaskFilter.Blur.NORMAL) }
            rects.forEach { r ->
                canvas.drawRoundRect(RectF(r).apply { offset(dx * unit, dy * unit) }, radius, radius, paint)
            }
        }
        pass(shadow, shadowOffset, shadowOffsetY, shadowBlur)
        pass(highlight, -highlightOffset, -highlightOffset, highlightBlur)
    }

    /** 內側一條細邊：平常在左上（凸），按下去改成暗色（凹）。 */
    fun drawRim(canvas: Canvas, rect: RectF, radius: Float, unit: Float, pressed: Boolean, paint: Paint) {
        val top = glaze != null && !pressed // 陶瓷：只有上緣一條亮邊
        val w = maxOf(
            1f,
            if (top) {
                unit * RIM
            } else if (pressed) {
                unit * 2
            } else {
                unit
            },
        )
        val outer = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val inner = Path().apply { addRoundRect(RectF(rect).apply { offset(if (top) 0f else w, w) }, radius, radius, Path.Direction.CW) }
        outer.op(inner, Path.Op.DIFFERENCE)
        paint.color = if (pressed) shadow else rim
        canvas.drawPath(outer, paint)
    }

    companion object {
        const val WIDTH_UNITS = 720f

        /** 月曆的 1 點（手機寬約 410 點）換成 1/720 寬 */
        private const val RIM = 1.75f

        /** 字小，浮雕照月曆原樣會糊，Muse 審過改淡 */
        const val TEXT_RELIEF = 1f
        private const val MIN_BLUR = 0.1f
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
                shadowOffsetY = (scheme["emboss_shadow_offset_y"] ?: scheme["emboss_shadow_offset"])?.toFloatOrNull() ?: 3f,
                highlightOffset = scheme["emboss_highlight_offset"]?.toFloatOrNull() ?: HIGHLIGHT_OFFSET,
                highlightBlur = scheme["emboss_highlight_blur"]?.toFloatOrNull() ?: HIGHLIGHT_BLUR,
                glaze = color("emboss_face_end_color")?.let { end ->
                    Glaze(end, color("emboss_text_light_color") ?: return@let null, color("emboss_text_shadow_color") ?: return@let null)
                },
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
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emboss.panel
            shader = emboss.faceShader(rect)
        }
        canvas.drawRoundRect(rect, radius, radius, fill)
        fill.shader = null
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
