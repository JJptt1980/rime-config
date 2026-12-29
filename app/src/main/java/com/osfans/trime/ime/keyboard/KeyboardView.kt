/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.FrameLayout
import androidx.core.view.children
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.theme.ColorManager
import com.osfans.trime.data.theme.Emboss
import com.osfans.trime.data.theme.Theme
import com.osfans.trime.ime.broadcast.EnterKeyDisplayDelegate
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.ime.popup.PopupDelegate

// TODO: move layout calculation responsibilities from Keyboard to KeyboardView using ConstraintLayout
@SuppressLint("ViewConstructor")
class KeyboardView(
    context: Context,
    private val theme: Theme,
    private val keyboard: Keyboard,
    val popup: PopupDelegate,
    val service: TrimeInputMethodService,
    private val keyboardActionListener: KeyboardActionListener,
    private val enterKeyDisplay: EnterKeyDisplayDelegate,
) : FrameLayout(context) {

    private val keys get() = keyboard.keys

    internal val labelEnter: String
        get() = enterKeyDisplay.keyLabel
    internal val keyTextSize = theme.style.keyTextSize
    internal val keyLongTextSize = theme.style.keyLongTextSize.takeIf { it > 0 } ?: keyTextSize
    internal val symbolTextSize = theme.style.symbolTextSize.takeIf { it > 0 } ?: keyTextSize
    internal val popupOnKeyPress by AppPrefs.defaultInstance().keyboard.popupOnKeyPress
    internal val hookShiftArrow: Boolean by AppPrefs.defaultInstance().keyboard.hookShiftArrow
    internal val hideKeySymbol: Boolean by AppPrefs.defaultInstance().keyboard.hideKeySymbol
    internal val hideKeyHint: Boolean by AppPrefs.defaultInstance().keyboard.hideKeyHint

    init {
        setWillNotDraw(false)
        buildKeyViews()
    }

    private fun buildKeyViews() {
        removeAllViews()

        keys.forEachIndexed { index, key ->
            val keyView = createKeyView(index, key)
            addView(keyView)
        }
    }

    private fun createKeyView(index: Int, key: Key): KeyView = KeyView(context, theme, key, keyboard, this, keyboardActionListener).apply {
        id = index

        val totalWidth = key.width + key.extraWidthLeft + key.extraWidthRight
        layoutParams = LayoutParams(totalWidth, key.height)

        translationX = (key.x - key.extraWidthLeft).toFloat()
        translationY = key.y.toFloat()

        setPadding(
            keyboard.horizontalGap / 2 + key.extraWidthLeft,
            keyboard.verticalGap / 2,
            keyboard.horizontalGap / 2 + key.extraWidthRight,
            keyboard.verticalGap / 2,
        )
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val fullWidth = keyboard.minWidth + paddingLeft + paddingRight
        val fullHeight = keyboard.height + paddingTop + paddingBottom

        val measuredWidth = minOf(
            MeasureSpec.getSize(widthMeasureSpec),
            fullWidth,
        )

        measureChildren(widthMeasureSpec, heightMeasureSpec)
        setMeasuredDimension(measuredWidth, fullHeight)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        embossShadows()?.let { canvas.drawBitmap(it, 0f, 0f, null) }
    }

    // 12-29 浮雕：所有鍵的影子畫成一張圖墊在鍵下面。大小或配色變了才重畫，打字時不重算
    private var shadowBitmap: Bitmap? = null
    private var shadowGeneration = -1L

    internal val embossUnit: Float
        get() = width / Emboss.WIDTH_UNITS

    private var keyFace: KeyFace? = null
    private var keyFaceWidth = -1

    /** 符號和小字自動排位的結果；大小沒變就不重算。沒開這個設定是 null，照原本的畫 */
    internal fun keyFace(): KeyFace? {
        if (!keyboard.keyFaceFit || width <= 0) return null
        if (keyFaceWidth != width) {
            keyFaceWidth = width
            keyFace = children.filterIsInstance<KeyView>().toList().let { views ->
                val letters = views.filter { it.isLetterFace }
                val centered = views.filter { it.isCenteredFace }
                letters.firstOrNull()?.fitFace(letters, embossUnit) ?: centered.firstOrNull()?.fitCenteredFace(centered, embossUnit)
            }
        }
        return keyFace
    }

    /** 空白鍵上的「語音」這種兩個字的，不跟著符號放大，不然會頂到鍵的上緣 */
    internal val wordSize: Float
        get() = children.filterIsInstance<KeyView>().firstOrNull { it.isLetterFace || it.isCenteredFace }?.faceTextSize?.times(WORD_RATIO) ?: Float.MAX_VALUE

    internal fun rowOf(key: Key): List<KeyView> = children.filterIsInstance<KeyView>().filter { it.key.y == key.y }.toList()

    private fun embossShadows(): Bitmap? {
        val emboss = Emboss.current
        if (emboss == null || width <= 0 || height <= 0) {
            shadowBitmap = null
            return null
        }
        shadowBitmap?.let {
            if (it.width == width && it.height == height && shadowGeneration == ColorManager.colorGeneration) return it
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            children.filterIsInstance<KeyView>()
                .mapNotNull { key -> key.embossRect()?.let { key.embossRadius to it } }
                .groupBy({ it.first }, { it.second })
                .forEach { (radius, rects) -> emboss.drawShadows(canvas, rects, radius, embossUnit) }
            shadowBitmap = bitmap
            shadowGeneration = ColorManager.colorGeneration
        }
    }

    fun invalidateAllKeys() {
        if (shadowGeneration != ColorManager.colorGeneration) invalidate()
        children.forEach { it.invalidate() }
    }

    fun invalidateKeyByIndex(index: Int) {
        getChildAt(index)?.invalidate()
    }

    val isCapsOn: Boolean
        get() = keyboard.mShiftKey?.isOn == true

    fun onDetach() {
        popup.dismissAll()
    }

    private companion object {
        const val WORD_RATIO = 0.45f
    }
}
