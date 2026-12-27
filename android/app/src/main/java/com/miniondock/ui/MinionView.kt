package com.miniondock.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.util.AttributeSet
import android.view.View
import com.miniondock.DockPrefs
import kotlin.math.sin
import kotlin.random.Random

class MinionView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var style: String = DockPrefs.STYLE_BLOB
    private var customBitmap: Bitmap? = null
    private var look = 0f
    private var lookTarget = 0f
    private var blink = 0f
    private var nextBlinkAt = 0L
    private var blinkUntil = 0L
    private var nextLookAt = 0L

    fun applyStyle(style: String, imageUri: String?) {
        this.style = style
        customBitmap = null
        if (style == DockPrefs.STYLE_CUSTOM && !imageUri.isNullOrBlank()) {
            customBitmap = try {
                context.contentResolver.openInputStream(Uri.parse(imageUri))?.use {
                    BitmapFactory.decodeStream(it)
                }
            } catch (_: Exception) {
                null
            }
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF000000.toInt())
        val now = System.currentTimeMillis()
        if (now > nextBlinkAt) {
            blinkUntil = now + 140
            nextBlinkAt = now + 2200 + Random.nextLong(2600)
        }
        if (now > nextLookAt) {
            lookTarget = Random.nextFloat() * 1.8f - 0.9f
            nextLookAt = now + 1800 + Random.nextLong(2400)
        }
        look += (lookTarget - look) * 0.08f
        blink = if (now < blinkUntil) 1f else 0f

        val t = now / 1000.0
        when (style) {
            DockPrefs.STYLE_CLASSIC -> drawClassic(canvas, t)
            DockPrefs.STYLE_CUSTOM -> drawCustom(canvas, t)
            else -> drawBlob(canvas, t)
        }
        postInvalidateOnAnimation()
    }

    private fun drawBlob(canvas: Canvas, t: Double) {
        val cx = width / 2f
        val cy = height / 2f + sin(t / 1.8).toFloat() * 6f
        val breath = 1f + sin(t / 1.4).toFloat() * 0.025f
        val rx = width * 0.22f * breath
        val ry = height * 0.32f * breath

        paint.shader = RadialGradient(
            cx, cy, rx * 1.8f,
            intArrayOf(0x2E505A6E, 0x00000000),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, rx * 1.8f, paint)
        paint.shader = RadialGradient(
            cx - 30f, cy - 40f, rx * 1.3f,
            intArrayOf(0xFF2A2D33.toInt(), 0xFF14161A.toInt(), 0xFF07080A.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), paint)
        paint.shader = null
        drawEyes(canvas, cx, cy - 10f, twoEyes = true)
    }

    private fun drawClassic(canvas: Canvas, t: Double) {
        val cx = width / 2f
        val cy = height / 2f + 8f
        val breath = 1f + sin(t / 1.4).toFloat() * 0.02f
        val rx = width * 0.20f * breath
        val ry = height * 0.34f * breath
        paint.shader = null
        paint.color = 0xFFF5D000.toInt()
        canvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), paint)
        paint.color = 0xFF3B6EA5.toInt()
        canvas.drawRect(cx - rx * 0.78f, cy + ry * 0.28f, cx + rx * 0.78f, cy + ry * 0.92f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 14f
        paint.color = 0xFFC0C4CC.toInt()
        canvas.drawOval(RectF(cx - rx * 0.62f, cy - ry * 0.38f, cx + rx * 0.62f, cy + ry * 0.08f), paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFFDFE7F2.toInt()
        canvas.drawOval(RectF(cx - rx * 0.56f, cy - ry * 0.34f, cx + rx * 0.56f, cy + ry * 0.04f), paint)
        drawEyes(canvas, cx, cy - ry * 0.16f, twoEyes = false)
    }

    private fun drawCustom(canvas: Canvas, t: Double) {
        val bmp = customBitmap
        if (bmp == null) {
            drawBlob(canvas, t)
            return
        }
        val breath = 1f + sin(t / 1.4).toFloat() * 0.02f
        val size = (minOf(width, height) * 0.62f * breath)
        val left = (width - size) / 2f
        val top = (height - size) / 2f
        canvas.save()
        canvas.clipPath(android.graphics.Path().apply {
            addCircle(width / 2f, height / 2f, size / 2f, android.graphics.Path.Direction.CW)
        })
        canvas.drawBitmap(bmp, null, RectF(left, top, left + size, top + size), paint)
        canvas.restore()
    }

    private fun drawEyes(canvas: Canvas, cx: Float, cy: Float, twoEyes: Boolean) {
        val open = 1f - blink
        if (twoEyes) {
            drawEye(canvas, cx - 48f, cy, 28f, 34f * open)
            drawEye(canvas, cx + 48f, cy, 28f, 34f * open)
        } else {
            drawEye(canvas, cx, cy, 46f, 46f * open)
        }
    }

    private fun drawEye(canvas: Canvas, x: Float, y: Float, rx: Float, ry: Float) {
        paint.shader = null
        paint.color = 0xFFE8EEF7.toInt()
        canvas.drawOval(RectF(x - rx, y - ry.coerceAtLeast(1.2f), x + rx, y + ry.coerceAtLeast(1.2f)), paint)
        if (ry < 4f) return
        paint.color = 0xFF0B0D10.toInt()
        canvas.drawCircle(x + look * 8f, y + 2f, minOf(rx, ry) * 0.42f, paint)
    }
}
