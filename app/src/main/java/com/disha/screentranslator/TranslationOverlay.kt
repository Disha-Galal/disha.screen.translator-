// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.text.*
import android.view.*
import android.view.WindowManager.LayoutParams
import android.widget.*
import kotlin.math.*

class RegionSelector(c: Context, private val chosen: (Rect?) -> Unit) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = Rect()
    private var x0 = 0
    private var y0 = 0
    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.clipOutRect(box)
        canvas.drawColor(0x77051020)
        canvas.restore()
        paint.color = mint
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = context.dp(2).toFloat()
        canvas.drawRect(box, paint)
        if (box.isEmpty) {
            paint.style = Paint.Style.FILL
            paint.textSize = context.dp(17).toFloat()
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(context.tr("Drag to select · tap to cancel", "اسحب للتحديد · اضغط للإلغاء"), width / 2f, height / 2f, paint)
        }
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.rawX.toInt().coerceIn(0, width)
        val y = e.rawY.toInt().coerceIn(0, height)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = x; y0 = y }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                box.set(min(x, x0), min(y, y0), max(x, x0), max(y, y0))
                invalidate()
                if (e.actionMasked == MotionEvent.ACTION_UP)
                    chosen(Rect(box).takeIf { it.width() >= 12 && it.height() >= 12 })
            }
            MotionEvent.ACTION_CANCEL -> chosen(null)
        }
        return true
    }
}

