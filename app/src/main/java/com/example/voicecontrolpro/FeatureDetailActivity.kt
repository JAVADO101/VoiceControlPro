package com.example.voicecontrolpro

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val msg = intent?.getStringExtra("STATUS_MSG") ?: return
            binding.tvLiveStatus.text = msg
            if (msg.contains("ذخیره شد")) {
                loadPrivateRecordings()
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms.values.all { it }) {
            Toast.makeText(this, "تمام مجوزهای این بخش تایید شدند", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "برخی مجوزها رد شدند. همه را تایید کنید.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFeatureDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        featureId = intent.getIntExtra("FEATURE_ID", 1)
        val prefs = getSharedPreferences("VoiceAppPrefs", Context.MODE_PRIVATE)

        setupUIForFeature(prefs)

        binding.btnPermissions.setOnClickListener { requestFeaturePermissions() }

        binding.rgCamera.setOnCheckedChangeListener { _, checkedId ->
            val useFront = (checkedId == R.id.rbFrontCamera)
            prefs.edit().putBoolean("USE_FRONT_CAMERA", useFront).apply()
        }

        binding.switchFeature.isChecked = prefs.getInt("ACTIVE_FEATURE", 0) == featureId

        binding.switchFeature.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (!hasRequiredPermissions()) {
                    binding.switchFeature.isChecked = false
                    Toast.makeText(this, "ابتدا دکمه تایید مجوزها را بزنید", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }
                stopAllServices()
                prefs.edit().putInt("ACTIVE_FEATURE", featureId).apply()

                when (featureId) {
                    1, 4 -> {
                        val i = Intent(this, AudioVoiceService::class.java)
                        i.putExtra("FEATURE_ID", featureId)
                        ContextCompat.startForegroundService(this, i)
                    }
                    2 -> {
                        ContextCompat.startForegroundService(this, Intent(this, CameraVoiceService::class.java))
                    }
                    3 -> {
                        startActivity(Intent(this, ScreenPermissionActivity::class.java))
                    }
                }
            } else {
                if (prefs.getInt("ACTIVE_FEATURE", 0) == featureId) {
                    prefs.edit().putInt("ACTIVE_FEATURE", 0).apply()
                    stopAllServices()
                }
            }
        }
    }

    private fun stopAllServices() {
        stopService(Intent(this, AudioVoiceService::class.java))
        stopService(Intent(this, CameraVoiceService::class.java))
        stopService(Intent(this, ScreenVoiceService::class.java))
    }

    override fun onResume() {
        super.onResume()
        loadPrivateRecordings()
        val filter = IntentFilter("VOICE_STATUS_UPDATE")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(statusReceiver, filter)
        }
    }

    override fun onPause() {
        super.onPause()
        try { unregisterReceiver(statusReceiver) } catch (_: Exception) {}
    }

    private fun setupUIForFeature(prefs: android.content.SharedPreferences) {
        when (featureId) {
            1 -> {
                binding.tvFeatureTitle.text = "ضبط صدا با فرمان صوتی"
                binding.tvGuide.text = """
                    • شروع ضبط صدا: «صدا ضبط» ، «صدا بگیر» ، «یک» ، «سبز»
                    • توقف ضبط صدا: «ضبط صدا قطع» ، «صدا نگیر» ، «دو» ، «سفید»
                    (فعال در صفحه روشن، خاموش و قفل)
                """.trimIndent()
            }
            2 -> {
                binding.tvFeatureTitle.text = "فیلم‌برداری با فرمان صوتی"
                binding.rgCamera.visibility = View.VISIBLE
                if (prefs.getBoolean("USE_FRONT_CAMERA", false)) binding.rbFrontCamera.isChecked = true
                else binding.rbBackCamera.isChecked = true

                binding.tvGuide.text = """
                    • شروع فیلم‌برداری: «فیلم بگیر» ، «سه» ، «سیاه» ، «باشه»
                    • توقف فیلم‌برداری: «فیلم نگیر» ، «چهار» ، «زرد» ، «برو»
                    (حتماً مجوز نمایش روی سایر برنامه‌ها را نیز تایید کنید)
                """.trimIndent()
            }
            3 -> {
                binding.tvFeatureTitle.text = "ضبط صفحه و اسکرین‌شات صوتی"
                binding.tvGuide.text = """
                    • شروع ضبط صفحه: «فیلم از صفحه بگیر» ، «پنج» ، «صفحه» ، «قرمز»
                    • توقف ضبط صفحه: «فیلم از صفحه قطع» ، «هفت» ، «مشکی» ، «صفحه قطع»
                    • گرفتن عکس از صفحه: «اسکرین شات» ، «عکس از صفحه»
                """.trimIndent()
            }
            4 -> {
                binding.tvFeatureTitle.text = "ضبط مکالمه با دستور صوتی"
                binding.tvGuide.text = """
                    • شروع ضبط در حین مکالمه: «ضبط کن» ، «شروع» ، «پنجاه» ، «هفتاد» ، «هشتاد»
                    • توقف: خاموش کردن سوئیچ این بخش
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
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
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

        binding.lvRecordings.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, fileNames)

        binding.lvRecordings.setOnItemClickListener { _, _, position, _ ->
            val intent = Intent(this, PlayerActivity::class.java)
            intent.putExtra("FILE_PATH", files[position].absolutePath)
            startActivity(intent)
        }
    }
}
