package com.vnkeymapper.app.model

import android.view.KeyEvent
import java.util.UUID

enum class ButtonShape { CIRCLE, SQUARE }
enum class ButtonBehavior { TAP, HOLD }

/**
 * Một nút ảo trên màn hình, được gán với một phím vật lý (bàn phím rời).
 * xPercent/yPercent: vị trí tâm nút tính theo % chiều rộng/cao màn hình (0..1)
 * để tự thích ứng với mọi kích thước màn hình.
 */
data class MappedButton(
    val id: String = UUID.randomUUID().toString(),
    var label: String = "",
    var xPercent: Float,
    var yPercent: Float,
    var sizeDp: Float = 64f,
    var keyCode: Int = KeyEvent.KEYCODE_UNKNOWN,
    var behavior: ButtonBehavior = ButtonBehavior.TAP,
    var shape: ButtonShape = ButtonShape.CIRCLE,
    var alpha: Float = 0.55f
)
