package com.sarotech.motolauncher.util

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import kotlin.math.abs

class GestureHelper(
    context: Context,
    private val onDoubleTap: () -> Unit,
    private val onSwipeUp: () -> Unit,
    private val onSwipeDown: () -> Unit,
    private val onPinchIn: () -> Unit,
    private val onTwoFingerSwipe: () -> Unit
) {
    private var twoFingerDownY = 0f
    private var trackingTwoFinger = false

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            onDoubleTap()
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val start = e1 ?: return false
            val dy = e2.y - start.y
            val dx = e2.x - start.x
            if (abs(dy) > abs(dx) && abs(dy) > 110f && abs(velocityY) > 250f) {
                if (dy < 0) onSwipeUp() else onSwipeDown()
                return true
            }
            return false
        }
    })

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            if (detector.scaleFactor < 0.85f) {
                onPinchIn()
                return true
            }
            return false
        }
    })

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount == 2) {
            if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                twoFingerDownY = (event.getY(0) + event.getY(1)) / 2f
                trackingTwoFinger = true
            } else if (event.actionMasked == MotionEvent.ACTION_MOVE && trackingTwoFinger) {
                val curY = (event.getY(0) + event.getY(1)) / 2f
                if (abs(curY - twoFingerDownY) > 180f) {
                    trackingTwoFinger = false
                    onTwoFingerSwipe()
                    return true
                }
            }
        } else if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            trackingTwoFinger = false
        }
        scaleDetector.onTouchEvent(event)
        return gestureDetector.onTouchEvent(event)
    }
}
