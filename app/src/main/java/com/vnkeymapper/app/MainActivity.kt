package com.vnkeymapper.app

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.vnkeymapper.app.data.ProfileRepository
import com.vnkeymapper.app.model.GameProfile
import com.vnkeymapper.app.service.KeyMapperAccessibilityService
import android.widget.TextView

class MainActivity : AppCompatActivity() {

    private lateinit var repo: ProfileRepository
    private lateinit var adapter: ProfileAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        repo = ProfileRepository(this)

        val recycler = findViewById<RecyclerView>(R.id.recyclerProfiles)
        recycler.layoutManager = LinearLayoutManager(this)
        adapter = ProfileAdapter(repo.getAll(),
            onEdit = { profile -> launchAndEdit(profile) },
            onDelete = { profile -> repo.delete(profile.packageName); refreshList() })
        recycler.adapter = adapter

        findViewById<MaterialButton>(R.id.btnEnableService).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<MaterialButton>(R.id.btnIgnoreBattery).setOnClickListener {
            requestIgnoreBatteryOptimizations()
        }

        findViewById<MaterialButton>(R.id.btnPickApp).setOnClickListener { showAppPicker() }
    }

    /**
     * Xin phép hệ thống KHÔNG tự tối ưu hoá pin (không tự dừng) cho app này —
     * API chính thức của Android, người dùng vẫn phải bấm "Cho phép" trong
     * hộp thoại hệ thống hiện ra.
     */
    private fun requestIgnoreBatteryOptimizations() {
        val pm = getSystemService(android.os.PowerManager::class.java)
        if (pm != null && !pm.isIgnoringBatteryOptimizations(packageName)) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = android.net.Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (e: Exception) {
                // Một số ROM (MIUI, ColorOS...) chặn intent này -> đưa người dùng
                // sang màn hình cài đặt pin chung để họ tự tìm và bật thủ công.
                Toast.makeText(this, "Máy này chặn yêu cầu trực tiếp — hãy vào Cài đặt > Pin > tìm Keymapper VN và chọn Không giới hạn", Toast.LENGTH_LONG).show()
                try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (e2: Exception) { }
            }
        } else {
            Toast.makeText(this, "App đã được bỏ qua tối ưu hoá pin rồi ✅", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshList()
        val enabled = isAccessibilityServiceEnabled()
        findViewById<TextView>(R.id.tvServiceStatus).text =
            if (enabled) "Trạng thái dịch vụ: ĐÃ BẬT ✅" else "Trạng thái dịch vụ: CHƯA BẬT ⚠️ (bấm nút 1 để bật)"
    }

    private fun refreshList() = adapter.update(repo.getAll())

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = "$packageName/${KeyMapperAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) if (splitter.next().equals(expected, ignoreCase = true)) return true
        return false
    }

    private fun showAppPicker() {
        val pm = packageManager
        val launchableApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }

        val names = launchableApps.map { it.loadLabel(pm).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Chọn game để gán phím")
            .setItems(names) { _, which ->
                val appInfo = launchableApps[which]
                val existing = repo.getForPackage(appInfo.packageName)
                if (existing != null) {
                    launchAndEdit(existing)
                } else {
                    showTemplatePicker(appInfo.packageName, names[which])
                }
            }
            .show()
    }

    private fun showTemplatePicker(packageName: String, appName: String) {
        val options = com.vnkeymapper.app.data.PresetTemplates.listNames().toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Bắt đầu từ đâu?")
            .setItems(options) { _, which ->
                val profile = com.vnkeymapper.app.data.PresetTemplates.build(which, packageName, appName)
                repo.save(profile)
                launchAndEdit(profile)
            }
            .show()
    }

    private fun launchAndEdit(profile: GameProfile) {
        if (!isAccessibilityServiceEnabled()) {
            Toast.makeText(this, "Hãy bật dịch vụ Accessibility trước (bước 1)", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(profile.packageName)
        if (launchIntent == null) {
            Toast.makeText(this, "Không mở được app này", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Đang mở ${profile.appName}. Dùng thanh công cụ nổi để thêm nút, kéo nút để đổi vị trí, bấm vào nút để gán phím.", Toast.LENGTH_LONG).show()
        startActivity(launchIntent)
        // Đợi app đích lên foreground rồi mới bật chế độ chỉnh sửa
        android.os.Handler(mainLooper).postDelayed({
            KeyMapperAccessibilityService.instance?.enterEditMode(profile)
        }, 1200)
    }
}
