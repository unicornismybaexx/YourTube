package com.yourtube.local.ui.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils

/**
 * A transparent view drawing only a radial colour glow, placed behind the watch player so the
 * thumbnail colour bleeds out past the video edges.
 */
class AmbientGlowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var tint: Int = Color.parseColor("#66FF0033")

    fun setGlowColor(color: Int?) {
        tint = color ?: Color.TRANSPARENT
        rebuildShader(width, height)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShader(w, h)
    }

    private fun rebuildShader(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || tint == Color.TRANSPARENT) {
            paint.shader = null
            return
        }
        paint.shader = RadialGradient(
            w / 2f,
            h * 0.55f,
            (w * 0.85f).coerceAtLeast(1f),
            intArrayOf(
                ColorUtils.setAlphaComponent(tint, 170),
                ColorUtils.setAlphaComponent(tint, 60),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (paint.shader != null) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }
}
