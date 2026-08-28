package com.vnkeymapper.app.util

/**
 * Đổi độ phân giải/mật độ điểm ảo (DPI) của TOÀN HỆ THỐNG bằng lệnh
 * `wm size` / `wm density` — đây là API cấp hệ thống Android, một app
 * thường (chỉ có quyền Accessibility) KHÔNG thể gọi được. Cần 1 trong 2:
 *
 *  1) ROOT: chạy lệnh qua `su -c "..."`.
 *  2) SHIZUKU: https://shizuku.rikka.app — công cụ mã nguồn mở hợp pháp,
 *     cho phép app xin quyền chạy lệnh kiểu "adb shell" mà KHÔNG cần root
 *     (người dùng bật gỡ lỗi không dây/USB rồi cấp quyền qua app Shizuku).
 *
 * File này chỉ code phần ROOT đầy đủ (đơn giản, không cần thêm thư viện).
 * Phần Shizuku để một hàm rỗng + hướng dẫn, vì tích hợp đúng chuẩn cần
 * thêm thư viện `dev.rikka.shizuku:api` và 1 AIDL service — nằm ngoài
 * phạm vi mình có thể viết & tự kiểm tra chắc chắn trong lần này. Nếu bạn
 * muốn dùng Shizuku thay vì root, nói mình làm tiếp bước đó riêng.
 */
object ResolutionManager {

    /** true nếu lệnh `su` chạy được (thiết bị đã root và app được cấp quyền). */
    fun hasRoot(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val exit = process.waitFor()
            exit == 0
        } catch (e: Exception) {
            false
        }
    }

    private fun runAsRoot(command: String): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
            process.waitFor() == 0
        } catch (e: Exception) {
            false
        }
    }

    /** Đặt độ phân giải + mật độ điểm ảo tuỳ chỉnh (cần root). */
    fun applyCustomResolution(width: Int, height: Int, density: Int): Boolean {
        val ok1 = runAsRoot("wm size ${width}x${height}")
        val ok2 = if (density > 0) runAsRoot("wm density $density") else true
        return ok1 && ok2
    }

    /** Trả độ phân giải + mật độ điểm ảo về mặc định của máy (cần root). */
    fun resetResolution(): Boolean {
        val ok1 = runAsRoot("wm size reset")
        val ok2 = runAsRoot("wm density reset")
        return ok1 && ok2
    }
}
