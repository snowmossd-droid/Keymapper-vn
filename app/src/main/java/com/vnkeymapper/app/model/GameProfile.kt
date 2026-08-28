package com.vnkeymapper.app.model

/**
 * Một cấu hình phím cho một app/game cụ thể (theo packageName).
 * Accessibility service sẽ tự động áp dụng cấu hình này khi app này lên foreground.
 */
data class GameProfile(
    var packageName: String,
    var appName: String = "",
    var buttons: MutableList<MappedButton> = mutableListOf(),
    var joysticks: MutableList<JoystickConfig> = mutableListOf(),
    var macros: MutableList<MacroConfig> = mutableListOf(),

    // ----- Ngắm bằng chuột (kiểu GG Mouse Pro), dùng Pointer Capture API -----
    var mouseAimEnabled: Boolean = false,
    var mouseSensitivity: Float = 1.2f,   // 0.3 .. 3.0 (giữ để tương thích ngược)
    var mouseSensitivityX: Float = 320f,  // hiển thị kiểu số của GG (320 = mặc định)
    var mouseSensitivityY: Float = 320f,
    var invertY: Boolean = false,
    var crosshairXPercent: Float = 0.55f, // vị trí "điểm neo" để mô phỏng vuốt nhìn
    var crosshairYPercent: Float = 0.45f,
    var crosshairShape: ButtonShape = ButtonShape.CIRCLE,
    var crosshairColor: String = "#FFB454",
    var lookRadiusDp: Float = 220f,       // bán kính trước khi tự "nhấc & đặt lại" ngón ảo
    var leftClickButtonId: String? = null,  // nút nào được kích hoạt khi chuột trái bấm
    var rightClickButtonId: String? = null, // nút nào được kích hoạt khi chuột phải bấm
    var mouseToggleKey: Int = 0,          // phím bật/tắt nhanh chế độ ngắm bằng chuột (0 = KEYCODE_UNKNOWN)
    var mouseResetKey: Int = 0,           // phím tắt đặt lại góc nhìn về vị trí neo
    var lookOnlyReleaseAtEdge: Boolean = false, // chỉ "nhả ngón ảo" khi chạm biên bán kính

    // ----- Độ phân giải ảo riêng cho game này (cần root hoặc Shizuku) -----
    var customResolutionEnabled: Boolean = false,
    var customWidth: Int = 1280,
    var customHeight: Int = 720,
    var customDensity: Int = 320
)
