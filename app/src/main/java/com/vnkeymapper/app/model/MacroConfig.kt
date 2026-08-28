package com.vnkeymapper.app.model

import android.view.KeyEvent
import java.util.UUID

/**
 * Macro: 1 phím kích hoạt (triggerKey) sẽ chạy lần lượt 1 chuỗi các nút đã có
 * sẵn trong profile, mỗi bước cách nhau `delayMs`. Ví dụ: phím "V" = tự động
 * "Ngồi xuống" -> đợi 150ms -> "Nạp đạn" -> đợi 300ms -> "Đứng dậy".
 *
 * Đây là macro thao tác thông thường (chuỗi lệnh do người dùng tự định nghĩa
 * từ các nút họ đã tạo) — KHÔNG phải aimbot/auto-ngắm, không tự đọc màn hình
 * hay trạng thái game.
 */
data class MacroStep(
    var buttonId: String,
    var delayAfterMs: Long = 150
)

data class MacroConfig(
    val id: String = UUID.randomUUID().toString(),
    var label: String = "Macro",
    var triggerKey: Int = KeyEvent.KEYCODE_UNKNOWN,
    var steps: MutableList<MacroStep> = mutableListOf()
)
