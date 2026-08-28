package com.vnkeymapper.app.data

import android.content.Context
import com.vnkeymapper.app.model.ButtonBehavior
import com.vnkeymapper.app.model.ButtonShape
import com.vnkeymapper.app.model.GameProfile
import com.vnkeymapper.app.model.JoystickConfig
import com.vnkeymapper.app.model.MacroConfig
import com.vnkeymapper.app.model.MacroStep
import com.vnkeymapper.app.model.MappedButton
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lưu danh sách cấu hình (GameProfile) dưới dạng JSON trong bộ nhớ riêng của app.
 * Không dùng thư viện ngoài (Gson/Room) để tránh phụ thuộc thêm.
 */
class ProfileRepository(private val context: Context) {

    private val file: File
        get() = File(context.filesDir, "profiles.json")

    fun getAll(): MutableList<GameProfile> {
        if (!file.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(file.readText())
            val list = mutableListOf<GameProfile>()
            for (i in 0 until arr.length()) list.add(profileFromJson(arr.getJSONObject(i)))
            list
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    fun getForPackage(pkg: String): GameProfile? = getAll().find { it.packageName == pkg }

    fun save(profile: GameProfile) {
        val all = getAll()
        val idx = all.indexOfFirst { it.packageName == profile.packageName }
        if (idx >= 0) all[idx] = profile else all.add(profile)
        writeAll(all)
    }

    fun delete(pkg: String) {
        val all = getAll().filterNot { it.packageName == pkg }.toMutableList()
        writeAll(all)
    }

    private fun writeAll(list: List<GameProfile>) {
        val arr = JSONArray()
        list.forEach { arr.put(profileToJson(it)) }
        file.writeText(arr.toString())
    }

    private fun profileToJson(p: GameProfile): JSONObject = JSONObject().apply {
        put("packageName", p.packageName)
        put("appName", p.appName)
        put("mouseAimEnabled", p.mouseAimEnabled)
        put("mouseSensitivity", p.mouseSensitivity)
        put("mouseSensitivityX", p.mouseSensitivityX)
        put("mouseSensitivityY", p.mouseSensitivityY)
        put("invertY", p.invertY)
        put("crosshairXPercent", p.crosshairXPercent)
        put("crosshairYPercent", p.crosshairYPercent)
        put("lookRadiusDp", p.lookRadiusDp)
        put("leftClickButtonId", p.leftClickButtonId ?: JSONObject.NULL)
        put("rightClickButtonId", p.rightClickButtonId ?: JSONObject.NULL)
        put("mouseToggleKey", p.mouseToggleKey)
        put("mouseResetKey", p.mouseResetKey)
        put("lookOnlyReleaseAtEdge", p.lookOnlyReleaseAtEdge)
        put("customResolutionEnabled", p.customResolutionEnabled)
        put("customWidth", p.customWidth)
        put("customHeight", p.customHeight)
        put("customDensity", p.customDensity)
        val btnArr = JSONArray()
        p.buttons.forEach { b ->
            btnArr.put(JSONObject().apply {
                put("id", b.id)
                put("label", b.label)
                put("xPercent", b.xPercent)
                put("yPercent", b.yPercent)
                put("sizeDp", b.sizeDp)
                put("keyCode", b.keyCode)
                put("behavior", b.behavior.name)
                put("shape", b.shape.name)
                put("alpha", b.alpha)
            })
        }
        put("buttons", btnArr)
        val jsArr = JSONArray()
        p.joysticks.forEach { j ->
            jsArr.put(JSONObject().apply {
                put("id", j.id)
                put("xPercent", j.xPercent)
                put("yPercent", j.yPercent)
                put("radiusDp", j.radiusDp)
                put("upKey", j.upKey)
                put("downKey", j.downKey)
                put("leftKey", j.leftKey)
                put("rightKey", j.rightKey)
                put("controlType", j.controlType)
                put("stopOnOppositeDirection", j.stopOnOppositeDirection)
                put("radiusSwitchMode", j.radiusSwitchMode)
                put("radiusSwitchHotkey", j.radiusSwitchHotkey)
                put("alternateRadiusDp", j.alternateRadiusDp)
            })
        }
        put("joysticks", jsArr)
        val macroArr = JSONArray()
        p.macros.forEach { m ->
            val stepsArr = JSONArray()
            m.steps.forEach { s ->
                stepsArr.put(JSONObject().apply {
                    put("buttonId", s.buttonId)
                    put("delayAfterMs", s.delayAfterMs)
                })
            }
            macroArr.put(JSONObject().apply {
                put("id", m.id)
                put("label", m.label)
                put("triggerKey", m.triggerKey)
                put("steps", stepsArr)
            })
        }
        put("macros", macroArr)
        put("crosshairShape", p.crosshairShape.name)
        put("crosshairColor", p.crosshairColor)
    }

    private fun profileFromJson(o: JSONObject): GameProfile {
        val buttons = mutableListOf<MappedButton>()
        val btnArr = o.optJSONArray("buttons") ?: JSONArray()
        for (i in 0 until btnArr.length()) {
            val b = btnArr.getJSONObject(i)
            buttons.add(
                MappedButton(
                    id = b.getString("id"),
                    label = b.optString("label", ""),
                    xPercent = b.getDouble("xPercent").toFloat(),
                    yPercent = b.getDouble("yPercent").toFloat(),
                    sizeDp = b.optDouble("sizeDp", 64.0).toFloat(),
                    keyCode = b.optInt("keyCode", 0),
                    behavior = ButtonBehavior.valueOf(b.optString("behavior", "TAP")),
                    shape = ButtonShape.valueOf(b.optString("shape", "CIRCLE")),
                    alpha = b.optDouble("alpha", 0.55).toFloat()
                )
            )
        }
        val joysticks = mutableListOf<JoystickConfig>()
        val jsArr = o.optJSONArray("joysticks") ?: JSONArray()
        for (i in 0 until jsArr.length()) {
            val j = jsArr.getJSONObject(i)
            joysticks.add(
                JoystickConfig(
                    id = j.getString("id"),
                    xPercent = j.getDouble("xPercent").toFloat(),
                    yPercent = j.getDouble("yPercent").toFloat(),
                    radiusDp = j.optDouble("radiusDp", 60.0).toFloat(),
                    upKey = j.optInt("upKey"),
                    downKey = j.optInt("downKey"),
                    leftKey = j.optInt("leftKey"),
                    rightKey = j.optInt("rightKey"),
                    controlType = j.optString("controlType", "WASD"),
                    stopOnOppositeDirection = j.optBoolean("stopOnOppositeDirection", false),
                    radiusSwitchMode = j.optString("radiusSwitchMode", "NONE"),
                    radiusSwitchHotkey = j.optInt("radiusSwitchHotkey", 0),
                    alternateRadiusDp = j.optDouble("alternateRadiusDp", 120.0).toFloat()
                )
            )
        }
        val macros = mutableListOf<MacroConfig>()
        val macroArr = o.optJSONArray("macros") ?: JSONArray()
        for (i in 0 until macroArr.length()) {
            val m = macroArr.getJSONObject(i)
            val steps = mutableListOf<MacroStep>()
            val stepsArr = m.optJSONArray("steps") ?: JSONArray()
            for (j in 0 until stepsArr.length()) {
                val s = stepsArr.getJSONObject(j)
                steps.add(MacroStep(buttonId = s.getString("buttonId"), delayAfterMs = s.optLong("delayAfterMs", 150)))
            }
            macros.add(
                MacroConfig(
                    id = m.getString("id"),
                    label = m.optString("label", "Macro"),
                    triggerKey = m.optInt("triggerKey"),
                    steps = steps
                )
            )
        }
        return GameProfile(
            packageName = o.getString("packageName"),
            appName = o.optString("appName", ""),
            buttons = buttons,
            joysticks = joysticks,
            macros = macros,
            mouseAimEnabled = o.optBoolean("mouseAimEnabled", false),
            mouseSensitivity = o.optDouble("mouseSensitivity", 1.2).toFloat(),
            mouseSensitivityX = o.optDouble("mouseSensitivityX", 320.0).toFloat(),
            mouseSensitivityY = o.optDouble("mouseSensitivityY", 320.0).toFloat(),
            invertY = o.optBoolean("invertY", false),
            crosshairXPercent = o.optDouble("crosshairXPercent", 0.55).toFloat(),
            crosshairYPercent = o.optDouble("crosshairYPercent", 0.45).toFloat(),
            crosshairShape = ButtonShape.valueOf(o.optString("crosshairShape", "CIRCLE")),
            crosshairColor = o.optString("crosshairColor", "#FFB454"),
            lookRadiusDp = o.optDouble("lookRadiusDp", 220.0).toFloat(),
            leftClickButtonId = if (o.isNull("leftClickButtonId")) null else o.optString("leftClickButtonId"),
            rightClickButtonId = if (o.isNull("rightClickButtonId")) null else o.optString("rightClickButtonId"),
            mouseToggleKey = o.optInt("mouseToggleKey", 0),
            mouseResetKey = o.optInt("mouseResetKey", 0),
            lookOnlyReleaseAtEdge = o.optBoolean("lookOnlyReleaseAtEdge", false),
            customResolutionEnabled = o.optBoolean("customResolutionEnabled", false),
            customWidth = o.optInt("customWidth", 1280),
            customHeight = o.optInt("customHeight", 720),
            customDensity = o.optInt("customDensity", 320)
        )
    }
}
