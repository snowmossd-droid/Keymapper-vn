package com.vnkeymapper.app.util

import android.view.KeyEvent

/** Chuyển keyCode thành tên ngắn gọn để hiển thị trên nút ảo. */
object KeyNames {
    fun name(keyCode: Int): String {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return "?"
        val label = KeyEvent.keyCodeToString(keyCode)
        // KeyEvent.keyCodeToString trả về dạng "KEYCODE_W" -> rút gọn thành "W"
        return label.removePrefix("KEYCODE_").let {
            if (it.length > 6) it.take(6) else it
        }
    }
}
