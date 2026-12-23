package com.example.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.example.R

/**
 * Minimalist horizontal battery glyph matching the subtle top-right indicator in the launcher.
 */
class BatteryIndicatorView(context: Context) : View(context) {

    private var levelPercent: Int = 100
    private var isCharging: Boolean = false

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = UiStyle.color(context, R.color.text_secondary)
        strokeWidth = UiStyle.dpF(context, 1.1f)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = UiStyle.color(context, R.color.text_secondary)
    }

    private val lowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = UiStyle.color(context, R.color.danger_soft)
    }

    private val bodyRect = RectF()
    private val fillRect = RectF()
    private val capRect = RectF()

    fun setBattery(percent: Int, charging: Boolean) {
        val clamped = percent.coerceIn(0, 100)
        if (clamped != levelPercent || charging != isCharging) {
            levelPercent = clamped
            isCharging = charging
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = UiStyle.dp(context, 18)
        val h = UiStyle.dp(context, 10)
        setMeasuredDimension(
            resolveSize(w, widthMeasureSpec),
            resolveSize(h, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val stroke = strokePaint.strokeWidth
        val capWidth = w * 0.10f
        val bodyRight = w - capWidth - stroke

        bodyRect.set(stroke * 0.5f, stroke * 0.8f, bodyRight, h - stroke * 0.8f)
        val radius = h * 0.14f
        canvas.drawRoundRect(bodyRect, radius, radius, strokePaint)

        val capHeight = h * 0.38f
        val capTop = (h - capHeight) * 0.5f
        capRect.set(bodyRight + stroke * 0.6f, capTop, w - stroke * 0.2f, capTop + capHeight)
        canvas.drawRect(capRect, fillPaint)

        val inset = stroke * 1.4f
        val maxFillW = (bodyRect.width() - inset * 2f).coerceAtLeast(0f)
        val fillW = maxFillW * (levelPercent / 100f)
        if (fillW > 0.5f) {
            fillRect.set(
                bodyRect.left + inset,
                bodyRect.top + inset,
                bodyRect.left + inset + fillW,
                bodyRect.bottom - inset
            )
            val paint = if (!isCharging && levelPercent <= 15) lowFillPaint else fillPaint
            canvas.drawRect(fillRect, paint)
        }
    }
}
