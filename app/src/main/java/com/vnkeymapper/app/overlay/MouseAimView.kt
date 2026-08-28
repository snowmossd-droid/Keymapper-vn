package com.vnkeymapper.app.overlay

import android.content.Context
import android.view.MotionEvent
import android.view.View

/**
 * View vô hình phủ toàn màn hình, dùng để "bắt" chuột rời bằng Pointer Capture
 * API (View.requestPointerCapture(), có từ Android 8.0 / API 26).
 *
 * Đây chính là cơ chế mà các app như GG Mouse Pro / Octopus dùng để mô phỏng
 * "ngắm bằng chuột" (mouse look) trên máy KHÔNG root:
 * - Khi 1 view có focus gọi requestPointerCapture(), hệ thống ẩn con trỏ chuột
 *   và mọi sự kiện chuột sau đó được gửi vào onCapturedPointerEvent() dưới
 *   dạng CHUYỂN ĐỘNG TƯƠNG ĐỐI (event.x/event.y là delta so với lần trước,
 *   không phải toạ độ tuyệt đối) — đúng thứ cần để xoay góc nhìn kiểu FPS.
 * - Việc nhấn chuột trái/phải cũng đến qua ACTION_BUTTON_PRESS/RELEASE.
 *
 * View này không tự vẽ gì (trong suốt), chỉ nhận sự kiện.
 */
class MouseAimView(
    context: Context,
    private val onDelta: (dx: Float, dy: Float) -> Unit,
    private val onLeftButton: (pressed: Boolean) -> Unit,
    private val onRightButton: (pressed: Boolean) -> Unit
) : View(context) {

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) {
            requestFocus()
            // Yêu cầu hệ thống chuyển chuột sang chế độ "capture" (ẩn con trỏ,
            // gửi chuyển động tương đối). Nếu không có chuột cắm vào thì lệnh
            // này không có tác dụng gì (không lỗi).
            requestPointerCapture()
        }
    }

    override fun onCapturedPointerEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                onDelta(event.x, event.y)
            }
            MotionEvent.ACTION_BUTTON_PRESS -> when (event.actionButton) {
                MotionEvent.BUTTON_PRIMARY -> onLeftButton(true)
                MotionEvent.BUTTON_SECONDARY -> onRightButton(true)
            }
            MotionEvent.ACTION_BUTTON_RELEASE -> when (event.actionButton) {
                MotionEvent.BUTTON_PRIMARY -> onLeftButton(false)
                MotionEvent.BUTTON_SECONDARY -> onRightButton(false)
            }
        }
        return true
    }

    fun stop() {
        if (hasPointerCapture()) releasePointerCapture()
    }
}
