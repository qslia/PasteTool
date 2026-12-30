package com.example.codereader

import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView

/**
 * Image view with pinch-to-zoom, double-tap zoom and drag-to-pan, used by the
 * full-screen image viewer.
 */
class ZoomImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : AppCompatImageView(context, attrs, defStyleAttr) {

    private val matrix = Matrix()
    private val matrixValues = FloatArray(9)
    private val drawableRect = RectF()

    private var baseScale = 1f
    private var minScale = 1f
    private val maxScale = 6f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val current = currentScale()
                if (current <= 0f) {
                    return false
                }
                val target = (current * detector.scaleFactor).coerceIn(minScale, maxScale)
                val applied = target / current
                matrix.postScale(applied, applied, detector.focusX, detector.focusY)
                clampTranslation()
                setImageMatrix(matrix)
                return true
            }
        },
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float,
            ): Boolean {
                if (scaleDetector.isInProgress) {
                    return false
                }
                matrix.postTranslate(-distanceX, -distanceY)
                clampTranslation()
                setImageMatrix(matrix)
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val current = currentScale()
                if (current <= 0f) {
                    return false
                }
                if (current > baseScale * 1.05f) {
                    fitImage()
                } else {
                    val target = (baseScale * 2.5f).coerceAtMost(maxScale)
                    val applied = target / current
                    matrix.postScale(applied, applied, e.x, e.y)
                    clampTranslation()
                    setImageMatrix(matrix)
                }
                return true
            }
        },
    )

    init {
        scaleType = ScaleType.MATRIX
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitImage()
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        fitImage()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun fitImage() {
        val currentDrawable = drawable ?: return
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f) {
            return
        }
        val drawableWidth = currentDrawable.intrinsicWidth.toFloat()
        val drawableHeight = currentDrawable.intrinsicHeight.toFloat()
        if (drawableWidth <= 0f || drawableHeight <= 0f) {
            return
        }
        baseScale = minOf(viewWidth / drawableWidth, viewHeight / drawableHeight)
        minScale = baseScale
        matrix.reset()
        matrix.postScale(baseScale, baseScale)
        matrix.postTranslate(
            (viewWidth - drawableWidth * baseScale) / 2f,
            (viewHeight - drawableHeight * baseScale) / 2f,
        )
        setImageMatrix(matrix)
    }

    private fun currentScale(): Float {
        matrix.getValues(matrixValues)
        return matrixValues[Matrix.MSCALE_X]
    }

    private fun clampTranslation() {
        val currentDrawable = drawable ?: return
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f) {
            return
        }
        drawableRect.set(
            0f,
            0f,
            currentDrawable.intrinsicWidth.toFloat(),
            currentDrawable.intrinsicHeight.toFloat(),
        )
        matrix.mapRect(drawableRect)

        var dx = 0f
        var dy = 0f
        if (drawableRect.width() <= viewWidth) {
            dx = viewWidth / 2f - drawableRect.centerX()
        } else {
            if (drawableRect.left > 0f) {
                dx = -drawableRect.left
            }
            if (drawableRect.right < viewWidth) {
                dx = viewWidth - drawableRect.right
            }
        }
        if (drawableRect.height() <= viewHeight) {
            dy = viewHeight / 2f - drawableRect.centerY()
        } else {
            if (drawableRect.top > 0f) {
                dy = -drawableRect.top
            }
            if (drawableRect.bottom < viewHeight) {
                dy = viewHeight - drawableRect.bottom
            }
        }
        if (dx != 0f || dy != 0f) {
            matrix.postTranslate(dx, dy)
        }
    }
}
