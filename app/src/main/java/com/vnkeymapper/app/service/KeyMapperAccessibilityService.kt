package com.vnkeymapper.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.app.NotificationChannel
import android.app.NotificationManager
import android.graphics.Path
import android.graphics.PointF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.vnkeymapper.app.data.ProfileRepository
import com.vnkeymapper.app.model.GameProfile
import com.vnkeymapper.app.model.JoystickConfig
import com.vnkeymapper.app.model.MappedButton
import com.vnkeymapper.app.model.ButtonBehavior
import com.vnkeymapper.app.model.MacroConfig
import com.vnkeymapper.app.model.MacroStep
import com.vnkeymapper.app.overlay.OverlayController
import com.vnkeymapper.app.util.ResolutionManager
import kotlin.math.sqrt

/**
 * Trái tim của app: dùng AccessibilityService với cờ FLAG_REQUEST_FILTER_KEY_EVENTS
 * để "nghe" được phím từ bàn phím rời (Bluetooth/USB) ở bất kỳ app nào, sau đó
 * dùng dispatchGesture() để giả lập chạm màn hình tại vị trí nút ảo tương ứng.
 *
 * LƯU Ý: chuột rời khi cắm vào Android sẽ tự động điều khiển 1 con trỏ và bấm
 * trái = chạm (theo cơ chế pointer icon có sẵn của hệ điều hành), nên phần lớn
 * game hỗ trợ chạm đã dùng được chuột ngay mà không cần app này. App này tập
 * trung xử lý bàn phím (WASD, phím kỹ năng...) vì đó là phần Android không tự
 * hỗ trợ cho game chạm.
 */
class KeyMapperAccessibilityService : AccessibilityService() {

    companion object {
        var instance: KeyMapperAccessibilityService? = null
    }

    lateinit var overlayController: OverlayController
        private set
    private lateinit var repo: ProfileRepository
    private var currentProfile: GameProfile? = null
    private var editModeProfile: GameProfile? = null

    // Phím đang chờ được gán cho 1 nút (khi người dùng bấm nút ở chế độ chỉnh sửa)
    private var pendingBindButton: MappedButton? = null
    private var pendingBindJoystickField: Pair<JoystickConfig, String>? = null // (joystick, "up"/"down"/"left"/"right")

    private val pressedDirectionKeysOrder = mutableListOf<Int>() // thứ tự bấm, dùng cho "ai bấm sau thắng"
    private val radiusSwitchedJoysticks = mutableSetOf<String>()
    private val handler = Handler(Looper.getMainLooper())

    private data class ActiveStroke(var descriptor: GestureDescription.StrokeDescription, var point: PointF)
    private val activeStrokes = mutableMapOf<String, ActiveStroke>()

