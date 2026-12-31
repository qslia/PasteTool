package com.example.codereader

import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView

/**
 * Texture view with pinch-to-zoom, drag-to-pan and single-tap handling, used by the
 * full-screen video player so playback keeps running while the video is transformed.
 */
class ZoomTextureView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : TextureView(context, attrs, defStyleAttr) {

    private val matrix = Matrix()
    private val contentRect = RectF()
    private var viewWidth = 0
    private var viewHeight = 0
    private var videoWidth = 0
    private var videoHeight = 0
    private var zoom = 1f
    private var hadMultiTouch = false

    var onTap: (() -> Unit)? = null

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val target = (zoom * detector.scaleFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
                val applied = target / zoom
                if (applied == 1f) {
                    return false
                }
                zoom = target
                matrix.postScale(applied, applied, detector.focusX, detector.focusY)
                clampTranslation()
                setTransform(matrix)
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
                setTransform(matrix)
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (hadMultiTouch) {
                    return false
                }
                performClick()
                onTap?.invoke()
                return true
            }
        },
    )

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        viewWidth = w
        viewHeight = h
        resetTransform()
    }

    /**
     * Sets the decoded video dimensions so the initial transform shows the whole
     * frame at its original aspect ratio, centered and letterboxed in the view.
     */
    fun setVideoSize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) {
            return
        }
        if (width == videoWidth && height == videoHeight) {
            return
        }
        videoWidth = width
        videoHeight = height
        resetTransform()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            hadMultiTouch = false
        }
        if (event.pointerCount > 1) {
            hadMultiTouch = true
        }
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun resetTransform() {
        zoom = 1f
        val w = viewWidth.toFloat()
        val h = viewHeight.toFloat()
        val vw = videoWidth.toFloat()
        val vh = videoHeight.toFloat()
        if (w <= 0f || h <= 0f || vw <= 0f || vh <= 0f) {
            matrix.reset()
            setTransform(matrix)
            return
        }
        val fitScale = minOf(w / vw, h / vh)
        val contentWidth = vw * fitScale
        val contentHeight = vh * fitScale
        matrix.reset()
        matrix.postScale(contentWidth / w, contentHeight / h)
        matrix.postTranslate(
            (w - contentWidth) / 2f,
            (h - contentHeight) / 2f,
        )
        setTransform(matrix)
    }

    private fun clampTranslation() {
        val w = viewWidth.toFloat()
        val h = viewHeight.toFloat()
        if (w <= 0f || h <= 0f) {
            return
        }
        contentRect.set(0f, 0f, w, h)
        matrix.mapRect(contentRect)

        var dx = 0f
        var dy = 0f
        if (contentRect.width() <= w) {
            dx = w / 2f - contentRect.centerX()
        } else {
            if (contentRect.left > 0f) {
                dx = -contentRect.left
            }
            if (contentRect.right < w) {
                dx = w - contentRect.right
            }
        }
        if (contentRect.height() <= h) {
            dy = h / 2f - contentRect.centerY()
        } else {
            if (contentRect.top > 0f) {
                dy = -contentRect.top
            }
            if (contentRect.bottom < h) {
                dy = h - contentRect.bottom
            }
        }
        if (dx != 0f || dy != 0f) {
            matrix.postTranslate(dx, dy)
        }
    }

    companion object {
        private const val MIN_ZOOM = 1f
        private const val MAX_ZOOM = 4f
    }
}
