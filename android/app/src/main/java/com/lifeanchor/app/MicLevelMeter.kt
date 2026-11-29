package com.lifeanchor.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.View

class MicLevelMeter(context: Context) : View(context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = context.dp(4).toFloat()
        strokeCap = Paint.Cap.ROUND
    }
    private val weights = floatArrayOf(.4f, .67f, .87f, 1f, .87f, .67f, .4f)
    private var level = 0f
    private var lastDraw = 0L

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = INVISIBLE
    }

    fun showLevel(db: Float?) {
        if (db == null) {
            visibility = INVISIBLE
            level = 0f
            return
        }
        visibility = VISIBLE
        val time = SystemClock.uptimeMillis()
        if (time - lastDraw < 65L) return
        lastDraw = time
        val measured = if (db.isFinite()) ((db + 2f) / 12f).coerceIn(0f, 1f) else 0f
        level = if (ValueAnimator.areAnimatorsEnabled()) .5f * level + .5f * measured else .35f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        ink.color = Palette.ink.color
        val center = height / 2f
        val spacing = context.dp(10).toFloat()
        weights.forEachIndexed { index, weight ->
            val x = width / 2f + (index - weights.lastIndex / 2f) * spacing
            val radius = context.dp(2) + context.dp(10) * weight * level
            canvas.drawLine(x, center - radius, x, center + radius, ink)
        }
    }
}
