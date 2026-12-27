package com.valera.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.valera.Config
import com.valera.R
import com.valera.ValeraState
import com.valera.skills.SkillRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground voice-assistant loop:
 * wake-word ("валера") -> capture command -> skill or LLM -> spoken answer -> re-arm.
 */
class AssistantService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var speech: SpeechEngine
    private lateinit var llm: LlmManager
    private lateinit var tts: TtsManager
    private lateinit var skills: SkillRegistry
    private var loopJob: Job? = null
    private var updateJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        speech = SpeechEngine(this)
        llm = LlmManager(this)
        tts = TtsManager(this)
        skills = SkillRegistry(this, llm)
        createChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIF_ID, buildNotification())
        }
        ValeraState.setStatus("Запуск…")
        loopJob = scope.launch { runLoop() }
        updateJob = scope.launch {
            delay(INITIAL_UPDATE_DELAY_MS)
            while (true) {
                try {
                    AutoUpdater.checkAndInstall(this@AssistantService)
                } catch (e: Exception) {
                    ValeraState.log("Фоновая проверка обновлений: ${e.message}")
                }
                delay(UPDATE_INTERVAL_MS)
            }
        }
    }

    private suspend fun runLoop() {
        try {
            speech.ensureModelLoaded()
        } catch (e: Exception) {
            ValeraState.log("Не удалось загрузить речевую модель: ${e.message}")
            ValeraState.setStatus("Ошибка модели")
            return
        }
        ValeraState.setStatus("Слушаю «${Config.WAKE_WORD}»")
        speech.startWakeWord { onWake() }
    }

    private fun onWake() {
        speech.stopWakeWord()
        scope.launch {
            ValeraState.setStatus("Слушаю команду…")
            tts.speak("Слушаю")
            val command = speech.captureCommand()
            if (command.isBlank()) {
                ValeraState.log("Команда не распознана")
                tts.speak("Не расслышал, повторите")
            } else {
                ValeraState.log("Вы: $command")
                handleCommand(command)
            }
            ValeraState.setStatus("Слушаю «${Config.WAKE_WORD}»")
            speech.rearmWakeWord()
            speech.startWakeWord { onWake() }
        }
    }

    private suspend fun handleCommand(command: String) {
        val low = command.lowercase()
        if (low.contains("стоп") || low.contains("хватит") || low.contains("пока")) {
            tts.speak("Хорошо, отдыхаю")
            return
        }
        val skill = skills.match(command)
        val answer = if (skill != null) {
            ValeraState.log("Навык: ${skill.name}")
            try {
                skill.execute(command)
            } catch (e: Exception) {
                "Ошибка выполнения: ${e.message}"
            }
        } else {
            ValeraState.setStatus("Думаю…")
            llm.respond(command)
        }
        ValeraState.log("Валера: $answer")
        tts.speak(answer)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        loopJob?.cancel()
        updateJob?.cancel()
        scope.cancel()
        speech.destroy()
        llm.close()
        tts.shutdown()
        ValeraState.setStatus("Остановлен")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Валера", NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Валера")
            .setContentText("Слушаю кодовое слово «${Config.WAKE_WORD}»")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .build()

    companion object {
        private const val CHANNEL_ID = "valera_channel"
        private const val NOTIF_ID = 1001
        private const val INITIAL_UPDATE_DELAY_MS = 60_000L
        private const val UPDATE_INTERVAL_MS = 6 * 60 * 60 * 1000L

        fun start(context: Context) {
            val intent = Intent(context, AssistantService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AssistantService::class.java))
        }
    }
}