class TranslationOverlay(private val c: Context) {
    private val wm = c.getSystemService(WindowManager::class.java)
    private var root: View? = null
    private val color get() = (listOf(navy, Color.rgb(22, 23, 28), Color.rgb(3, 68, 60))[c.number("bg")] and 0xffffff) or
        ((255 * c.number("opacity", 94) / 100) shl 24)
    fun clear() {
        root?.let { runCatching { wm.removeViewImmediate(it) } }
        root = null
    }
    private fun show(view: View, w: Int, h: Int, x: Int = 0, y: Int = 0): LayoutParams {
        clear()
        val params = LayoutParams(w, h, LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT)
        params.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (android.os.Build.VERSION.SDK_INT >= 30) params.setFitInsetsTypes(0)
        @SuppressLint("RtlHardcoded")
        params.gravity = Gravity.TOP or Gravity.LEFT
        params.x = x
        params.y = y
        wm.addView(view, params)
        root = view
        return params
    }
    @SuppressLint("ClickableViewAccessibility")
    private fun drag(handle: View, view: View, p: LayoutParams, snap: Boolean) {
        var x = 0f
        var y = 0f
        var startX = 0
        var startY = 0
        var moving = false
        var held = false
        val hold = Runnable { held = handle.performLongClick() }
        handle.setOnTouchListener { _, ev ->
            val dx = ev.rawX - x
            val dy = ev.rawY - y
            val screen = c.screen()
            val maxX = max(0, screen.width() - view.width)
            val margin = c.dp(32)
            val maxY = max(margin, screen.height() - view.height - margin)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x = ev.rawX; y = ev.rawY; startX = p.x; startY = p.y
                    moving = false; held = false
                    if (snap) handle.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> if (!held && (moving || hypot(dx, dy) > c.dp(7))) {
                    moving = true
                    handle.removeCallbacks(hold)
                    p.x = (startX + dx.toInt()).coerceIn(0, maxX)
                    p.y = (startY + dy.toInt()).coerceIn(margin, maxY)
                    if (view.isAttachedToWindow) wm.updateViewLayout(view, p)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handle.removeCallbacks(hold)
                    if (moving && snap && view.isAttachedToWindow) {
                        val right = p.x > maxX / 2
                        p.x = if (right) maxX else 0
                        c.save("right", if (right) 1 else 0)
                        c.save("y", p.y)
                        wm.updateViewLayout(view, p)
                    } else if (!moving && !held && ev.actionMasked == MotionEvent.ACTION_UP) handle.performClick()
                }
            }
            true
        }
    }
    fun bubble(click: () -> Unit, tools: () -> Unit) {
        val side = c.dp(if (c.number("mini") == 1) 32 else c.number("size", 54))
        val bounds = c.screen()
        val icon = ImageView(c).apply {
            setImageResource(R.drawable.ic_disha)
            contentDescription = c.getString(R.string.translate)
            alpha = c.number("alpha", 95) / 100f
            setOnClickListener { click() }
            setOnLongClickListener { tools(); true }
        }
        val y = c.number("y", bounds.height() / 3).coerceIn(c.dp(32), max(c.dp(32), bounds.height() - side - c.dp(32)))
        val p = show(icon, side, side, (bounds.width() - side) * c.number("right", 1), y)
        drag(icon, icon, p, true)
    }
    fun select(chosen: (Rect?) -> Unit) { show(RegionSelector(c, chosen), -1, -1) }
    fun panel(title: String, close: () -> Unit, content: LinearLayout.() -> Unit) {
        val bounds = c.screen()
        val w = min(c.dp(372), bounds.width() - c.dp(24))
        val h = min(c.dp(520), (bounds.height() * .74f).toInt())
        val frame = c.column().apply {
            background = c.round(color, 20)
            val d = c.dp(14)
            setPadding(d, d, d, d)
        }
        val header = LinearLayout(c)
        val handle = header.label("⠿  $title", 18, mint)
        handle.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        header.action("×", false, close).apply {
            contentDescription = c.tr("Close", "إغلاق")
            layoutParams = LinearLayout.LayoutParams(c.dp(48), c.dp(48))
        }
        header.gravity = Gravity.CENTER_VERTICAL
        frame.addView(header)
        frame.addView(ScrollView(c).apply { addView(c.column().apply(content)) }, -1, -1)
        val p = show(frame, w, h, (bounds.width() - w) / 2, (bounds.height() - h) / 2)
        drag(handle, frame, p, false)
    }
    fun results(items: List<ResultText>, close: () -> Unit) {
        if (c.number("panel") == 0 && inPlace(items, close)) return
        val original = items.joinToString("\n") { it.input.text }
        val translated = items.joinToString("\n") { it.translated }
        panel(c.tr("Translation", "الترجمة"), close) {
            label(original).setTextIsSelectable(true)
            label(translated, 19, Color.WHITE).apply {
                textDirection = if (rtl(c.target)) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
                setTextIsSelectable(true)
            }
            action(c.tr("Copy translation", "نسخ الترجمة"), true) { c.copyText(translated) }
            action(c.tr("Copy original", "نسخ الأصل")) { c.copyText(original) }
            action(c.tr("Share", "مشاركة")) { close(); c.share(translated) }
        }
    }
    // نختبر التفاف السطور الفعلي قبل إضافة أي نافذة إلى الشاشة.
    private fun inPlace(items: List<ResultText>, close: () -> Unit): Boolean {
        if (items.size > 60) return false
        val frame = FrameLayout(c)
        val bounds = c.screen()
        val occupied = mutableListOf<Box>()
        val pad = c.dp(3)
        for (item in items) {
            val b = item.input.box ?: return false
            val width = min(bounds.width(), max(c.dp(88), b.w + pad * 2))
            val x = b.x.coerceIn(0, bounds.width() - width)
            val content = if (c.number("original") == 1) item.input.text + "\n" + item.translated else item.translated
            val label = TextView(c).apply {
                text = content
                setTextColor(Color.WHITE)
                textDirection = if (rtl(c.target)) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
                includeFontPadding = false
                background = c.round(color, 4)
                setPadding(pad, pad, pad, pad)
            }
            val maxHeight = max(c.dp(40), b.h + c.dp(20))
            for (sp in 20 downTo 12) {
                label.textSize = sp.toFloat()
                label.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), 0)
                if (label.measuredHeight <= maxHeight) break
            }
            val h = label.measuredHeight
            val y = b.y
            val box = Box(x, y, width, h)
            if (h > maxHeight || y < c.dp(24) || y + h > bounds.height() - c.dp(28) || occupied.any { it.overlaps(box) }) return false
            occupied.add(box)
            frame.addView(label, FrameLayout.LayoutParams(width, h, Gravity.TOP or Gravity.LEFT).apply { leftMargin = x; topMargin = y })
        }
        frame.setOnClickListener { close() }
        show(frame, -1, -1)
        return true
    }
}
