package com.valera.skills

import android.accessibilityservice.AccessibilityService
import com.valera.device.DeviceController

class CallSkill(private val d: DeviceController) : Skill {
    override val name = "Call"
    private val re = Regex("""(позвони|звони|набери|свяжись)\b""", RegexOption.IGNORE_CASE)
    override fun canHandle(text: String) = re.containsMatchIn(text)
    override suspend fun execute(text: String): String {
        val name = text
            .replace(Regex("""^(позвони|звони|набери|свяжись)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(мне|пожалуйста|ну|на\s)""", RegexOption.IGNORE_CASE), "")
            .trim()
        return d.call(name)
    }
}

class SmsSkill(private val d: DeviceController) : Skill {
    override val name = "Sms"
    private val re = Regex("""(отправь|пришли|напиши|скинь)\s+(смс|сообщение|message)\s+(.+)""", RegexOption.IGNORE_CASE)
    override fun canHandle(text: String) = re.containsMatchIn(text)
    override suspend fun execute(text: String): String {
        val rest = re.find(text)?.groupValues?.get(3)?.trim() ?: text
        val split = Regex("""\s+(текст|сообщение|скажи|что)\s*[:\-]?\s*""", RegexOption.IGNORE_CASE).split(rest, limit = 2)
        val recipient = split[0].trim()
        val body = if (split.size > 1) split[1].trim() else ""
        if (body.isBlank()) return "Что написать в сообщении для $recipient?"
        return d.sms(recipient, body)
    }
}

class OpenAppSkill(private val d: DeviceController) : Skill {
    override val name = "OpenApp"
    private val re = Regex("""(открой|запусти|включи)\s+(приложение|программу|апп)?\s*(.+)""", RegexOption.IGNORE_CASE)
    override fun canHandle(text: String) = re.containsMatchIn(text)
    override suspend fun execute(text: String): String {
        val app = re.find(text)?.groupValues?.get(3)?.trim() ?: text
        return d.openApp(app.replace(Regex("""\b(пожалуйста|ну)\b""", RegexOption.IGNORE_CASE), "").trim())
    }
}

class OpenUrlSkill(private val d: DeviceController) : Skill {
    override val name = "OpenUrl"
    private val re = Regex("""(открой|перейди|зайди)\s+(сайт|страницу|веб|url|ссылку)\s+(.+)""", RegexOption.IGNORE_CASE)
    override fun canHandle(text: String) = re.containsMatchIn(text)
    override suspend fun execute(text: String): String {
        val url = re.find(text)?.groupValues?.get(3)?.trim() ?: text
        return d.openUrl(url)
    }
}

class WifiSkill(private val d: DeviceController) : Skill {
    override val name = "Wifi"
    private val re = Regex("""(включи|выключи|отключи)\s+(вай[-\s]?фай|wi-?fi|интернет)""", RegexOption.IGNORE_CASE)
    override fun canHandle(text: String) = re.containsMatchIn(text)
    override suspend fun execute(text: String): String {
        val enable = !Regex("""выключи|отключи""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        return d.setWifi(enable)
    }
}

class BluetoothSkill(private val d: DeviceController) : Skill {
    override val name = "Bluetooth"
    private val re = Regex("""(включи|выключи)\s+(блютуз|bluetooth|блулинк)""", RegexOption.IGNORE_CASE)
    override fun canHandle(text: String) = re.containsMatchIn(text)
    override suspend fun execute(text: String): String {
        val enable = !Regex("""выключи""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        return d.setBluetooth(enable)
    }
}

class VolumeSkill(private val d: DeviceController) : Skill {
    override val name = "Volume"
    override fun canHandle(text: String): Boolean {
        val t = text.lowercase()
        return t.contains("громче") || t.contains("тише") || t.contains("потише")
    }
    override suspend fun execute(text: String): String {
        val down = text.lowercase().contains("тише") || text.lowercase().contains("потише")
        return d.adjustVolume(!down)
    }
}

class FlashlightSkill(private val d: DeviceController) : Skill {
    override val name = "Flashlight"
    private val re = Regex("""(включи|выключи|зажги|погаси)\s+(фонарик|фонарь|вспышку)""", RegexOption.IGNORE_CASE)
    override fun canHandle(text: String) = re.containsMatchIn(text)
    override suspend fun execute(text: String): String {
        val enable = !Regex("""выключи|погаси""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        return d.setFlashlight(enable)
    }
}

class AlarmSkill(private val d: DeviceController) : Skill {
    override val name = "Alarm"
    override fun canHandle(text: String) = text.lowercase().contains("будильник")
    override suspend fun execute(text: String): String {
        val hour = Regex("""(\d{1,2})""").find(text)?.groupValues?.get(1)?.toIntOrNull()
            ?: return "Не понял время будильника"
        val minute = Regex("""(\d{1,2})\s*(минут|мин)""", RegexOption.IGNORE_CASE).find(text)
            ?.groupValues?.get(1)?.toIntOrNull() ?: 0
        var h = hour
        val low = text.lowercase()
        if (low.contains("вечера") && h < 12) h += 12
        if (low.contains("ночи") && h < 12) h += 12
        if (h > 23) h -= 24
        return d.setAlarm(h, minute, "Валера")
    }
}

class TimerSkill(private val d: DeviceController) : Skill {
    override val name = "Timer"
    override fun canHandle(text: String): Boolean =
        text.lowercase().contains("таймер") || text.lowercase().contains("засек")
    override suspend fun execute(text: String): String {
        val num = Regex("""(\d+)""").find(text)?.groupValues?.get(1)?.toIntOrNull()
            ?: return "Не понял длительность таймера"
        val low = text.lowercase()
        val seconds = when {
            low.contains("час") -> num * 3600
            low.contains("мин") -> num * 60
            else -> num
        }
        return d.setTimer(seconds, "Валера")
    }
}

class AccessibilitySkill(private val d: DeviceController) : Skill {
    override val name = "Accessibility"
    private val re = Regex(
        """^(назад|домой|на главн|уведомления|шторк|быстр|недавние|лента|приложения|нажми|кликни|тыкни|листай|прокрути)\b""",
        RegexOption.IGNORE_CASE
    )
    override fun canHandle(text: String) = re.containsMatchIn(text.trim())
    override suspend fun execute(text: String): String {
        val t = text.lowercase()
        return when {
            t.contains("назад") -> d.globalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            t.contains("домой") || t.contains("на главн") -> d.globalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            t.contains("уведомления") -> d.globalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            t.contains("шторк") || t.contains("быстр") -> d.globalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            t.contains("недавние") || t.contains("лента") || t.contains("приложения") ->
                d.globalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            t.contains("нажми") || t.contains("кликни") || t.contains("тыкни") -> {
                val target = text.replace(Regex("""^(нажми|кликни|тыкни)\s+""", RegexOption.IGNORE_CASE), "").trim()
                d.clickByText(target)
            }
            else -> {
                val dir = if (t.contains("вниз") || t.contains("спусти")) {
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                } else {
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                }
                d.scroll(dir)
            }
        }
    }
}
