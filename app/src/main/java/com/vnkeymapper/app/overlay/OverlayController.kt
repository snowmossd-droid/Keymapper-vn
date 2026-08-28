package com.vnkeymapper.app.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.vnkeymapper.app.model.GameProfile
import com.vnkeymapper.app.model.JoystickConfig
import com.vnkeymapper.app.model.MappedButton
import com.vnkeymapper.app.util.KeyNames
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import kotlin.math.abs

/**
 * Quản lý lớp phủ (overlay) vẽ các nút ảo lên trên mọi ứng dụng, dùng
 * WindowManager với TYPE_ACCESSIBILITY_OVERLAY (không cần quyền "vẽ đè app khác"
 * xin riêng vì đây là cửa sổ do chính AccessibilityService tạo ra).
 *
 * - Chế độ CHỈNH SỬA (editMode = true): overlay bắt được chạm toàn màn hình,
 *   cho phép kéo nút.
 * - Chế độ CHƠI (editMode = false): overlay chỉ bắt chạm ở đúng vùng logo
 *   nổi + menu của nó (xem OnComputeInternalInsetsListener), phần còn lại
 *   "xuyên" thẳng xuống game; việc "bấm" nút ảo thực tế được service mô
 *   phỏng bằng dispatchGesture() độc lập với overlay này.
 */
