package com.valera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.widget.ScrollView
import androidx.lifecycle.lifecycleScope
import com.valera.core.AssistantService
import com.valera.core.AutoUpdater
import com.valera.core.LocalModelManager
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private var running = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val statusView = findViewById<TextView>(R.id.status)
        val logView = findViewById<TextView>(R.id.log)
        val logScroll = findViewById<ScrollView>(R.id.logScroll)
        val btnStartStop = findViewById<android.widget.Button>(R.id.btnStartStop)
        val btnSettings = findViewById<android.widget.Button>(R.id.btnSettings)
        val btnUpdate = findViewById<android.widget.Button>(R.id.btnUpdate)
        val btnAccessibility = findViewById<android.widget.Button>(R.id.btnAccessibility)

        ValeraState.status
            .onEach { statusView.text = it }
            .launchIn(lifecycleScope)
        ValeraState.log
            .onEach {
                logView.text = it
                logScroll.post { logScroll.fullScroll(android.view.View.FOCUS_DOWN) }
            }
            .launchIn(lifecycleScope)

        ValeraState.log("Валера v${BuildConfig.VERSION_NAME} (сборка ${BuildConfig.BUILD_NUMBER})")

        btnStartStop.setOnClickListener {
            if (!running) {
                if (!ensurePermissions()) return@setOnClickListener
                AssistantService.start(this)
                running = true
                btnStartStop.text = getString(R.string.stop)
            } else {
                AssistantService.stop(this)
                running = false
                btnStartStop.text = getString(R.string.start)
            }
        }

        btnSettings.setOnClickListener { showSettingsDialog() }

        btnUpdate.setOnClickListener {
            lifecycleScope.launch {
                ValeraState.log("Проверяю обновления…")
                val result = AutoUpdater.checkAndInstall(this@MainActivity)
                ValeraState.log(result)
            }
        }

        btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        requestPermissionsIfNeeded()
    }

    private fun ensurePermissions(): Boolean {
        val missing = neededPermissions()
        if (missing.isEmpty()) return true
        ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQ_PERMISSIONS)
        ValeraState.log("Выдайте разрешения, затем нажмите «Старт» ещё раз")
        return false
    }

    private fun requestPermissionsIfNeeded() {
        val missing = neededPermissions()
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQ_PERMISSIONS)
        }
    }

    private fun neededPermissions(): List<String> {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        perms.add(Manifest.permission.CALL_PHONE)
        perms.add(Manifest.permission.READ_CONTACTS)
        perms.add(Manifest.permission.SEND_SMS)
        perms.add(Manifest.permission.CAMERA)
        return perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
    }

    private fun showSettingsDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val fields = listOf(
            "GEMINI_API_KEY" to "Ключ Gemini",
            "GOOGLE_TTS_API_KEY" to "Ключ Google TTS",
            "ELEVENLABS_API_KEY" to "Ключ ElevenLabs",
            "GITHUB_API_TOKEN" to "GitHub API token (Issues и PR)",
            "HUGGINGFACE_TOKEN" to "Токен Hugging Face (для локальной Gemma)"
        )
        val inputs = fields.map { (key, label) ->
            val edit = EditText(this).apply {
                hint = label
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                setText(Config.getKey(key))
            }
            layout.addView(edit)
            key to edit
        }

        val downloadButton = android.widget.Button(this).apply {
            text = "Скачать локальную Gemma (около 555 МБ)"
            setOnClickListener {
                inputs.forEach { (key, edit) ->
                    Config.setKey(key, edit.text.toString().trim())
                }
                lifecycleScope.launch {
                    try {
                        val file = LocalModelManager(this@MainActivity).downloadModel()
                        ValeraState.log("Локальная модель готова: ${file.name}")
                    } catch (e: Exception) {
                        ValeraState.log("Не удалось скачать модель: ${e.message}")
                    }
                }
            }
        }
        layout.addView(downloadButton)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.settings))
            .setView(layout)
            .setPositiveButton("Сохранить") { _, _ ->
                inputs.forEach { (key, edit) -> Config.setKey(key, edit.text.toString().trim()) }
                ValeraState.log("Настройки сохранены")
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    companion object {
        private const val REQ_PERMISSIONS = 42
    }
}
