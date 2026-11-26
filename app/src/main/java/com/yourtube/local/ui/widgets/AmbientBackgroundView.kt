package com.yourtube.local.ui.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.yourtube.local.R

/**
 * YouTube ambient mode: a soft radial bleed of the dominant thumbnail colour, fading into the
 * dark page background. Sits behind every screen, including the glass navigation bar.
 */
class AmbientBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val background: Int = context.getColor(R.color.yt_bg)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var tint: Int = Color.TRANSPARENT

    fun setAmbientColor(color: Int?) {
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
            h * 0.08f,
            w * 1.2f,
            intArrayOf(
                ColorUtils.setAlphaComponent(tint, 130),
                ColorUtils.setAlphaComponent(tint, 46),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(background)
        if (paint.shader != null) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        // Vertical bleed towards the bottom keeps the glass bar tinted too.
        if (tint != Color.TRANSPARENT) {
            val bleed = Paint(Paint.ANTI_ALIAS_FLAG)
            bleed.shader = LinearGradient(
                0f, height * 0.55f, 0f, height.toFloat(),
                intArrayOf(Color.TRANSPARENT, ColorUtils.setAlphaComponent(tint, 30)),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, height * 0.55f, width.toFloat(), height.toFloat(), bleed)
        }
    }
}
