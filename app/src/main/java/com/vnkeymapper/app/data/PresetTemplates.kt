package com.vnkeymapper.app.data

import android.view.KeyEvent
import com.vnkeymapper.app.model.ButtonBehavior
import com.vnkeymapper.app.model.GameProfile
import com.vnkeymapper.app.model.JoystickConfig
import com.vnkeymapper.app.model.MappedButton

/**
 * Mẫu phím dựng sẵn — bấm 1 phát là có ngay bộ nút quen thuộc, giống cách
 * GG Mouse Pro tự tải "cấu hình phím mặc định" khi bạn chọn game trong danh
 * sách của họ. Người dùng vẫn kéo/sửa/gán lại thoải mái sau khi áp dụng.
 */
object PresetTemplates {

    fun freeFire(packageName: String, appName: String): GameProfile {
        val profile = GameProfile(packageName = packageName, appName = appName)
        profile.joysticks.add(JoystickConfig(xPercent = 0.16f, yPercent = 0.78f))
        profile.buttons.addAll(
            listOf(
                MappedButton(label = "Bắn", xPercent = 0.86f, yPercent = 0.66f, keyCode = KeyEvent.KEYCODE_J, behavior = ButtonBehavior.HOLD),
                MappedButton(label = "Nhảy", xPercent = 0.93f, yPercent = 0.48f, keyCode = KeyEvent.KEYCODE_SPACE, behavior = ButtonBehavior.TAP),
                MappedButton(label = "Ngồi", xPercent = 0.74f, yPercent = 0.44f, keyCode = KeyEvent.KEYCODE_C, behavior = ButtonBehavior.TAP),
                MappedButton(label = "Nạp", xPercent = 0.88f, yPercent = 0.82f, keyCode = KeyEvent.KEYCODE_R, behavior = ButtonBehavior.TAP),
                MappedButton(label = "Ngắm", xPercent = 0.66f, yPercent = 0.60f, keyCode = KeyEvent.KEYCODE_SHIFT_LEFT, behavior = ButtonBehavior.HOLD),
                MappedButton(label = "Lựu đạn", xPercent = 0.74f, yPercent = 0.30f, keyCode = KeyEvent.KEYCODE_G, behavior = ButtonBehavior.TAP),
                MappedButton(label = "Túi đồ", xPercent = 0.95f, yPercent = 0.20f, keyCode = KeyEvent.KEYCODE_TAB, behavior = ButtonBehavior.TAP)
            )
        )
        profile.mouseAimEnabled = true
        profile.crosshairXPercent = 0.62f
        profile.crosshairYPercent = 0.42f
        profile.leftClickButtonId = profile.buttons[0].id  // Bắn
        profile.rightClickButtonId = profile.buttons[4].id // Ngắm
        return profile
    }

    fun pubgMobile(packageName: String, appName: String): GameProfile {
        val profile = GameProfile(packageName = packageName, appName = appName)
        profile.joysticks.add(JoystickConfig(xPercent = 0.16f, yPercent = 0.78f))
        profile.buttons.addAll(
            listOf(
                MappedButton(label = "Bắn", xPercent = 0.87f, yPercent = 0.62f, keyCode = KeyEvent.KEYCODE_J, behavior = ButtonBehavior.HOLD),
                MappedButton(label = "Nhảy", xPercent = 0.92f, yPercent = 0.44f, keyCode = KeyEvent.KEYCODE_SPACE, behavior = ButtonBehavior.TAP),
                MappedButton(label = "Nằm", xPercent = 0.70f, yPercent = 0.36f, keyCode = KeyEvent.KEYCODE_X, behavior = ButtonBehavior.TAP),
                MappedButton(label = "Ngồi", xPercent = 0.78f, yPercent = 0.42f, keyCode = KeyEvent.KEYCODE_C, behavior = ButtonBehavior.TAP),
                MappedButton(label = "Nạp", xPercent = 0.90f, yPercent = 0.80f, keyCode = KeyEvent.KEYCODE_R, behavior = ButtonBehavior.TAP),
                MappedButton(label = "Ngắm", xPercent = 0.66f, yPercent = 0.58f, keyCode = KeyEvent.KEYCODE_SHIFT_LEFT, behavior = ButtonBehavior.HOLD),
                MappedButton(label = "Đổi vũ khí", xPercent = 0.95f, yPercent = 0.65f, keyCode = KeyEvent.KEYCODE_1, behavior = ButtonBehavior.TAP),
                MappedButton(label = "Balo", xPercent = 0.95f, yPercent = 0.20f, keyCode = KeyEvent.KEYCODE_TAB, behavior = ButtonBehavior.TAP)
            )
        )
        profile.mouseAimEnabled = true
        profile.mouseSensitivity = 1.4f
        profile.crosshairXPercent = 0.62f
        profile.crosshairYPercent = 0.40f
        profile.leftClickButtonId = profile.buttons[0].id  // Bắn
        profile.rightClickButtonId = profile.buttons[5].id // Ngắm
        return profile
    }

    /** Danh sách mẫu hiển thị cho người dùng chọn khi tạo cấu hình mới. */
    fun listNames(): List<String> = listOf("Trống (tự làm từ đầu)", "Mẫu Free Fire", "Mẫu PUBG Mobile")

    fun build(index: Int, packageName: String, appName: String): GameProfile = when (index) {
        1 -> freeFire(packageName, appName)
        2 -> pubgMobile(packageName, appName)
        else -> GameProfile(packageName = packageName, appName = appName)
    }
}
