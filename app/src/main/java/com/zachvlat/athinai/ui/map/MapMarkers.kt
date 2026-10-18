package com.zachvlat.athinai.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt

data class MarkerIconInfo(
    val drawable: Drawable,
    /** Y fraction of the icon that should sit on the geographic position (the circle centre). */
    val anchorY: Float,
)

/**
 * Draws a bus marker: a filled circle with the line number and, above it, a small
 * arrow rotated to the vehicle heading. The geographic point lands on the circle centre.
 */
fun createBusIcon(
    context: Context,
    label: String,
    color: Color,
    headingDeg: Int?,
): MarkerIconInfo {
    val density = context.resources.displayMetrics.density
    val circleD = (34 * density).roundToInt()
    val r = circleD / 2f
    val arrowH = (11 * density).roundToInt()
    val gap = (3 * density).roundToInt()
    val width = circleD
    val height = arrowH + gap + circleD
    val circleCenterY = arrowH + gap + r
    val cx = width / 2f

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Heading arrow above the circle.
    if (headingDeg != null && headingDeg >= 0) {
        canvas.save()
        canvas.translate(cx, circleCenterY)
        canvas.rotate((headingDeg % 360).toFloat())
        paint.color = color.toArgb()
        val arrowWidth = 14 * density
        val tipY = -(r + arrowH * 0.95f)
        val baseY = -(r + arrowH * 0.15f)
        val path = Path().apply {
            moveTo(0f, tipY)
            lineTo(-arrowWidth / 2f, baseY)
            lineTo(arrowWidth / 2f, baseY)
            close()
        }
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    // Circle body.
    paint.color = color.toArgb()
    canvas.drawCircle(cx, circleCenterY, r, paint)
    paint.color = Color.White.toArgb()
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2 * density
    canvas.drawCircle(cx, circleCenterY, r - density, paint)
    paint.style = Paint.Style.FILL

    // Line number.
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = (if (label.length > 3) 13 else 15) * density
    }
    if (label.isNotEmpty()) {
        val maxTextWidth = circleD * 0.82f
        val measured = textPaint.measureText(label)
        if (measured > maxTextWidth) {
            textPaint.textSize *= maxTextWidth / measured
        }
        val textY = circleCenterY - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, textY, textPaint)
    }

    val drawable = BitmapDrawable(context.resources, bitmap).apply {
        setBounds(0, 0, width, height)
    }
    return MarkerIconInfo(drawable, anchorY = circleCenterY / height)
}
