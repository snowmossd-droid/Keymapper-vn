package com.vnkeymapper.app.model

import android.view.KeyEvent
import java.util.UUID

/**
 * Joystick ảo điều khiển bằng 4 phím hướng (mặc định WASD).
 */
data class JoystickConfig(
    val id: String = UUID.randomUUID().toString(),
    var xPercent: Float,
    var yPercent: Float,
    var radiusDp: Float = 60f,
    var upKey: Int = KeyEvent.KEYCODE_W,
    var downKey: Int = KeyEvent.KEYCODE_S,
    var leftKey: Int = KeyEvent.KEYCODE_A,
    var rightKey: Int = KeyEvent.KEYCODE_D,

    // ----- Cài đặt nâng cao (giống bảng "Cấu hình" Joystick của GG Mouse Pro) -----
    var controlType: String = "WASD",           // "WASD" | "ARROWS" | "CUSTOM"
    var stopOnOppositeDirection: Boolean = false, // đang đi phải, bấm trái -> dừng thay vì đổi hướng ngay
    var radiusSwitchMode: String = "NONE",       // "HOLD" | "TAP" | "NONE"
    var radiusSwitchHotkey: Int = KeyEvent.KEYCODE_UNKNOWN,
    var alternateRadiusDp: Float = 120f          // bán kính khi đang bật chế độ chuyển đổi
)
