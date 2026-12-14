package com.example.voicecontrolpro

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.voicecontrolpro.databinding.ActivityFeatureDetailBinding
import java.io.File

class FeatureDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFeatureDetailBinding
    private var featureId: Int = 1

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms.values.all { it }) {
            Toast.makeText(this, "تمام مجوزهای این بخش تایید شدند", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "لطفاً تمام مجوزها را برای اجرای صحیح تایید کنید", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFeatureDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        featureId = intent.getIntExtra("FEATURE_ID", 1)
        val prefs = getSharedPreferences("VoiceAppPrefs", Context.MODE_PRIVATE)

        setupUIForFeature(prefs)

        binding.btnPermissions.setOnClickListener {
            requestFeaturePermissions()
        }

        binding.rgCamera.setOnCheckedChangeListener { _, checkedId ->
            val useFront = (checkedId == R.id.rbFrontCamera)
            prefs.edit().putBoolean("USE_FRONT_CAMERA", useFront).apply()
        }

        binding.switchFeature.isChecked = prefs.getInt("ACTIVE_FEATURE", 0) == featureId

        binding.switchFeature.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (!hasRequiredPermissions()) {
                    binding.switchFeature.isChecked = false
                    Toast.makeText(this, "ابتدا دکمه تایید مجوزهای این بخش را بزنید", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }
                prefs.edit().putInt("ACTIVE_FEATURE", featureId).apply()

                if (featureId == 3) {
                    // برای ضبط صفحه نمایش ابتدا پنجره مجوز سیستم اندروید باز می‌شود
                    startActivity(Intent(this, ScreenPermissionActivity::class.java))
                } else {
                    val intent = Intent(this, VoiceControlService::class.java)
                    intent.putExtra("FEATURE_ID", featureId)
                    ContextCompat.startForegroundService(this, intent)
                }
                Toast.makeText(this, "سرویس این بخش فعال شد (اعلان در نوار بالا نمایش داده می‌شود)", Toast.LENGTH_SHORT).show()
            } else {
                if (prefs.getInt("ACTIVE_FEATURE", 0) == featureId) {
                    prefs.edit().putInt("ACTIVE_FEATURE", 0).apply()
                    stopService(Intent(this, VoiceControlService::class.java))
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loadPrivateRecordings()
    }

    private fun setupUIForFeature(prefs: android.content.SharedPreferences) {
        when (featureId) {
            1 -> {
                binding.tvFeatureTitle.text = "۱. ضبط صدا با فرمان صوتی"
                binding.tvGuide.text = """
                    راهنمای دستورات صوتی (حتی در صفحه خاموش و قفل):
                    • شروع ضبط صدا: «صدا ضبط» ، «صدا بگیر» ، «یک» ، «سبز»
                    • توقف ضبط صدا: «ضبط صدا قطع» ، «صدا نگیر» ، «دو» ، «سفید»
                    
                    مجوزهای لازم: میکروفون و نمایش اعلان.
                """.trimIndent()
            }
            2 -> {
                binding.tvFeatureTitle.text = "۲. فیلم‌برداری با فرمان صوتی"
                binding.rgCamera.visibility = View.VISIBLE
                val isFront = prefs.getBoolean("USE_FRONT_CAMERA", false)
                if (isFront) binding.rbFrontCamera.isChecked = true else binding.rbBackCamera.isChecked = true

                binding.tvGuide.text = """
                    راهنمای دستورات صوتی (بدون نمایش تمام‌صفحه و فعال در قفل):
                    • شروع فیلم‌برداری: «فیلم بگیر» ، «سه» ، «سیاه» ، «باشه»
                    • توقف فیلم‌برداری: «فیلم نگیر» ، «چهار» ، «زرد» ، «برو»
                    
                    مجوزهای لازم: دوربین، میکروفون و نمایش روی سایر برنامه‌ها (Overlay).
                """.trimIndent()
            }
            3 -> {
                binding.tvFeatureTitle.text = "۳. فیلم‌برداری از صفحه نمایش"
                binding.tvGuide.text = """
                    راهنمای دستورات صوتی:
                    • شروع ضبط صفحه: «فیلم از صفحه بگیر» ، «پنج» ، «صفحه» ، «قرمز»
                    • توقف ضبط صفحه: «فیلم از صفحه قطع» ، «هفت» ، «مشکی» ، «صفحه قطع»
                    
                    مجوزهای لازم: میکروفون و تایید پنجره ضبط صفحه نمایش هنگام فعال‌سازی.
                """.trimIndent()
            }
            4 -> {
                binding.tvFeatureTitle.text = "۴. ضبط مکالمه با دستور صوتی"
                binding.tvGuide.text = """
                    راهنمای دستورات صوتی (در حین مکالمه):
                    • شروع ضبط مکالمه: «ضبط کن» ، «شروع» ، «پنجاه» ، «هفتاد» ، «هشتاد»
                    (با پایان تماس یا غیرفعال کردن سوئیچ، فایل ذخیره می‌شود)
                    
                    مجوزهای لازم: میکروفون و وضعیت تماس (Phone State).
                """.trimIndent()
            }
        }
    }

    private fun requestFeaturePermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (featureId == 2) {
            perms.add(Manifest.permission.CAMERA)
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(intent)
            }
        }
        if (featureId == 4) {
            perms.add(Manifest.permission.READ_PHONE_STATE)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun hasRequiredPermissions(): Boolean {
        val audioOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = if (featureId == 2) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && Settings.canDrawOverlays(this)
        } else true
        return audioOk && camOk
    }

    private fun loadPrivateRecordings() {
        val dir = File(filesDir, "feature_$featureId")
        if (!dir.exists()) dir.mkdirs()

        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        val fileNames = files.map { "${it.name} (${it.length() / 1024} KB)" }

        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, fileNames)
        binding.lvRecordings.adapter = adapter

        binding.lvRecordings.setOnItemClickListener { _, _, position, _ ->
            val selectedFile = files[position]
            val intent = Intent(this, PlayerActivity::class.java)
            intent.putExtra("FILE_PATH", selectedFile.absolutePath)
            startActivity(intent)
        }
    }
}
