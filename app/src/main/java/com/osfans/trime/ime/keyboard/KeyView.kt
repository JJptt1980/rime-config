/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.core.graphics.withTranslation
import com.mikepenz.iconics.IconicsDrawable
import com.mikepenz.iconics.utils.sizeDp
import com.osfans.trime.R
import com.osfans.trime.data.theme.Emboss
import com.osfans.trime.data.theme.Theme
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.ime.popup.PopupAction
import com.osfans.trime.ime.popup.PopupDelegate
import com.osfans.trime.util.sp
import splitties.dimensions.dp
import timber.log.Timber
import kotlin.math.min
import kotlin.math.roundToInt

@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class KeyView(
    context: Context,
    private val theme: Theme,
    internal val key: Key,
    private val keyboard: Keyboard,
    private val keyboardView: KeyboardView,
    private val keyboardActionListener: KeyboardActionListener,
) : GestureFrame(context) {

    private val service: TrimeInputMethodService
        get() = keyboardView.service

    private val popup: PopupDelegate
        get() = keyboardView.popup

    private val deletedTextBuffer = ArrayDeque<String>()

    private var keyPressed = false
    override fun isPressed(): Boolean = keyPressed

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    private var cachedIcon: Drawable? = null
    private var cachedIconName: String? = null

    private val cachedLocation = intArrayOf(0, 0)
    private val cachedBounds = Rect()
    private var boundsValid = false

    val bounds: Rect
        get() = cachedBounds.also {
            if (!boundsValid) updateBounds()
        }

    fun updateBounds() {
        val (x, y) = cachedLocation.also { getLocationInWindow(it) }
        cachedBounds.set(x + key.extraWidthLeft, y, x + width - key.extraWidthRight, y + height)
        boundsValid = true
    }

    init {
        setWillNotDraw(false)
        isRepeatable = key.click?.isRepeatable ?: false
        isSlideCursor = key.click?.isSlideCursor ?: false
        isSlideDelete = key.click?.isSlideDelete ?: false
        hasLongPress = key.hasAction(KeyBehavior.LONG_CLICK)
        hasDouble = key.hasAction(KeyBehavior.DOUBLE_CLICK)
        hasLazyDouble = key.hasAction(KeyBehavior.LAZY_DOUBLE_CLICK)
        hasPopup = key.popup.isNotEmpty()

        onPress = {
            if (keyboard.firstPressedKeyIndex == -1) keyboard.firstPressedKeyIndex = id
            setPressedState(true)
            key.getCode(KeyBehavior.CLICK).let { keyboardActionListener.onPress(it) }
            showPopupPreview()
        }

        onRelease = { behavior, isFromLongPress ->
            Timber.d("KeyView release: label=${key.getLabel()}, behavior=$behavior, fromLongPress=$isFromLongPress")
            val longAct = if (isFromLongPress) key.getAction(KeyBehavior.LONG_CLICK) else null
            if (longAct?.code == KeyEvent.KEYCODE_VOICE_ASSIST && MacVoice.isRecording) {
                // 12-11 長按空白鍵講話：放開就送出（上面🎤是點一下開始、再點一下結束）
                processKeyAction(longAct, KeyBehavior.LONG_CLICK)
                setPressedState(false)
            } else if (isFromLongPress) {
                if (hasPopup) {
                    val triggerAction = PopupAction.TriggerAction(id)
                    popup.listener.onPopupAction(triggerAction)
                    triggerAction.outAction?.let { action ->
                        keyboardActionListener.onAction(theme.resolveAction(action))
                        dismissPopupPreview()
                    }
                    setPressedState(false)
                } else if (isRepeatable) {
                    key.getAction(KeyBehavior.CLICK)?.let { processKeyAction(it, KeyBehavior.CLICK) }
                }
            } else {
                when (behavior) {
                    KeyBehavior.CLICK -> {
                        val pressedIdx = keyboard.firstPressedKeyIndex
                        val actionBehavior = if (pressedIdx != -1 && pressedIdx != id) KeyBehavior.COMBO else behavior
                        key.getAction(actionBehavior)?.let { processKeyAction(it, actionBehavior) }
                    }

                    KeyBehavior.DOUBLE_CLICK, KeyBehavior.LAZY_DOUBLE_CLICK,
                    KeyBehavior.SWIPE_UP, KeyBehavior.SWIPE_DOWN, KeyBehavior.SWIPE_LEFT, KeyBehavior.SWIPE_RIGHT,
                    ->
                        key.getAction(behavior)?.let { processKeyAction(it, behavior) }

                    else -> {}
                }

                setPressedState(false)
                dismissPopupPreview()
            }
            if (keyboard.firstPressedKeyIndex == id) keyboard.firstPressedKeyIndex = -1
        }

        onSwipe = { direction ->
            setPressedState(true)
            showPopupPreview(direction)
        }

        onSlide = { delta, _, _ ->
            if (isSlideCursor) {
                when {
                    delta > 0 -> keyboardActionListener.onAction(theme.resolveAction("Right"))
                    delta < 0 -> keyboardActionListener.onAction(theme.resolveAction("Left"))
                }
            } else if (isSlideDelete) {
                val ic = service.currentInputConnection
                when {
                    delta < 0 -> {
                        val beforeText = ic.getTextBeforeCursor(1, 0) ?: ""
                        if (beforeText.isNotEmpty()) {
                            deletedTextBuffer.addFirst(beforeText.toString())
                            ic.deleteSurroundingText(1, 0)
                        }
                    }

                    delta > 0 -> {
                        if (deletedTextBuffer.isNotEmpty()) {
                            ic.commitText(deletedTextBuffer.removeFirst(), 1)
                        }
                    }
                }
            }
        }

        onLongClick = {
            if (key.popup.isNotEmpty()) {
                dismissPopupPreview()
                showPopupKeyboard()
            } else if (hasLongPress) {
                key.getAction(KeyBehavior.LONG_CLICK)?.let {
                    processKeyAction(it, KeyBehavior.LONG_CLICK)
                    setPressedState(false)
                    dismissPopupPreview()
                }
            }
        }

        onMove = { x, y, isLongPress ->
            if (isLongPress && hasPopup) {
                popup.listener.onPopupAction(PopupAction.ChangeFocusAction(id, x, y))
            }
        }

        onCancel = {
            deletedTextBuffer.clear()
            setPressedState(false)
            dismissPopupPreview()
        }
    }

    fun setPressedState(pressed: Boolean) {
        if (keyPressed != pressed) {
            keyPressed = pressed
            if (pressed) {
                key.onPressed()
            } else {
                key.onReleased()
            }
            invalidate()
        }
    }

    private fun processKeyAction(action: KeyAction, behavior: KeyBehavior) {
        Timber.d("processKeyAction: label=${key.getLabel()}, code=${action.code}, type=$behavior")

        if (action.isModifierKey) {
            keyboard.clickModifierKey(
                action.isShiftLock xor (behavior == KeyBehavior.LONG_CLICK),
                action.modifierKeyOnMask,
            )
            keyboardView.invalidateAllKeys()
            return
        }

        keyboardActionListener.onAction(action)

        val hookArrow = if (keyboardView.hookShiftArrow) {
            when (action.code) {
                in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT -> true
                KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_MOVE_END -> true
                else -> false
            }
        } else {
            false
        }

        if (!hookArrow) {
            if (keyboard.refreshModifier()) {
                keyboardView.invalidateAllKeys()
            }
        }
    }

    private fun showPopupKeyboard() {
        val popupKeys = key.popup
        if (popupKeys.isEmpty()) return

        popup.listener.onPopupAction(
            PopupAction.ShowKeyboardAction(id, popupKeys, bounds),
        )
    }

    private fun showPopupPreview(behavior: KeyBehavior = KeyBehavior.CLICK) {
        if (!keyboardView.popupOnKeyPress) return
        key.getPreviewText(behavior).takeIf { it.isNotEmpty() }?.let { previewText ->
            val context = if (previewText.isIconFont) {
                previewText
            } else {
                String(Character.toChars(previewText.codePointAt(0)))
            }
            popup.listener.onPopupAction(PopupAction.PreviewAction(id, context, bounds))
        }
    }

    private fun dismissPopupPreview() {
        popup.listener.onPopupAction(
            PopupAction.DismissAction(id),
        )
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalWidth = key.width + key.extraWidthLeft + key.extraWidthRight
        val desiredWidth = totalWidth + paddingLeft + paddingRight
        val desiredHeight = key.height + paddingTop + paddingBottom

        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec),
        )
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        boundsValid = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        drawBackground(canvas, key)

        val label = key.getLabel().let {
            if (it == "enter_labels") keyboardView.labelEnter else it
        }

        if (label.isNotEmpty()) {
            drawLabel(canvas, label)
        }

        val symbol = key.symbolLabel
        // 12-14 英文鍵盤：上方小字跟長按符號一樣時，只畫右上角橘色那個，不重複
        val cornerText = key.longClick?.takeIf { !it.isFunctional }?.getLabel(keyboard)
        if (symbol.isNotEmpty() && symbol.trim() != cornerText?.trim()) {
            drawSymbol(canvas, symbol)
        }

        val hint = key.hint
        if (hint.isNotEmpty()) {
            val face = keyboardView.keyFace()?.takeIf { isLetterFace }
            if (face != null) drawFittedHint(canvas, hint, face) else drawSymbol(canvas, hint, isTop = false)
        }

        // 12-11 長按符號畫在右上角，用不同顏色（試做版）
        key.longClick?.takeIf { !it.isFunctional }?.getLabel(keyboard)
            ?.takeIf { it.isNotBlank() && it.length <= 2 }
            ?.let { drawCorner(canvas, it) }
    }

    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }

    /** 量字的邊界用：字級 1000 量一次，換算成字級 1 */
    private val glyphs = object : KeyFace.Glyphs {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 1000f }
        private val box = Rect()
        private fun paintFor(text: String) = p.apply { typeface = if (text.length == 1 && text[0] in 'a'..'z') theme.fonts.key else theme.fonts.symbol }

        override fun ink(text: String): KeyFace.Ink {
            paintFor(text).getTextBounds(text, 0, text.length, box)
            return KeyFace.Ink(box.left / 1000f, box.top / 1000f, box.right / 1000f, box.bottom / 1000f)
        }

        override fun tail(text: String): KeyFace.Ink? {
            val path = Path()
            paintFor(text).getTextPath(text, 0, text.length, 0f, 0f, path)
            val below = Path().apply { addRect(-1000f, KeyFace.TAIL_MIN * 1000, 3000f, 1000f, Path.Direction.CW) }
            if (!path.op(below, Path.Op.INTERSECT) || path.isEmpty) return null
            val b = RectF().also { path.computeBounds(it, true) }
            return KeyFace.Ink(b.left / 1000f, b.top / 1000f, b.right / 1000f, b.bottom / 1000f)
        }

        override fun advance(text: String) = paintFor(text).measureText(text) / 1000f

        override val centerToBaseline: Float
            get() = paintFor("a").fontMetrics.let { -(it.ascent + it.descent) / 2000f }
    }

    /** 字母鍵才參加自動排位；shift、空白、標點照原本的 */
    internal val isLetterFace: Boolean
        get() = key.width > 0 && baseLetter != null

    private val baseLetter: String?
        get() = key.faceText.lowercase().takeIf { it.length == 1 && it[0] in 'a'..'z' }

    /** 注音字、數字頁的 / - +：上面有符號的單一個字 */
    internal val isCenteredFace: Boolean
        get() = key.width > 0 && key.faceText.length == 1 && key.faceText !in BOTTOM_ROW && baseLetter == null && cornerLabel.isNotEmpty()

    internal fun fitCenteredFace(views: List<KeyView>, unit: Float): KeyFace? = KeyFace.fitCentered(
        glyphs,
        views.map { KeyFace.Cell(it.faceRect().width(), it.key.faceText, it.cornerLabel, "") },
        faceRect().height(),
        faceTextSize,
        unit,
    )

    internal val faceTextSize: Float
        get() = sp(key.keyTextSize.takeIf { it > 0 } ?: keyboardView.keyTextSize)

    private val cornerLabel: String
        get() = key.longClick?.takeIf { !it.isFunctional }?.getLabel(keyboard)?.takeIf { it.isNotBlank() && it.length <= 2 }.orEmpty()

    internal fun fitFace(views: List<KeyView>, unit: Float): KeyFace? = KeyFace.fit(
        glyphs,
        views.map { KeyFace.Cell(it.faceRect().width(), it.baseLetter!!, it.cornerLabel, it.key.hint) },
        faceRect().height(),
        faceTextSize,
        sp(if (key.isPressed) key.keyTextOffsetY - key.keyPressOffsetY else key.keyTextOffsetY),
        unit,
    )

    private fun drawFittedHint(canvas: Canvas, hint: String, face: KeyFace) {
        if (keyboardView.hideKeyHint || hint.isBlank()) return
        val squeeze = face.hintSqueeze(glyphs, hint, faceRect().width())
        symbolPaint.apply {
            color = key.getSymbolColor()
            textSize = face.hintSize
            typeface = theme.fonts.symbol
            textScaleX = KeyFace.HINT_SCALE_X * squeeze
            textAlign = Paint.Align.LEFT
        }
        val shift = baseLetter?.let { face.hintShift(glyphs, it, hint, faceTextSize) } ?: 0f
        var x = faceRect().centerX() + shift - KeyFace.hintWidth(glyphs, hint) * face.hintSize * squeeze / 2
        KeyFace.hintParts(hint).forEach {
            canvas.drawText(it, x, paddingTop + face.hintBaseline, symbolPaint)
            x += symbolPaint.measureText(it) + KeyFace.hintGap(glyphs) * face.hintSize * squeeze
        }
        symbolPaint.textScaleX = 1f
        symbolPaint.textAlign = Paint.Align.CENTER
    }

    /** 01-01 使用者：長按中英鍵切到別的輸入法，「放一個橘色的地球…一樣的高度，一樣的大小」。字型沒有地球，用圖示畫在跟其他長按符號同一條線、同一個外框 */
    private fun drawCornerGlobe(canvas: Canvas, face: KeyFace) {
        val icon = globe ?: IconicsDrawable(context, "cmd_web").also { globe = it }
        icon.colorFilter = PorterDuffColorFilter(Emboss.current?.corner ?: 0xFFE67E22.toInt(), PorterDuff.Mode.SRC_IN)
        val half = KeyFace.globeSize(face.symbolSize) / 2
        val x = faceRect().centerX()
        val y = paddingTop + face.symbolCenterY
        icon.setBounds((x - half).roundToInt(), (y - half).roundToInt(), (x + half).roundToInt(), (y + half).roundToInt())
        icon.draw(canvas)
    }

    private var globe: IconicsDrawable? = null

    private fun drawFittedCorner(canvas: Canvas, text: String, face: KeyFace) {
        if (text == GLOBE) return drawCornerGlobe(canvas, face)
        val ink = glyphs.ink(text)
        val size = if (text.length == 1) face.symbolSize * KeyFace.symbolScale(ink) else min(face.symbolSize, keyboardView.wordSize)
        cornerPaint.color = Emboss.current?.corner ?: 0xFFE67E22.toInt()
        cornerPaint.textSize = size
        cornerPaint.typeface = theme.fonts.symbol
        cornerPaint.textAlign = Paint.Align.LEFT
        val x = faceRect().centerX() - (ink.left + ink.right) / 2 * size
        val y = paddingTop + face.symbolCenterY - (ink.top + ink.bottom) / 2 * size
        canvas.drawText(text, x, y, cornerPaint)
        cornerPaint.textAlign = Paint.Align.RIGHT
    }

    private fun drawCorner(canvas: Canvas, text: String) {
        keyboardView.keyFace()?.let { return drawFittedCorner(canvas, text, it) }
        cornerPaint.color = Emboss.current?.corner ?: 0xFFE67E22.toInt()
        cornerPaint.textSize = sp(10f)
        cornerPaint.typeface = theme.fonts.symbol
        val x = width - paddingRight - sp(3f)
        val y = paddingTop - cornerPaint.fontMetrics.top + sp(1f)
        canvas.drawText(text, x, y, cornerPaint)
    }

    private fun drawBackground(canvas: Canvas, k: Key) {
        val bg = k.getBackgroundDrawable() ?: return

        if (bg is GradientDrawable) {
            k.roundCorner.takeIf { it > 0f }?.let { bg.cornerRadius = dp(it) }
            k.keyBorder.takeIf { it > 0 }?.let { bg.setStroke(dp(it), k.getBorderColor()) }
        }

        bg.setBounds(
            paddingLeft,
            paddingTop,
            width - paddingRight,
            height - paddingBottom,
        )
        bg.draw(canvas)

        drawGlaze(canvas, k, bg)

        // 12-29 浮雕：影子由 KeyboardView 先畫在底下，這裡只畫鍵面內側的細邊
        if (bg is GradientDrawable) {
            Emboss.current?.drawRim(canvas, faceRect(), dp(k.roundCorner), keyboardView.embossUnit, k.isPressed, rimPaint)
        }
    }

    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glazePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glazeFor: Pair<Emboss, RectF>? = null

    /** 陶瓷的明暗漸層；按下去、Shift 鎖定那種換了底色的鍵維持單色，才看得出狀態 */
    private fun drawGlaze(canvas: Canvas, k: Key, bg: Drawable) {
        val emboss = Emboss.current?.takeIf { it.glaze != null } ?: return
        if (k.isPressed || (bg as? GradientDrawable)?.color?.defaultColor != emboss.panel) return
        val rect = faceRect()
        if (glazeFor != emboss to rect) {
            glazePaint.shader = emboss.faceShader(rect)
            glazeFor = emboss to rect
        }
        canvas.drawRoundRect(rect, dp(k.roundCorner), dp(k.roundCorner), glazePaint)
    }

    private fun raised(paint: Paint, draw: () -> Unit) = Emboss.current?.drawRaisedText(paint, keyboardView.embossUnit, draw) ?: draw()

    /** 鍵面（扣掉四周空隙）在這個 View 裡的位置。 */
    private fun faceRect() = RectF(
        paddingLeft.toFloat(),
        paddingTop.toFloat(),
        (width - paddingRight).toFloat(),
        (height - paddingBottom).toFloat(),
    )

    /** 給 KeyboardView 畫影子用：鍵面在整個鍵盤裡的位置；沒有底色的鍵不畫。 */
    internal fun embossRect(): RectF? = if (key.getBackgroundDrawable() is GradientDrawable) faceRect().apply { offset(x, y) } else null

    internal val embossRadius: Float
        get() = dp(key.roundCorner)

    /** 12-29 使用者：像 Mac 的「中/英」兩字一樣大；正在用的那個深色，另一個淡色 */
    private fun drawModeLabel(canvas: Canvas, centerX: Float, y: Float) {
        val active = if (keyboard.asciiMode) MODE_LABEL.lastIndex else 0
        var x = centerX - textPaint.measureText(MODE_LABEL) / 2
        val alpha = textPaint.alpha
        textPaint.textAlign = Paint.Align.LEFT
        MODE_LABEL.forEachIndexed { i, c ->
            textPaint.alpha = if (i == active) alpha else alpha * 2 / 5
            raised(textPaint) { canvas.drawText(c.toString(), x, y, textPaint) }
            x += textPaint.measureText(c.toString())
        }
        textPaint.alpha = alpha
        textPaint.textAlign = Paint.Align.CENTER
    }

    private val labelBounds = Rect()

    private fun drawLabel(canvas: Canvas, label: String) {
        val textColor = key.getTextColor()
        val textSize = sp(key.keyTextSize.takeIf { it > 0 } ?: if (label.length > 1 && !label.isIconFont) keyboardView.keyLongTextSize else keyboardView.keyTextSize)

        if (label.isIconFont) {
            drawIcon(canvas, label, textSize.toInt(), textColor, key.keyTextOffsetX, key.keyTextOffsetY)
        } else {
            textPaint.apply {
                color = textColor
                this.textSize = textSize
                typeface = theme.fonts.key
                clearShadowLayer()
            }

            val centerX = (width - paddingLeft - paddingRight) / 2f + paddingLeft
            val centerY = (height - paddingTop - paddingBottom) / 2f + paddingTop
            val fontMetrics = textPaint.fontMetrics
            val adjustmentY = -(fontMetrics.ascent + fontMetrics.descent) / 2f

            val face = keyboardView.keyFace()?.takeIf { isLetterFace }
            var y = if (face != null) paddingTop + face.letterBaseline + (if (key.isPressed) sp(key.keyPressOffsetY) else 0f) else centerY + adjustmentY + sp(key.keyTextOffsetY)
            var shiftX = 0f
            if (keyboard.keyFaceFit) {
                textPaint.getTextBounds(label, 0, label.length, labelBounds)
                shiftX = KeyFace.centerShift(textPaint.measureText(label), labelBounds.left.toFloat(), labelBounds.right.toFloat())
                val faceCenter = keyboardView.keyFace()?.letterCenterY?.takeIf { isCenteredFace }
                val digit = label.length == 1 && label[0] in '0'..'9'
                // 數字用同一個字的高度置中，十個才會在同一條底線
                if (digit) textPaint.getTextBounds("1", 0, 1, labelBounds)
                if (faceCenter != null || digit || label.length > 1 || KeyFace.isCenteredPunctuation(label)) {
                    y = (faceCenter?.let { paddingTop + it } ?: centerY) - labelBounds.exactCenterY() + if (key.isPressed) sp(key.keyPressOffsetY) else 0f
                }
            }
            val x = centerX + shiftX + sp(key.keyTextOffsetX)
            if (label == MODE_LABEL) drawModeLabel(canvas, x, y) else raised(textPaint) { canvas.drawText(label, x, y, textPaint) }
        }
    }

    private fun drawIcon(
        canvas: Canvas,
        iconName: String,
        size: Int,
        color: Int,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        isTop: Boolean? = null,
    ) {
        val halfSize = size / 2

        val cmdName = iconName.toIconName()
        val icon = if (cachedIconName == cmdName) {
            cachedIcon!!
        } else {
            // 12-29 使用者：Enter、退格、Shift 要像 Mac 鍵盤的圓角細線
            val lineIcon = LINE_ICONS[cmdName]?.takeIf { keyboard.keyFaceFit }
            val icon = if (lineIcon != null) {
                ContextCompat.getDrawable(context, lineIcon.res)!!.mutate()
            } else {
                IconicsDrawable(context, cmdName).apply { sizeDp = size }
            }
            icon.also {
                cachedIcon = it
                cachedIconName = cmdName
            }
        }

        icon.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        LINE_ICONS[cmdName]?.takeIf { keyboard.keyFaceFit && isTop == null }?.let { return drawLineIcon(canvas, icon, it.ink, size.toFloat()) }

        val centerX = (width - paddingLeft - paddingRight) / 2f + paddingLeft + sp(offsetX)

        val centerY = when (isTop) {
            true -> paddingTop + halfSize + sp(offsetY)
            false -> height - paddingBottom - size + sp(offsetY)
            null -> (height - paddingTop - paddingBottom) / 2f + paddingTop + sp(offsetY)
        }

        icon.setBounds(
            (centerX - halfSize).toInt(),
            (centerY - halfSize).toInt(),
            (centerX + halfSize).toInt(),
            (centerY + halfSize).toInt(),
        )
        icon.draw(canvas)
    }

    /** 12-30 使用者「黑色字對齊」：圖示跟同一排的字在同一條線；有字母的那排，跟 b 一樣高、同一條底線 */
    private fun drawLineIcon(canvas: Canvas, icon: Drawable, ink: KeyFace.IconInk, size: Float) {
        val face = keyboardView.keyFace()
        val row = keyboardView.rowOf(key)
        val centerY = (height - paddingTop - paddingBottom) / 2f + paddingTop
        val (box, top) = if (face != null && face.letterCenterY == null && row.any { it.isLetterFace }) {
            val baseline = paddingTop + face.letterBaseline
            ink.fitBetween(baseline + glyphs.ink("b").top * row.first { it.isLetterFace }.faceTextSize, baseline)
        } else {
            val center = face?.letterCenterY?.takeIf { row.any { it.isCenteredFace } }?.let { paddingTop + it } ?: centerY
            size to ink.centerAt(center, size)
        }
        val left = (width - paddingLeft - paddingRight) / 2f + paddingLeft - box / 2
        icon.setBounds(left.roundToInt(), top.roundToInt(), (left + box).roundToInt(), (top + box).roundToInt())
        Emboss.current?.glaze?.let {
            val d = Emboss.TEXT_RELIEF * keyboardView.embossUnit
            val ink = icon.colorFilter
            for ((offset, color) in listOf(-d to it.textLight, d to it.textShadow)) {
                icon.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
                canvas.withTranslation(offset, offset) { icon.draw(this) }
            }
            icon.colorFilter = ink
        }
        icon.draw(canvas)
    }

    private fun drawSymbol(canvas: Canvas, text: String, isTop: Boolean = true) {
        if (isTop && keyboardView.hideKeySymbol) return
        if (!isTop && keyboardView.hideKeyHint) return

        val textColor = key.getSymbolColor()
        val textSize = sp(key.symbolTextSize.takeIf { it > 0f } ?: keyboardView.symbolTextSize)
        val offsetX = if (isTop) key.keySymbolOffsetX else key.keyHintOffsetX
        val offsetY = if (isTop) key.keySymbolOffsetY else key.keyHintOffsetY

        if (text.isIconFont) {
            drawIcon(canvas, text, textSize.toInt(), textColor, offsetX, offsetY, isTop)
        } else {
            symbolPaint.apply {
                color = textColor
                this.textSize = textSize
                typeface = theme.fonts.symbol
            }

            val lines = text.split("\n")
            val fontMetrics = symbolPaint.fontMetrics
            val lineHeight = fontMetrics.descent - fontMetrics.ascent
            val totalHeight = lineHeight * lines.size

            val centerX = (width - paddingLeft - paddingRight) / 2f + paddingLeft + sp(offsetX)
            val startY = if (isTop) {
                paddingTop - fontMetrics.top + sp(offsetY) - (totalHeight - lineHeight) / 2
            } else {
                height - paddingBottom - fontMetrics.bottom + sp(offsetY) - (totalHeight - lineHeight) / 2
            }

            for (i in lines.indices) {
                val lineY = startY + lineHeight * i
                canvas.drawText(lines[i], centerX, lineY, symbolPaint)
            }
        }
    }

    private companion object {
        const val MODE_LABEL = "中/英"
        const val GLOBE = "🌐"

        /** 底排的標點跟 123、↵ 一起放鍵的正中間，不跟注音字排 */
        const val BOTTOM_ROW = "，。"

        class LineIcon(val res: Int, val ink: KeyFace.IconInk)

        /** 筆畫上下緣＝圖檔裡的線條加上半條線寬；換圖要一起改 */
        val LINE_ICONS = mapOf(
            "cmd_keyboard_return" to LineIcon(R.drawable.ic_key_return_line, KeyFace.IconInk(5.2f, 18.8f)),
            "cmd_backspace_outline" to LineIcon(R.drawable.ic_key_backspace_line, KeyFace.IconInk(4.2f, 19.8f)),
            "cmd_apple_keyboard_shift" to LineIcon(R.drawable.ic_key_shift_line, KeyFace.IconInk(2.6f, 20.8f)),
        )
    }
}