    override fun onServiceConnected() {
        instance = this
        repo = ProfileRepository(this)
        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or AccessibilityServiceInfo.DEFAULT
            notificationTimeout = 100
        }
        serviceInfo = info
        startAsForegroundService()
        overlayController = OverlayController(this)
        overlayController.onButtonTapInEdit = { btn -> startBinding(btn) }
        overlayController.onJoystickBindDirectionKey = { js, field -> startBindingJoystick(js, field) }
        overlayController.onJoystickBindRadiusHotkey = { js -> startBindingGeneric { key -> js.radiusSwitchHotkey = key } }
        overlayController.onAddButtonClicked = {
            addButtonToEditProfile(
                MappedButton(label = "Nut", xPercent = 0.5f, yPercent = 0.5f)
            )
        }
        overlayController.onAddJoystickClicked = {
            addJoystickToEditProfile(JoystickConfig(xPercent = 0.2f, yPercent = 0.7f))
        }
        overlayController.onAddMacroClicked = { startMacroCreation() }
        overlayController.onAddComponentClicked = { overlayController.showAddComponentGrid() }
        overlayController.onUnsupportedComponentClicked = { label ->
            toast("\"$label\" chưa được hỗ trợ trong bản này")
        }
        overlayController.onSaveClicked = { exitEditModeAndSave() }
        overlayController.onCrosshairMoved = { x, y ->
            editModeProfile?.let { it.crosshairXPercent = x; it.crosshairYPercent = y }
        }
        overlayController.onMouseSettingsClicked = { openMouseSettings() }
        overlayController.onResolutionSettingsClicked = { openResolutionSettings() }
        overlayController.onEditRequestedFromBubble = { profile -> enterEditMode(profile) }
    }

    private fun openResolutionSettings() {
        val profile = editModeProfile ?: return
        overlayController.toggleResolutionSettingsPanel(
            profile = profile,
            hasRoot = ResolutionManager.hasRoot(),
            onChanged = { }
        )
    }

    // ---------- Ngắm bằng chuột (kiểu GG Mouse Pro) ----------

    private var mouseAimActiveFor: GameProfile? = null
    private var lookAnchor: PointF? = null
    private var lookCurrentPoint: PointF? = null
    private val LOOK_STROKE_ID = "MOUSE_LOOK"

    private fun openMouseSettings() {
        val profile = editModeProfile ?: return
        overlayController.toggleMouseSettingsPanel(
            profile = profile,
            onBindLeftClick = {
                overlayController.showButtonPicker(profile.buttons) { btn ->
                    profile.leftClickButtonId = btn.id
                    toast("Chuột trái → \"${btn.label}\"")
                }
            },
            onBindRightClick = {
                overlayController.showButtonPicker(profile.buttons) { btn ->
                    profile.rightClickButtonId = btn.id
                    toast("Chuột phải → \"${btn.label}\"")
                }
            },
            onBindToggleKey = { startBindingGeneric { key -> profile.mouseToggleKey = key } },
            onBindResetKey = { startBindingGeneric { key -> profile.mouseResetKey = key } },
            onChanged = {
                // Bật/tắt lại hiển thị crosshair nếu vừa bật mouseAimEnabled trong lúc sửa
                overlayController.showProfile(profile, editMode = true)
            }
        )
    }

    private fun enableMouseAimFor(profile: GameProfile) {
        if (!profile.mouseAimEnabled) return
        if (mouseAimActiveFor === profile) return
        mouseAimActiveFor = profile
        val anchor = screenPoint(profile.crosshairXPercent, profile.crosshairYPercent)
        lookAnchor = anchor
        lookCurrentPoint = anchor
        overlayController.enableMouseAim(
            onDelta = { dx, dy -> handleMouseDelta(profile, dx, dy) },
            onLeftButton = { pressed -> handleMouseClick(profile.leftClickButtonId, pressed) },
            onRightButton = { pressed -> handleMouseClick(profile.rightClickButtonId, pressed) }
        )
    }

    private fun disableMouseAimIfActive() {
        if (mouseAimActiveFor == null) return
        mouseAimActiveFor = null
        overlayController.disableMouseAim()
        endHold(LOOK_STROKE_ID)
        lookAnchor = null
        lookCurrentPoint = null
    }

    /**
     * dx, dy: chuyển động TƯƠNG ĐỐI của chuột kể từ lần trước (đơn vị px màn
     * hình ảo mà hệ thống báo về, không phải px thật của con trỏ vì con trỏ
     * đã bị ẩn khi đang "capture"). Ta cộng dồn vào 1 điểm ảo quanh vị trí
     * "điểm neo" (crosshair) rồi liên tục vuốt (continueStroke) điểm đó —
     * y hệt cách vuốt màn hình để xoay góc nhìn trong game FPS di động.
     * Khi điểm ảo đi quá xa điểm neo, ta "nhấc ngón tay ảo" lên và đặt lại ở
     * điểm neo để có thể xoay liên tục vô hạn (giống nhấc chuột thật để vuốt
     * tiếp nhiều lần).
     */
    private fun handleMouseDelta(profile: GameProfile, rawDx: Float, rawDy: Float) {
        val anchor = lookAnchor ?: return
        val cur = lookCurrentPoint ?: anchor
        val sensX = profile.mouseSensitivityX / 300f
        val sensY = profile.mouseSensitivityY / 300f
        val dy = if (profile.invertY) -rawDy else rawDy
        val nx = cur.x + rawDx * sensX
        val ny = cur.y + dy * sensY

        val radiusPx = profile.lookRadiusDp * resources.displayMetrics.density
        val ddx = nx - anchor.x
        val ddy = ny - anchor.y
        val dist = sqrt(ddx * ddx + ddy * ddy)

        val target: PointF
        if (dist > radiusPx) {
            if (profile.lookOnlyReleaseAtEdge) {
                // "Chỉ nhả khi chạm biên": BẬT -> nhấc ngón ảo lên và đặt lại
                // ở điểm neo ngay khi vượt bán kính (để xoay liên tục vô hạn).
                endHold(LOOK_STROKE_ID)
                lookCurrentPoint = anchor
                startHold(LOOK_STROKE_ID, anchor)
                return
            } else {
                // TẮT -> giữ ngón ảo đứng yên ở đúng biên bán kính, không tự
                // nhấc lên (giống vuốt tới rìa rồi dừng tay lại, không lặp).
                val scale = radiusPx / dist
                target = PointF(anchor.x + ddx * scale, anchor.y + ddy * scale)
            }
        } else {
            target = PointF(nx, ny)
        }

        lookCurrentPoint = target
        val active = activeStrokes[LOOK_STROKE_ID]
        if (active == null) {
            startHold(LOOK_STROKE_ID, target)
        } else {
            val path = Path().apply { moveTo(active.point.x, active.point.y); lineTo(target.x, target.y) }
            val newStroke = active.descriptor.continueStroke(path, 0, 16, true)
            dispatchGesture(GestureDescription.Builder().addStroke(newStroke).build(), null, null)
            active.descriptor = newStroke
            active.point = target
        }
    }

    private fun handleMouseClick(buttonId: String?, pressed: Boolean) {
        val profile = currentProfile ?: return
        val btn = profile.buttons.find { it.id == buttonId } ?: return
        if (pressed) handleButtonDown(btn) else handleButtonUp(btn)
    }

    /**
     * Chạy dưới dạng "foreground service" kèm 1 thông báo nhỏ, bền — giúp
     * tiến trình app được hệ điều hành ưu tiên giữ lại hơn khi máy thiếu RAM
     * lúc chơi game nặng (thay vì bị coi là app nền bình thường và dễ bị dọn
     * trước). Đây là cơ chế chính thức của Android, không phải mẹo lách.
     * Vẫn có thể bị 1 số hãng máy (Xiaomi/Oppo/Vivo...) tự ý tắt nếu bạn
     * không bật thêm "Tự khởi động"/"Không tối ưu hoá pin" cho app trong cài
     * đặt riêng của hãng — xem README.
     */
    private fun startAsForegroundService() {
        val channelId = "keymapper_running"
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Keymapper đang chạy", NotificationManager.IMPORTANCE_MIN)
            channel.setShowBadge(false)
            nm?.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Keymapper VN đang hoạt động")
            .setContentText("Đang ánh xạ phím cho game")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this, 1001, notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(1001, notification)
            }
        } catch (e: Exception) {
            // Một số ROM/điều kiện có thể chặn startForeground — bỏ qua, service
            // vẫn hoạt động như AccessibilityService bình thường, chỉ là không
            // được ưu tiên RAM cao hơn.
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (editModeProfile != null) return // đang chỉnh sửa thì không tự đổi profile
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        // Rời khỏi game trước đó (nếu có bật độ phân giải ảo) -> trả về bình thường
        val previous = currentProfile
        if (previous != null && previous.packageName != pkg && previous.customResolutionEnabled) {
            applyResolutionInBackground { ResolutionManager.resetResolution() }
        }

        disableMouseAimIfActive()
        val profile = repo.getForPackage(pkg)
        currentProfile = profile
        if (profile != null) {
            overlayController.showProfile(profile, editMode = false)
            if (profile.mouseAimEnabled) enableMouseAimFor(profile)
            if (profile.customResolutionEnabled) {
                applyResolutionInBackground {
                    ResolutionManager.applyCustomResolution(profile.customWidth, profile.customHeight, profile.customDensity)
                }
            }
        } else {
            overlayController.hide()
        }
    }

    /** wm size/density là lệnh shell -> không chạy trên main thread. */
    private fun applyResolutionInBackground(action: () -> Boolean) {
        Thread {
            val ok = try { action() } catch (e: Exception) { false }
            if (!ok) toast("Không đổi được độ phân giải — máy cần root (hoặc Shizuku) để dùng tính năng này")
        }.start()
    }

    // ---------- Chế độ chỉnh sửa (gọi từ MainActivity) ----------

    fun enterEditMode(profile: GameProfile) {
        disableMouseAimIfActive()
        editModeProfile = profile
        currentProfile = profile
        overlayController.showProfile(profile, editMode = true)
    }

    fun exitEditModeAndSave() {
        val profile = editModeProfile ?: return
        repo.save(profile)
        editModeProfile = null
        overlayController.showProfile(profile, editMode = false)
        if (profile.mouseAimEnabled) enableMouseAimFor(profile)
        toast("Đã lưu cấu hình cho ${profile.appName}")
    }

    fun addButtonToEditProfile(button: MappedButton) {
        val profile = editModeProfile ?: return
        profile.buttons.add(button)
        overlayController.showProfile(profile, editMode = true)
    }

    fun addJoystickToEditProfile(js: JoystickConfig) {
        val profile = editModeProfile ?: return
        profile.joysticks.add(js)
        overlayController.showProfile(profile, editMode = true)
    }

    fun removeButtonFromEditProfile(id: String) {
        val profile = editModeProfile ?: return
        profile.buttons.removeAll { it.id == id }
        overlayController.showProfile(profile, editMode = true)
    }

    private fun startBinding(btn: MappedButton) {
        pendingBindButton = btn
        toast("Nhấn 1 phím bất kỳ trên bàn phím để gán cho nút \"${btn.label.ifBlank { "?" }}\"")
    }

    private fun startBindingJoystick(js: JoystickConfig, field: String) {
        pendingBindJoystickField = js to field
        toast("Nhấn phím để gán cho hướng \"$field\" của joystick")
    }

    /** Gán 1 phím bất kỳ vào 1 chỗ tuỳ ý (dùng cho phím bật/tắt chuột, phím nóng đổi bán kính...). */
    private var pendingGenericBind: ((Int) -> Unit)? = null
    private fun startBindingGeneric(setter: (Int) -> Unit) {
        pendingGenericBind = setter
        toast("Nhấn 1 phím bất kỳ để gán")
    }

    // ---------- Macro (1 phím chạy 1 chuỗi thao tác từ các nút đã có) ----------

    private var macroBeingBuilt: MacroConfig? = null
    private var pendingMacroTrigger: MacroConfig? = null

    private fun startMacroCreation() {
        val profile = editModeProfile ?: return
        if (profile.buttons.isEmpty()) {
            toast("Hãy thêm ít nhất 1 nút trước khi tạo macro")
            return
        }
        val macro = MacroConfig(label = "Macro ${profile.macros.size + 1}")
        macroBeingBuilt = macro
        toast("Chọn từng nút theo đúng thứ tự macro sẽ chạy. Xong thì nhấn 1 phím bất kỳ để làm phím kích hoạt.")
        pickNextMacroStep(profile, macro)
    }

    private fun pickNextMacroStep(profile: GameProfile, macro: MacroConfig) {
        pendingMacroTrigger = macro
        overlayController.showButtonPicker(profile.buttons) { btn ->
            macro.steps.add(MacroStep(buttonId = btn.id))
            toast("Bước ${macro.steps.size}: \"${btn.label}\". Chọn tiếp hoặc nhấn phím để hoàn tất.")
            pickNextMacroStep(profile, macro)
        }
    }

    private fun runMacro(profile: GameProfile, macro: MacroConfig) {
        var cumulative = 0L
        macro.steps.forEach { step ->
            val btn = profile.buttons.find { it.id == step.buttonId } ?: return@forEach
            handler.postDelayed({ dispatchTap(screenPoint(btn.xPercent, btn.yPercent)) }, cumulative)
            cumulative += step.delayAfterMs
        }
    }

    // ---------- Bắt phím vật lý ----------

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Ưu tiên: nếu đang chờ gán phím cho 1 nút/joystick
        if (event.action == KeyEvent.ACTION_DOWN) {
            pendingGenericBind?.let {
                it(event.keyCode)
                pendingGenericBind = null
                editModeProfile?.let { p -> overlayController.showProfile(p, editMode = true) }
                toast("Đã gán phím")
                return true
            }
            pendingBindButton?.let {
                it.keyCode = event.keyCode
                pendingBindButton = null
                editModeProfile?.let { p -> overlayController.showProfile(p, editMode = true) }
                toast("Đã gán phím ${event.keyCode} cho nút")
                return true
            }
            pendingBindJoystickField?.let { (js, field) ->
                when (field) {
                    "up" -> js.upKey = event.keyCode
                    "down" -> js.downKey = event.keyCode
                    "left" -> js.leftKey = event.keyCode
                    "right" -> js.rightKey = event.keyCode
                }
                pendingBindJoystickField = null
                toast("Đã gán phím cho hướng $field")
                return true
            }
            pendingMacroTrigger?.let { macro ->
                macro.triggerKey = event.keyCode
                editModeProfile?.macros?.add(macro)
                pendingMacroTrigger = null
                macroBeingBuilt = null
                toast("Đã tạo \"${macro.label}\" — ${macro.steps.size} bước, phím kích hoạt: ${event.keyCode}")
                return true
            }
        }

        val profile = currentProfile ?: return super.onKeyEvent(event)
        if (editModeProfile != null) return super.onKeyEvent(event) // để phím hoạt động bình thường khi đang sửa

        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val macro = profile.macros.find { it.triggerKey == event.keyCode }
            if (macro != null) {
                runMacro(profile, macro)
                return true
            }
            if (profile.mouseToggleKey != 0 && event.keyCode == profile.mouseToggleKey) {
                if (mouseAimActiveFor != null) disableMouseAimIfActive() else enableMouseAimFor(profile)
                toast(if (mouseAimActiveFor != null) "Ngắm bằng chuột: BẬT" else "Ngắm bằng chuột: TẮT")
                return true
            }
            if (profile.mouseResetKey != 0 && event.keyCode == profile.mouseResetKey) {
                lookAnchor?.let { anchor ->
                    endHold(LOOK_STROKE_ID)
                    lookCurrentPoint = anchor
                    startHold(LOOK_STROKE_ID, anchor)
                }
                return true
            }
            for (js in profile.joysticks) {
                if (js.radiusSwitchMode == "TAP" && js.radiusSwitchHotkey != 0 && event.keyCode == js.radiusSwitchHotkey) {
                    val tmp = js.radiusDp
                    js.radiusDp = js.alternateRadiusDp
                    js.alternateRadiusDp = tmp
                    return true
                }
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP) {
            for (js in profile.joysticks) {
                if (js.radiusSwitchMode == "HOLD" && js.radiusSwitchHotkey != 0 && event.keyCode == js.radiusSwitchHotkey) {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        radiusSwitchedJoysticks.add(js.id)
                    } else if (event.action == KeyEvent.ACTION_UP) {
                        radiusSwitchedJoysticks.remove(js.id)
                    }
                    return true
                }
            }
        }

        for (js in profile.joysticks) {
            if (event.keyCode in listOf(js.upKey, js.downKey, js.leftKey, js.rightKey)) {
                handleJoystickKey(js, event)
                return true
            }
        }
        val button = profile.buttons.find { it.keyCode == event.keyCode }
        if (button != null) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) handleButtonDown(button)
                KeyEvent.ACTION_UP -> handleButtonUp(button)
            }
            return true
        }
        return super.onKeyEvent(event)
    }

    // ---------- Mô phỏng chạm ----------

    private fun screenPoint(xPercent: Float, yPercent: Float): PointF {
        val dm = resources.displayMetrics
        return PointF(xPercent * dm.widthPixels, yPercent * dm.heightPixels)
    }

    private fun handleButtonDown(button: MappedButton) {
        val p = screenPoint(button.xPercent, button.yPercent)
        when (button.behavior) {
            ButtonBehavior.TAP -> dispatchTap(p)
            ButtonBehavior.HOLD -> startHold(button.id, p)
        }
    }

    private fun handleButtonUp(button: MappedButton) {
        if (button.behavior == ButtonBehavior.HOLD) endHold(button.id)
    }

    private fun dispatchTap(p: PointF) {
        val path = Path().apply { moveTo(p.x, p.y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 50)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun startHold(id: String, p: PointF) {
        if (activeStrokes.containsKey(id)) return
        val path = Path().apply { moveTo(p.x, p.y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 400, true)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        activeStrokes[id] = ActiveStroke(stroke, p)
        scheduleContinuation(id, 380)
    }

    private fun endHold(id: String) {
        val active = activeStrokes.remove(id) ?: return
        val path = Path().apply { moveTo(active.point.x, active.point.y) }
        val endStroke = active.descriptor.continueStroke(path, 0, 16, false)
        dispatchGesture(GestureDescription.Builder().addStroke(endStroke).build(), null, null)
    }

    private fun scheduleContinuation(id: String, delayMs: Long) {
        handler.postDelayed({
            val active = activeStrokes[id] ?: return@postDelayed
            val path = Path().apply { moveTo(active.point.x, active.point.y) }
            val newStroke = active.descriptor.continueStroke(path, 0, delayMs + 20, true)
            dispatchGesture(GestureDescription.Builder().addStroke(newStroke).build(), null, null)
            active.descriptor = newStroke
            scheduleContinuation(id, delayMs)
        }, delayMs)
    }

    // ---------- Joystick ----------

    private fun handleJoystickKey(js: JoystickConfig, event: KeyEvent) {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                pressedDirectionKeysOrder.remove(event.keyCode)
                pressedDirectionKeysOrder.add(event.keyCode)
                updateJoystick(js)
            }
            KeyEvent.ACTION_UP -> {
                pressedDirectionKeysOrder.remove(event.keyCode)
                updateJoystick(js)
            }
        }
    }

    /** true = phím dương (phải/xuống) đang giữ, false = phím âm, null = không giữ phím nào. */
    private fun axisValue(posKey: Int, negKey: Int, stopOnOpposite: Boolean): Float {
        val posHeld = posKey in pressedDirectionKeysOrder
        val negHeld = negKey in pressedDirectionKeysOrder
        if (posHeld && negHeld) {
            if (stopOnOpposite) return 0f
            // Bấm hướng ngược lại trong khi vẫn giữ hướng cũ -> ưu tiên phím bấm SAU cùng
            return if (pressedDirectionKeysOrder.indexOf(posKey) > pressedDirectionKeysOrder.indexOf(negKey)) 1f else -1f
        }
        return when {
            posHeld -> 1f
            negHeld -> -1f
            else -> 0f
        }
    }

    private fun updateJoystick(js: JoystickConfig) {
        val dx = axisValue(js.rightKey, js.leftKey, js.stopOnOppositeDirection)
        val dy = axisValue(js.downKey, js.upKey, js.stopOnOppositeDirection)

        val center = screenPoint(js.xPercent, js.yPercent)
        val effectiveRadiusDp = if (js.id in radiusSwitchedJoysticks) js.alternateRadiusDp else js.radiusDp
        val radiusPx = effectiveRadiusDp * resources.displayMetrics.density

        if (dx == 0f && dy == 0f) {
            endHold(js.id)
            overlayController.moveJoystickKnob(js.id, 0f, 0f)
            return
        }
        val len = sqrt(dx * dx + dy * dy)
        val nx = dx / len
        val ny = dy / len
        val target = PointF(center.x + nx * radiusPx, center.y + ny * radiusPx)
        overlayController.moveJoystickKnob(js.id, nx * radiusPx, ny * radiusPx)

        val active = activeStrokes[js.id]
        if (active == null) {
            val path = Path().apply { moveTo(center.x, center.y); lineTo(target.x, target.y) }
            val stroke = GestureDescription.StrokeDescription(path, 0, 400, true)
            dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
            activeStrokes[js.id] = ActiveStroke(stroke, target)
            scheduleContinuation(js.id, 60)
        } else {
            val path = Path().apply { moveTo(active.point.x, active.point.y); lineTo(target.x, target.y) }
            val newStroke = active.descriptor.continueStroke(path, 0, 60, true)
            dispatchGesture(GestureDescription.Builder().addStroke(newStroke).build(), null, null)
            active.descriptor = newStroke
            active.point = target
        }
    }

    private fun toast(msg: String) {
        handler.post { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        disableMouseAimIfActive()
        currentProfile?.let { if (it.customResolutionEnabled) applyResolutionInBackground { ResolutionManager.resetResolution() } }
        overlayController.removeAll()
        super.onDestroy()
    }
}