class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootView: FrameLayout? = null
    private var editMode = false
    private var mouseAimActive = false
    private val joystickKnobs = mutableMapOf<String, View>()
    private var mouseAimView: MouseAimView? = null
    private var crosshairView: View? = null
    private val gameplayViews = mutableListOf<View>()
    private var gameplayVisible = true

    // Vùng nào được phép bắt chạm khi KHÔNG ở chế độ sửa (để logo nổi bấm
    // được nhưng phần còn lại của màn hình vẫn "xuyên" xuống game bên dưới).
    private val touchableRectsByKey = mutableMapOf<String, Rect>()
    private var bubbleView: View? = null
    private var bubbleMenu: View? = null
    private var bubbleXPercent = 0.5f
    private var bubbleYPercent = 0.05f

    var onButtonTapInEdit: ((MappedButton) -> Unit)? = null
    var onJoystickTapInEdit: ((JoystickConfig) -> Unit)? = null
    var onJoystickBindDirectionKey: ((JoystickConfig, String) -> Unit)? = null
    var onJoystickBindRadiusHotkey: ((JoystickConfig) -> Unit)? = null
    var onAddButtonClicked: (() -> Unit)? = null
    var onAddJoystickClicked: (() -> Unit)? = null
    var onAddMacroClicked: (() -> Unit)? = null
    var onAddComponentClicked: (() -> Unit)? = null
    var onUnsupportedComponentClicked: ((String) -> Unit)? = null
    var onSaveClicked: (() -> Unit)? = null
    var onCrosshairMoved: ((xPercent: Float, yPercent: Float) -> Unit)? = null
    var onMouseSettingsClicked: (() -> Unit)? = null
    var onResolutionSettingsClicked: (() -> Unit)? = null
    var onEditRequestedFromBubble: ((GameProfile) -> Unit)? = null

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics)

    private fun ensureRoot(): FrameLayout {
        rootView?.let { return it }
        val fl = FrameLayout(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        windowManager.addView(fl, params)
        rootView = fl

        // Khi KHÔNG sửa/không ngắm chuột: chỉ cho phép chạm vào logo nổi +
        // menu của nó (touchableRectsByKey), phần còn lại của màn hình
        // "xuyên" thẳng xuống game bên dưới — đây là cơ chế mà các app kiểu
        // "chat head" / Assistive Touch dùng (setTouchableInsets REGION).
        installInternalInsetsListener(fl)
        return fl
    }

    /**
     * Đăng ký ViewTreeObserver.OnComputeInternalInsetsListener bằng reflection.
     *
     * LÝ DO DÙNG REFLECTION: interface OnComputeInternalInsetsListener và lớp
     * ViewTreeObserver.InternalInsetsInfo bị đánh dấu @hide trong mã nguồn
     * Android — chúng vẫn tồn tại và chạy bình thường trên mọi máy thật lúc
     * runtime, nhưng KHÔNG có trong android.jar (bộ stub công khai) mà
     * Gradle dùng để biên dịch. Gọi trực tiếp như trước đây
     * ("fl.viewTreeObserver.addOnComputeInternalInsetsListener { ... }")
     * khiến Kotlin báo "Unresolved reference" và build thất bại — đây chính
     * là lỗi trong log build gửi kèm. Dùng reflection để gọi API ẩn này lúc
     * runtime giúp code biên dịch được mà hành vi (chạm xuyên qua game, chỉ
     * bắt chạm ở logo nổi) vẫn giữ nguyên như thiết kế ban đầu.
     */
    private fun installInternalInsetsListener(view: View) {
        try {
            val insetsInfoClass = Class.forName("android.view.ViewTreeObserver\$InternalInsetsInfo")
            val listenerClass = Class.forName("android.view.ViewTreeObserver\$OnComputeInternalInsetsListener")
            val setTouchableInsetsMethod =
                insetsInfoClass.getMethod("setTouchableInsets", Int::class.javaPrimitiveType)
            val touchableRegionField = insetsInfoClass.getField("touchableRegion")

            val handler = InvocationHandler { _: Any, method: Method, args: Array<Any?>? ->
                if (method.name == "onComputeInternalInsets" && args != null && args.isNotEmpty()) {
                    val info = args[0]
                    if (editMode || mouseAimActive) {
                        setTouchableInsetsMethod.invoke(info, TOUCHABLE_INSETS_FRAME)
                    } else {
                        setTouchableInsetsMethod.invoke(info, TOUCHABLE_INSETS_REGION)
                        val region = touchableRegionField.get(info) as Region
                        region.setEmpty()
                        touchableRectsByKey.values.forEach { region.union(it) }
                    }
                }
                null
            }

            val listenerProxy = Proxy.newProxyInstance(
                listenerClass.classLoader,
                arrayOf(listenerClass),
                handler
            )
            val addMethod = ViewTreeObserver::class.java.getMethod(
                "addOnComputeInternalInsetsListener",
                listenerClass
            )
            addMethod.invoke(view.viewTreeObserver, listenerProxy)
        } catch (e: Exception) {
            // Nếu ROM/thiết bị nào đó không có API ẩn này nữa thì bỏ qua:
            // overlay vẫn hoạt động, chỉ là không "xuyên chạm" được xuống
            // game khi ở chế độ chơi (toàn màn hình sẽ bắt chạm như FRAME).
            Log.w("OverlayController", "Không thể đăng ký OnComputeInternalInsetsListener", e)
        }
    }

    private fun updateWindowFlags() {
        val fl = rootView ?: return
        val params = fl.layoutParams as WindowManager.LayoutParams
        params.flags = if (editMode || mouseAimActive) {
            // Cần TOUCHABLE + FOCUSABLE để: (a) kéo-thả nút lúc chỉnh sửa,
            // (b) MouseAimView xin được focus để bắt Pointer Capture.
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            // Không set FLAG_NOT_TOUCHABLE nữa — vùng chạm thật sự được giới
            // hạn qua OnComputeInternalInsetsListener ở trên (chỉ logo nổi).
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        windowManager.updateViewLayout(fl, params)
        fl.requestLayout() // ép hệ thống tính lại vùng chạm ngay
    }

    private fun setTouchableRect(key: String, left: Int, top: Int, width: Int, height: Int) {
        touchableRectsByKey[key] = Rect(left, top, left + width, top + height)
        rootView?.requestLayout()
    }

    private fun clearTouchableRect(key: String) {
        touchableRectsByKey.remove(key)
        rootView?.requestLayout()
    }

    fun showProfile(profile: GameProfile, editMode: Boolean) {
        this.editMode = editMode
        val fl = ensureRoot()
        mainHandler.post {
            fl.removeAllViews()
            joystickKnobs.clear()
            gameplayViews.clear()
            bubbleView = null
            bubbleMenu = null
            touchableRectsByKey.clear()
            val w = context.resources.displayMetrics.widthPixels
            val h = context.resources.displayMetrics.heightPixels
            profile.buttons.forEach { addButtonView(fl, it, w, h) }
            profile.joysticks.forEach { addJoystickView(fl, it, w, h) }
            if (editMode) {
                addToolbar(fl)
                if (profile.mouseAimEnabled) addCrosshairView(fl, profile, w, h)
            } else {
                // Logo nổi giống GG Mouse Pro: bấm giữ khi chơi để mở lại menu
                // (sửa keymap / cài đặt chuột / ẩn-hiện nút) mà không cần thoát game.
                addFloatingBubble(fl, profile, w, h)
            }
            fl.visibility = View.VISIBLE
            updateWindowFlags()
        }
    }

    fun hide() {
        mainHandler.post { rootView?.visibility = View.GONE }
    }

    fun setEditMode(enabled: Boolean) {
        editMode = enabled
        mainHandler.post { updateWindowFlags() }
    }

    fun runOnUi(action: () -> Unit) = mainHandler.post(action)

    private fun addButtonView(parent: FrameLayout, btn: MappedButton, screenW: Int, screenH: Int) {
        val size = dp(btn.sizeDp).toInt()
        val tv = TextView(context).apply {
            text = btn.label.ifBlank { KeyNames.name(btn.keyCode) }
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 12f
            alpha = btn.alpha
            background = GradientDrawable().apply {
                shape = if (btn.shape == com.vnkeymapper.app.model.ButtonShape.CIRCLE) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
                setColor(0x992196F3.toInt())
                setStroke(3, 0xFFFFFFFF.toInt())
            }
        }
        val lp = FrameLayout.LayoutParams(size, size)
        lp.leftMargin = (btn.xPercent * screenW - size / 2f).toInt()
        lp.topMargin = (btn.yPercent * screenH - size / 2f).toInt()
        parent.addView(tv, lp)
        gameplayViews.add(tv)

        if (editMode) {
            attachDrag(tv, lp, screenW, screenH, btn = btn)
            tv.setOnClickListener { onButtonTapInEdit?.invoke(btn) }
        }
    }

    private fun addJoystickView(parent: FrameLayout, js: JoystickConfig, screenW: Int, screenH: Int) {
        val size = (dp(js.radiusDp) * 2).toInt()
        val base = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x552196F3)
                setStroke(3, 0xFFFFFFFF.toInt())
            }
        }
        val lp = FrameLayout.LayoutParams(size, size)
        lp.leftMargin = (js.xPercent * screenW - size / 2f).toInt()
        lp.topMargin = (js.yPercent * screenH - size / 2f).toInt()
        parent.addView(base, lp)
        gameplayViews.add(base)

        val knobSize = size / 2
        val knob = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xAAFFFFFF.toInt())
            }
        }
        val klp = FrameLayout.LayoutParams(knobSize, knobSize)
        klp.leftMargin = lp.leftMargin + size / 2 - knobSize / 2
        klp.topMargin = lp.topMargin + size / 2 - knobSize / 2
        parent.addView(knob, klp)
        gameplayViews.add(knob)
        joystickKnobs[js.id] = knob

        if (editMode) {
            attachDrag(base, lp, screenW, screenH, js = js)
            base.setOnClickListener {
                onJoystickTapInEdit?.invoke(js)
                toggleJoystickSettingsPanel(
                    js = js,
                    onBindDirectionKey = { field -> onJoystickBindDirectionKey?.invoke(js, field) },
                    onBindRadiusHotkey = { onJoystickBindRadiusHotkey?.invoke(js) },
                    onChanged = { }
                )
            }
        }
    }

    fun moveJoystickKnob(joystickId: String, offsetX: Float, offsetY: Float) {
        val knob = joystickKnobs[joystickId] ?: return
        runOnUi {
            knob.translationX = offsetX
            knob.translationY = offsetY
        }
    }

    /** Cho phép kéo-thả nút/joystick khi ở chế độ chỉnh sửa để đổi vị trí. */
    private fun attachDrag(
        view: View,
        lp: FrameLayout.LayoutParams,
        screenW: Int,
        screenH: Int,
        btn: MappedButton? = null,
        js: JoystickConfig? = null
    ) {
        var downRawX = 0f
        var downRawY = 0f
        var startLeft = 0
        var startTop = 0
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startLeft = lp.leftMargin
                    startTop = lp.topMargin
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    lp.leftMargin = startLeft + dx
                    lp.topMargin = startTop + dy
                    v.layoutParams = lp
                    btn?.let {
                        it.xPercent = (lp.leftMargin + v.width / 2f) / screenW
                        it.yPercent = (lp.topMargin + v.height / 2f) / screenH
                    }
                    js?.let {
                        it.xPercent = (lp.leftMargin + v.width / 2f) / screenW
                        it.yPercent = (lp.topMargin + v.height / 2f) / screenH
                    }
                    true
                }
                else -> false
            }
        }
    }

    /** Thanh công cụ nhỏ hiện ở chế độ chỉnh sửa: Thêm nút / Thêm Joystick / Lưu. */
    private fun addToolbar(parent: FrameLayout) {
        val bar = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            setBackgroundColor(0xCC000000.toInt())
            setPadding(16, 12, 16, 12)
        }
        fun makeBtn(text: String, action: () -> Unit): TextView = TextView(context).apply {
            this.text = text
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(16, 10, 16, 10)
            setOnClickListener { action() }
        }
        bar.addView(makeBtn("🧩 Thêm") { onAddComponentClicked?.invoke() })
        bar.addView(makeBtn("🖱") { onMouseSettingsClicked?.invoke() })
        bar.addView(makeBtn("📐") { onResolutionSettingsClicked?.invoke() })
        bar.addView(makeBtn("Lưu") { onSaveClicked?.invoke() })

        val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.topMargin = 60
        lp.leftMargin = 24
        parent.addView(bar, lp)
    }

    /** Điểm neo "ngắm bằng chuột" — kéo được ở chế độ chỉnh sửa. */
    private fun addCrosshairView(parent: FrameLayout, profile: GameProfile, screenW: Int, screenH: Int) {
        val size = dp(46f).toInt()
        val colorInt = try { android.graphics.Color.parseColor(profile.crosshairColor) } catch (e: Exception) { 0xFFFFB454.toInt() }
        val view = View(context).apply {
            background = GradientDrawable().apply {
                shape = if (profile.crosshairShape == com.vnkeymapper.app.model.ButtonShape.CIRCLE) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
                setColor((colorInt and 0x00FFFFFF) or 0x33000000)
                setStroke(4, colorInt)
            }
        }
        val lp = FrameLayout.LayoutParams(size, size)
        lp.leftMargin = (profile.crosshairXPercent * screenW - size / 2f).toInt()
        lp.topMargin = (profile.crosshairYPercent * screenH - size / 2f).toInt()
        parent.addView(view, lp)
        crosshairView = view

        var downRawX = 0f; var downRawY = 0f
        var startLeft = 0; var startTop = 0
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX; downRawY = event.rawY
                    startLeft = lp.leftMargin; startTop = lp.topMargin
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.leftMargin = startLeft + (event.rawX - downRawX).toInt()
                    lp.topMargin = startTop + (event.rawY - downRawY).toInt()
                    v.layoutParams = lp
                    val nx = (lp.leftMargin + v.width / 2f) / screenW
                    val ny = (lp.topMargin + v.height / 2f) / screenH
                    onCrosshairMoved?.invoke(nx, ny)
                    true
                }
                else -> false
            }
        }
    }

    /**
     * Bật "ngắm bằng chuột": thêm MouseAimView phủ toàn màn hình và chuyển
     * cửa sổ overlay sang focusable + touchable để nó xin được Pointer Capture.
     * Chỉ gọi khi đang ở chế độ CHƠI (không phải chỉnh sửa).
     */
    fun enableMouseAim(
        onDelta: (Float, Float) -> Unit,
        onLeftButton: (Boolean) -> Unit,
        onRightButton: (Boolean) -> Unit
    ) {
        val fl = ensureRoot()
        runOnUi {
            if (mouseAimView != null) return@runOnUi
            val view = MouseAimView(context, onDelta, onLeftButton, onRightButton)
            fl.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            mouseAimView = view
            mouseAimActive = true
            updateWindowFlags()
            view.requestFocus()
        }
    }

    fun disableMouseAim() {
        runOnUi {
            mouseAimView?.let {
                it.stop()
                rootView?.removeView(it)
            }
            mouseAimView = null
            mouseAimActive = false
            updateWindowFlags()
        }
    }

    private var settingsPanel: View? = null

    /**
     * Bảng cài đặt chuột nhỏ gọn (không dùng AlertDialog vì AccessibilityService
     * không phải Activity). Mỗi lần bấm 1 dòng sẽ đổi giá trị rồi vẽ lại bảng.
     */
    fun toggleMouseSettingsPanel(
        profile: GameProfile,
        onBindLeftClick: () -> Unit,
        onBindRightClick: () -> Unit,
        onBindToggleKey: () -> Unit,
        onBindResetKey: () -> Unit,
        onChanged: () -> Unit
    ) {
        val fl = rootView ?: return
        runOnUi {
            settingsPanel?.let { fl.removeView(it); settingsPanel = null; return@runOnUi }
            renderMouseSettingsPanel(fl, profile, onBindLeftClick, onBindRightClick, onBindToggleKey, onBindResetKey, onChanged)
        }
    }

    private fun renderMouseSettingsPanel(
        fl: FrameLayout,
        profile: GameProfile,
        onBindLeftClick: () -> Unit,
        onBindRightClick: () -> Unit,
        onBindToggleKey: () -> Unit,
        onBindResetKey: () -> Unit,
        onChanged: () -> Unit
    ) {
        settingsPanel?.let { fl.removeView(it) }
        val panel = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(0xEE0B0F14.toInt())
            setPadding(30, 24, 30, 24)
        }
        fun row(text: String, action: () -> Unit) {
            panel.addView(TextView(context).apply {
                this.text = text
                setTextColor(0xFFEAF2FA.toInt())
                textSize = 12.5f
                setPadding(6, 12, 6, 12)
                setOnClickListener {
                    action()
                    onChanged()
                    renderMouseSettingsPanel(fl, profile, onBindLeftClick, onBindRightClick, onBindToggleKey, onBindResetKey, onChanged)
                }
            })
        }
        panel.addView(TextView(context).apply {
            text = "Cấu hình — Nhìn tự do"
            setTextColor(0xFFEAF2FA.toInt())
            textSize = 14f
            setPadding(6, 0, 6, 10)
        })
        row("🖱 Ngắm bằng chuột: ${if (profile.mouseAimEnabled) "ĐANG BẬT ✅" else "ĐANG TẮT"}") {
            profile.mouseAimEnabled = !profile.mouseAimEnabled
        }
        panel.addView(TextView(context).apply {
            text = "Phím bật/tắt nhanh: ${keyLabel(profile.mouseToggleKey)}   (bấm để đổi)"
            setTextColor(0xFFFFB454.toInt())
            textSize = 12.5f
            setPadding(6, 10, 6, 4)
            setOnClickListener { onBindToggleKey() }
        })
        panel.addView(TextView(context).apply {
            text = "Phím đặt lại góc nhìn: ${keyLabel(profile.mouseResetKey)}   (bấm để đổi)"
            setTextColor(0xFFFFB454.toInt())
            textSize = 12.5f
            setPadding(6, 4, 6, 10)
            setOnClickListener { onBindResetKey() }
        })
        row("Độ nhạy ngang: ${profile.mouseSensitivityX.toInt()}   [ − ]") {
            profile.mouseSensitivityX = (profile.mouseSensitivityX - 20f).coerceAtLeast(20f)
        }
        row("Độ nhạy ngang: ${profile.mouseSensitivityX.toInt()}   [ + ]") {
            profile.mouseSensitivityX = (profile.mouseSensitivityX + 20f).coerceAtMost(2000f)
        }
        row("Độ nhạy dọc: ${profile.mouseSensitivityY.toInt()}   [ − ]") {
            profile.mouseSensitivityY = (profile.mouseSensitivityY - 20f).coerceAtLeast(20f)
        }
        row("Độ nhạy dọc: ${profile.mouseSensitivityY.toInt()}   [ + ]") {
            profile.mouseSensitivityY = (profile.mouseSensitivityY + 20f).coerceAtMost(2000f)
        }
        row("Đảo trục Y: ${if (profile.invertY) "CÓ" else "KHÔNG"}") {
            profile.invertY = !profile.invertY
        }
        row("Chỉ nhả ngón ảo khi chạm biên: ${if (profile.lookOnlyReleaseAtEdge) "BẬT" else "TẮT"}") {
            profile.lookOnlyReleaseAtEdge = !profile.lookOnlyReleaseAtEdge
        }
        row("Bán kính vùng nhìn: ${profile.lookRadiusDp.toInt()}dp   [ − ]") {
            profile.lookRadiusDp = (profile.lookRadiusDp - 20f).coerceAtLeast(60f)
        }
        row("Bán kính vùng nhìn: ${profile.lookRadiusDp.toInt()}dp   [ + ]") {
            profile.lookRadiusDp = (profile.lookRadiusDp + 20f).coerceAtMost(500f)
        }
        row("Hình điểm ngắm: ${if (profile.crosshairShape == com.vnkeymapper.app.model.ButtonShape.CIRCLE) "TRÒN" else "VUÔNG"}") {
            profile.crosshairShape = if (profile.crosshairShape == com.vnkeymapper.app.model.ButtonShape.CIRCLE)
                com.vnkeymapper.app.model.ButtonShape.SQUARE else com.vnkeymapper.app.model.ButtonShape.CIRCLE
        }
        row("Màu điểm ngắm: ${profile.crosshairColor}   [đổi màu]") {
            val palette = listOf("#FFB454", "#29E1D6", "#FF5C6A", "#FFFFFF", "#7CFF6B")
            val idx = palette.indexOf(profile.crosshairColor)
            profile.crosshairColor = palette[(idx + 1).mod(palette.size)]
        }
        panel.addView(TextView(context).apply {
            text = "Chuột trái → gán nút (bấm để chọn)"
            setTextColor(0xFFFFB454.toInt())
            textSize = 12.5f
            setPadding(6, 16, 6, 4)
            setOnClickListener { onBindLeftClick() }
        })
        panel.addView(TextView(context).apply {
            text = "Chuột phải → gán nút (bấm để chọn)"
            setTextColor(0xFFFFB454.toInt())
            textSize = 12.5f
            setPadding(6, 4, 6, 12)
            setOnClickListener { onBindRightClick() }
        })
        row("Đóng bảng cài đặt") {
            fl.post { settingsPanel?.let { fl.removeView(it) }; settingsPanel = null }
        }

        val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.topMargin = 120
        lp.leftMargin = 24
        fl.addView(panel, lp)
        settingsPanel = panel
    }

    private fun keyLabel(keyCode: Int): String =
        if (keyCode == 0) "Trống" else KeyNames.name(keyCode)


    private var componentGrid: View? = null

    /**
     * Lưới "Thêm thành phần" giống GG Mouse Pro (ảnh mẫu người dùng gửi):
     * 3 mục đầu hoạt động thật (Chạm/Joystick/Macro), các mục còn lại hiển
     * thị đúng bố cục cho quen mắt nhưng báo "chưa hỗ trợ" khi bấm — mình
     * không sao chép icon/asset gốc, chỉ dựng lại bằng emoji + TextView.
     */
    fun showAddComponentGrid() {
        val fl = rootView ?: return
        runOnUi {
            componentGrid?.let { fl.removeView(it); componentGrid = null; return@runOnUi }
            val items = listOf(
                Triple("👆", "Chạm", true),
                Triple("↗️", "Vuốt", false),
                Triple("🖲", "Cuộn chuột", false),
                Triple("🔁", "Macro", true),
                Triple("🕹", "Joystick", true),
                Triple("📷", "Chế độ xem FPS", false),
                Triple("🎯", "Nhìn tự do", false),
                Triple("🖱", "Chọn chuột", false),
                Triple("✋", "Nhóm nhấn giữ", false),
                Triple("⚪", "Bóng nổi", false)
            )
            val outer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(0xF20B0F14.toInt())
                setPadding(28, 22, 28, 22)
            }
            outer.addView(TextView(context).apply {
                text = "Thêm thành phần"
                setTextColor(0xFFEAF2FA.toInt())
                textSize = 15f
                setPadding(4, 0, 4, 14)
            })
            var row: LinearLayout? = null
            items.forEachIndexed { i, (icon, label, enabled) ->
                if (i % 4 == 0) {
                    row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                    outer.addView(row)
                }
                val cell = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(14, 8, 14, 8)
                    alpha = if (enabled) 1f else 0.4f
                }
                cell.addView(TextView(context).apply { text = icon; textSize = 22f; gravity = Gravity.CENTER })
                cell.addView(TextView(context).apply {
                    text = label
                    setTextColor(0xFFEAF2FA.toInt())
                    textSize = 10f
                    gravity = Gravity.CENTER
                })
                cell.setOnClickListener {
                    fl.removeView(outer)
                    componentGrid = null
                    when {
                        label == "Chạm" -> onAddButtonClicked?.invoke()
                        label == "Joystick" -> onAddJoystickClicked?.invoke()
                        label == "Macro" -> onAddMacroClicked?.invoke()
                        else -> onUnsupportedComponentClicked?.invoke(label)
                    }
                }
                row?.addView(cell)
            }
            val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            lp.gravity = Gravity.CENTER
            fl.addView(outer, lp)
            componentGrid = outer
        }
    }

    private var joystickPanel: View? = null

    /** Bảng "Cấu hình" cho joystick — mở khi bấm vào joystick lúc đang sửa. */
    fun toggleJoystickSettingsPanel(
        js: JoystickConfig,
        onBindDirectionKey: (field: String) -> Unit,
        onBindRadiusHotkey: () -> Unit,
        onChanged: () -> Unit
    ) {
        val fl = rootView ?: return
        runOnUi {
            joystickPanel?.let { fl.removeView(it); joystickPanel = null; return@runOnUi }
            renderJoystickPanel(fl, js, onBindDirectionKey, onBindRadiusHotkey, onChanged)
        }
    }

    private fun renderJoystickPanel(
        fl: FrameLayout,
        js: JoystickConfig,
        onBindDirectionKey: (field: String) -> Unit,
        onBindRadiusHotkey: () -> Unit,
        onChanged: () -> Unit
    ) {
        joystickPanel?.let { fl.removeView(it) }
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xEE0B0F14.toInt())
            setPadding(30, 24, 30, 24)
        }
        fun row(text: String, action: () -> Unit) {
            panel.addView(TextView(context).apply {
                this.text = text
                setTextColor(0xFFEAF2FA.toInt())
                textSize = 12.5f
                setPadding(6, 12, 6, 12)
                setOnClickListener {
                    action()
                    onChanged()
                    renderJoystickPanel(fl, js, onBindDirectionKey, onBindRadiusHotkey, onChanged)
                }
            })
        }
        panel.addView(TextView(context).apply {
            text = "Cấu hình — Joystick"
            setTextColor(0xFFEAF2FA.toInt())
            textSize = 14f
            setPadding(6, 0, 6, 10)
        })
        row("Loại điều khiển: ${js.controlType}   [đổi]") {
            js.controlType = when (js.controlType) {
                "WASD" -> "ARROWS"
                "ARROWS" -> "CUSTOM"
                else -> "WASD"
            }
            when (js.controlType) {
                "WASD" -> { js.upKey = android.view.KeyEvent.KEYCODE_W; js.downKey = android.view.KeyEvent.KEYCODE_S; js.leftKey = android.view.KeyEvent.KEYCODE_A; js.rightKey = android.view.KeyEvent.KEYCODE_D }
                "ARROWS" -> { js.upKey = android.view.KeyEvent.KEYCODE_DPAD_UP; js.downKey = android.view.KeyEvent.KEYCODE_DPAD_DOWN; js.leftKey = android.view.KeyEvent.KEYCODE_DPAD_LEFT; js.rightKey = android.view.KeyEvent.KEYCODE_DPAD_RIGHT }
                else -> {}
            }
        }
        if (js.controlType == "CUSTOM") {
            panel.addView(TextView(context).apply {
                text = "↑ ${keyLabel(js.upKey)}  ↓ ${keyLabel(js.downKey)}  ← ${keyLabel(js.leftKey)}  → ${keyLabel(js.rightKey)}   (bấm mũi tên bên dưới để gán lại)"
                setTextColor(0xFF9FB3C8.toInt())
                textSize = 10.5f
                setPadding(6, 0, 6, 6)
            })
            row("Gán lại phím LÊN") { onBindDirectionKey("up") }
            row("Gán lại phím XUỐNG") { onBindDirectionKey("down") }
            row("Gán lại phím TRÁI") { onBindDirectionKey("left") }
            row("Gán lại phím PHẢI") { onBindDirectionKey("right") }
        }
        row("Bán kính: ${js.radiusDp.toInt()}dp   [ − ]") {
            js.radiusDp = (js.radiusDp - 10f).coerceAtLeast(30f)
        }
        row("Bán kính: ${js.radiusDp.toInt()}dp   [ + ]") {
            js.radiusDp = (js.radiusDp + 10f).coerceAtMost(200f)
        }
        row("Dừng khi bấm hướng ngược lại: ${if (js.stopOnOppositeDirection) "BẬT" else "TẮT"}") {
            js.stopOnOppositeDirection = !js.stopOnOppositeDirection
        }
        row("Chế độ chuyển đổi bán kính: ${js.radiusSwitchMode}   [đổi]") {
            js.radiusSwitchMode = when (js.radiusSwitchMode) {
                "NONE" -> "HOLD"
                "HOLD" -> "TAP"
                else -> "NONE"
            }
        }
        if (js.radiusSwitchMode != "NONE") {
            panel.addView(TextView(context).apply {
                text = "Phím nóng đổi bán kính: ${keyLabel(js.radiusSwitchHotkey)}   (bấm để gán)"
                setTextColor(0xFFFFB454.toInt())
                textSize = 12.5f
                setPadding(6, 4, 6, 4)
                setOnClickListener { onBindRadiusHotkey() }
            })
            row("Bán kính phụ (khi chuyển đổi): ${js.alternateRadiusDp.toInt()}dp   [ − ]") {
                js.alternateRadiusDp = (js.alternateRadiusDp - 10f).coerceAtLeast(30f)
            }
            row("Bán kính phụ (khi chuyển đổi): ${js.alternateRadiusDp.toInt()}dp   [ + ]") {
                js.alternateRadiusDp = (js.alternateRadiusDp + 10f).coerceAtMost(300f)
            }
        }
        row("Đóng") {
            fl.post { joystickPanel?.let { fl.removeView(it) }; joystickPanel = null }
        }

        val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.topMargin = 120
        lp.leftMargin = 24
        fl.addView(panel, lp)
        joystickPanel = panel
    }



    private var resolutionPanel: View? = null

    /** Bảng "📐" — bật/tắt độ phân giải ảo riêng cho game này (cần root/Shizuku). */
    fun toggleResolutionSettingsPanel(profile: GameProfile, hasRoot: Boolean, onChanged: () -> Unit) {
        val fl = rootView ?: return
        runOnUi {
            resolutionPanel?.let { fl.removeView(it); resolutionPanel = null; return@runOnUi }
            renderResolutionPanel(fl, profile, hasRoot, onChanged)
        }
    }

    private fun renderResolutionPanel(fl: FrameLayout, profile: GameProfile, hasRoot: Boolean, onChanged: () -> Unit) {
        resolutionPanel?.let { fl.removeView(it) }
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xEE0B0F14.toInt())
            setPadding(30, 24, 30, 24)
        }
        fun row(text: String, action: () -> Unit) {
            panel.addView(TextView(context).apply {
                this.text = text
                setTextColor(0xFFEAF2FA.toInt())
                textSize = 12.5f
                setPadding(6, 12, 6, 12)
                setOnClickListener {
                    action()
                    onChanged()
                    renderResolutionPanel(fl, profile, hasRoot, onChanged)
                }
            })
        }
        panel.addView(TextView(context).apply {
            text = if (hasRoot) "✅ Thiết bị đã root — có thể đổi độ phân giải" else "⚠ Chưa phát hiện root — bấm Bật cũng sẽ không có tác dụng"
            setTextColor(if (hasRoot) 0xFF7CFF6B.toInt() else 0xFFFF5C6A.toInt())
            textSize = 11.5f
            setPadding(6, 0, 6, 10)
        })
        row("📐 Độ phân giải ảo: ${if (profile.customResolutionEnabled) "ĐANG BẬT ✅" else "ĐANG TẮT"}") {
            profile.customResolutionEnabled = !profile.customResolutionEnabled
        }
        row("Chiều rộng: ${profile.customWidth}px   [ − ]") {
            profile.customWidth = (profile.customWidth - 40).coerceAtLeast(400)
        }
        row("Chiều rộng: ${profile.customWidth}px   [ + ]") {
            profile.customWidth = (profile.customWidth + 40).coerceAtMost(2560)
        }
        row("Chiều cao: ${profile.customHeight}px   [ − ]") {
            profile.customHeight = (profile.customHeight - 40).coerceAtLeast(600)
        }
        row("Chiều cao: ${profile.customHeight}px   [ + ]") {
            profile.customHeight = (profile.customHeight + 40).coerceAtMost(3840)
        }
        row("Mật độ (DPI): ${profile.customDensity}   [ − ]") {
            profile.customDensity = (profile.customDensity - 20).coerceAtLeast(120)
        }
        row("Mật độ (DPI): ${profile.customDensity}   [ + ]") {
            profile.customDensity = (profile.customDensity + 20).coerceAtMost(640)
        }
        panel.addView(TextView(context).apply {
            text = "Vào lại game này sẽ tự áp độ phân giải trên. Thoát ra ngoài (về màn hình chính/app khác) sẽ tự trả về bình thường."
            setTextColor(0xFF9FB3C8.toInt())
            textSize = 10.5f
            setPadding(6, 8, 6, 4)
        })
        row("Đóng") {
            fl.post { resolutionPanel?.let { fl.removeView(it) }; resolutionPanel = null }
        }

        val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.topMargin = 120
        lp.leftMargin = 24
        fl.addView(panel, lp)
        resolutionPanel = panel
    }

    /** Bảng chọn 1 nút đã có sẵn để gán cho chuột trái/phải. */
    fun showButtonPicker(buttons: List<MappedButton>, onPick: (MappedButton) -> Unit) {
        val fl = rootView ?: return
        runOnUi {
            val panel = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setBackgroundColor(0xEE0B0F14.toInt())
                setPadding(30, 24, 30, 24)
            }
            if (buttons.isEmpty()) {
                panel.addView(TextView(context).apply {
                    text = "Chưa có nút nào — hãy thêm nút trước"
                    setTextColor(0xFFFFFFFF.toInt())
                    textSize = 12.5f
                })
            }
            buttons.forEach { b ->
                panel.addView(TextView(context).apply {
                    text = (b.label.ifBlank { "Nút" }) + "  (" + KeyNames.name(b.keyCode) + ")"
                    setTextColor(0xFFEAF2FA.toInt())
                    textSize = 12.5f
                    setPadding(6, 10, 6, 10)
                    setOnClickListener {
                        onPick(b)
                        fl.removeView(panel)
                    }
                })
            }
            val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            lp.gravity = Gravity.TOP or Gravity.START
            lp.topMargin = 120
            lp.leftMargin = 220
            fl.addView(panel, lp)
        }
    }

    fun closeMouseSettingsPanel() {
        runOnUi { settingsPanel?.let { rootView?.removeView(it) }; settingsPanel = null }
    }

    /**
     * Logo tròn nhỏ nổi trên màn hình khi đang chơi — kéo được, bấm vào để mở
     * menu nhanh (giống nút "G" của GG Mouse Pro). Vì overlay lúc này chỉ cho
     * chạm vào đúng vùng logo/menu (xem OnComputeInternalInsetsListener ở
     * trên), ngón tay chạm chỗ khác vẫn xuyên xuống game bình thường.
     */
    private fun addFloatingBubble(parent: FrameLayout, profile: GameProfile, screenW: Int, screenH: Int) {
        val size = dp(42f).toInt()
        val bubble = TextView(context).apply {
            text = "G"
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 15f
            alpha = 0.85f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xCC1478A8.toInt())
                setStroke(2, 0xFFEAF2FA.toInt())
            }
        }
        val lp = FrameLayout.LayoutParams(size, size)
        lp.leftMargin = (bubbleXPercent * screenW - size / 2f).toInt().coerceIn(0, screenW - size)
        lp.topMargin = (bubbleYPercent * screenH).toInt().coerceIn(0, screenH - size)
        parent.addView(bubble, lp)
        bubbleView = bubble
        setTouchableRect("bubble", lp.leftMargin, lp.topMargin, size, size)

        var downRawX = 0f; var downRawY = 0f
        var startLeft = 0; var startTop = 0
        var moved = false
        bubble.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX; downRawY = event.rawY
                    startLeft = lp.leftMargin; startTop = lp.topMargin
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    lp.leftMargin = (startLeft + dx).coerceIn(0, screenW - size)
                    lp.topMargin = (startTop + dy).coerceIn(0, screenH - size)
                    v.layoutParams = lp
                    bubbleXPercent = (lp.leftMargin + size / 2f) / screenW
                    bubbleYPercent = lp.topMargin.toFloat() / screenH
                    setTouchableRect("bubble", lp.leftMargin, lp.topMargin, size, size)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleBubbleMenu(parent, profile, bubble, lp, size, screenW, screenH)
                    true
                }
                else -> false
            }
        }
    }

    private fun toggleBubbleMenu(
        parent: FrameLayout,
        profile: GameProfile,
        bubble: View,
        bubbleLp: FrameLayout.LayoutParams,
        bubbleSize: Int,
        screenW: Int,
        screenH: Int
    ) {
        bubbleMenu?.let {
            parent.removeView(it)
            bubbleMenu = null
            clearTouchableRect("menu")
            return
        }
        val items = listOf(
            "✎  Sửa keymap" to { onEditRequestedFromBubble?.invoke(profile); Unit },
            "👁  ${if (gameplayVisible) "Ẩn nút ảo" else "Hiện nút ảo"}" to { toggleGameplayVisibility() }
        )
        val menu = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xEE0B0F14.toInt())
            setPadding(20, 12, 20, 12)
        }
        items.forEach { (label, action) ->
            menu.addView(TextView(context).apply {
                text = label
                setTextColor(0xFFEAF2FA.toInt())
                textSize = 12.5f
                setPadding(8, 12, 8, 12)
                setOnClickListener {
                    action()
                    parent.removeView(menu)
                    bubbleMenu = null
                    clearTouchableRect("menu")
                }
            })
        }
        val menuWidthPx = dp(170f).toInt()
        val menuHeightEstimate = dp((items.size * 40).toFloat()).toInt()
        val mlp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        mlp.leftMargin = (bubbleLp.leftMargin + bubbleSize / 2 - menuWidthPx / 2).coerceIn(0, (screenW - menuWidthPx).coerceAtLeast(0))
        mlp.topMargin = (bubbleLp.topMargin + bubbleSize + 8).coerceAtMost(screenH - menuHeightEstimate)
        parent.addView(menu, mlp)
        bubbleMenu = menu
        setTouchableRect("menu", mlp.leftMargin, mlp.topMargin, menuWidthPx, menuHeightEstimate)
    }

    private fun toggleGameplayVisibility() {
        gameplayVisible = !gameplayVisible
        gameplayViews.forEach { it.visibility = if (gameplayVisible) View.VISIBLE else View.INVISIBLE }
    }

    fun removeAll() {
        rootView?.let { runOnUi { windowManager.removeView(it) } }
        rootView = null
    }

    companion object {
        // Giá trị hằng số công khai, ổn định của nền tảng Android cho
        // ViewTreeObserver.InternalInsetsInfo.TOUCHABLE_INSETS_* (lớp này bị
        // @hide nên không truy cập trực tiếp được, phải khai lại giá trị).
        private const val TOUCHABLE_INSETS_FRAME = 0
        private const val TOUCHABLE_INSETS_REGION = 3
    }
}
