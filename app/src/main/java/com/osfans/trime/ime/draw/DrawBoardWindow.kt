/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.draw

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.osfans.trime.R
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.ime.keyboard.KeyboardWindow
import com.osfans.trime.ime.window.BoardWindow
import com.osfans.trime.ime.window.BoardWindowManager
import org.kodein.di.DI
import org.kodein.di.instance
import splitties.dimensions.dp
import timber.log.Timber
import java.io.File

/** 畫板（12-30 使用者：「做一個按鈕，就是畫板…畫畫就會輸出一張圖」）：畫完按送出，圖直接放進聊天。 */
class DrawBoardWindow(di: DI) : BoardWindow.BarBoardWindow(di) {
    private val service: TrimeInputMethodService by instance()
    private val windowManager: BoardWindowManager by instance()
    private val scope: ThemeScope by instance()
    private val sketch = Sketch()
    private lateinit var pad: PadView
    private val labels = mutableListOf<TextView>()

    override fun onCreateView(): View = PadView(context).also { pad = it }

    override fun onCreateBarView(): View = LinearLayout(context).apply {
        listOf(
            R.string.draw_undo to {
                sketch.undo()
                pad.invalidate()
            },
            R.string.draw_clear to {
                sketch.clear()
                pad.invalidate()
            },
            R.string.draw_send to { send() },
        ).forEach { (text, action) ->
            val label = TextView(context).apply {
                setText(text)
                textSize = 17f
                includeFontPadding = false
                maxLines = 1
                gravity = Gravity.CENTER
                setTextColor(scope.colors.keyTextColor)
                setOnClickListener { action() }
            }
            labels += label
            addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    override fun onAttached() {}

    override fun onDetached() {}

    override fun refreshColors() {
        labels.forEach { it.setTextColor(scope.colors.keyTextColor) }
        if (::pad.isInitialized) pad.invalidate()
    }

    private fun send() {
        val uri = runCatching { export() }.onFailure { Timber.e(it, "畫板存圖失敗") }.getOrElse {
            toast(R.string.draw_failed)
            return
        }
        if (uri == null) {
            toast(R.string.draw_empty)
            return
        }
        if (!putInChat(uri)) {
            // 這個輸入框不收圖：放剪貼簿，讓他自己貼
            val clip = ClipData.newUri(service.contentResolver, CLIP_LABEL, uri)
            service.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
            toast(R.string.draw_copied)
        }
        sketch.clear()
        pad.invalidate()
        windowManager.attachWindow(KeyboardWindow)
    }

    private fun putInChat(uri: Uri): Boolean {
        val ic = service.currentInputConnection ?: return false
        val info = service.currentInputEditorInfo ?: return false
        if (!Sketch.acceptsPng(EditorInfoCompat.getContentMimeTypes(info))) return false
        val content = InputContentInfoCompat(uri, ClipDescription(CLIP_LABEL, arrayOf(PNG)), null)
        return InputConnectionCompat.commitContent(ic, info, content, InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)
    }

    /** 白底黑線的 PNG，跟鍵盤黑白版無關，貼到哪都看得清楚 */
    private fun export(): Uri? {
        val box = sketch.box(context.dp(20).toFloat()) ?: return null
        val bitmap = Bitmap.createBitmap(box.width, box.height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            translate(-box.left.toFloat(), -box.top.toFloat())
            pad.drawInk(this, Color.BLACK)
        }
        val dir = File(service.cacheDir, "draw").apply { mkdirs() }
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(KEEP - 1)?.forEach { it.delete() }
        val file = File(dir, "draw-${System.currentTimeMillis()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return FileProvider.getUriForFile(service, "${service.packageName}.fileprovider", file)
    }

    private fun toast(text: Int) = Toast.makeText(service, text, Toast.LENGTH_SHORT).show()

    private inner class PadView(context: Context) : View(context) {
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = context.dp(5).toFloat()
        }
        private val path = Path()

        fun drawInk(canvas: Canvas, color: Int) {
            ink.color = color
            sketch.strokes.forEach { line ->
                path.rewind()
                path.moveTo(line[0], line[1])
                if (line.size == 2) path.lineTo(line[0] + 0.1f, line[1])
                for (i in 2 until line.size step 2) path.lineTo(line[i], line[i + 1])
                canvas.drawPath(path, ink)
            }
        }

        override fun onDraw(canvas: Canvas) = drawInk(canvas, scope.colors.keyTextColor)

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    sketch.start(e.x, e.y)
                }

                MotionEvent.ACTION_MOVE -> {
                    for (i in 0 until e.historySize) sketch.move(e.getHistoricalX(i), e.getHistoricalY(i))
                    sketch.move(e.x, e.y)
                }

                else -> return true
            }
            invalidate()
            return true
        }
    }

    companion object {
        /** 剪貼簿紀錄看到這個名字就跳過：網址當文字存沒有用，也不該同步到 Mac */
        const val CLIP_LABEL = "jj-draw"
        private const val PNG = "image/png"
        private const val KEEP = 10
    }
}
