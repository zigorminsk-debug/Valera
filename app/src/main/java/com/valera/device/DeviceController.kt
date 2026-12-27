package com.valera.device

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService

/**
 * Thin wrappers around Android APIs for the device-control skills.
 * Each method returns a short spoken confirmation/error string.
 */
class DeviceController(val context: Context) {

    private val audioManager = context.getSystemService<AudioManager>()!!
    private val wifiManager = context.applicationContext.getSystemService<android.net.wifi.WifiManager>()!!
    private val cameraManager = context.getSystemService<CameraManager>()!!

    private fun hasPermission(perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    fun resolveContact(query: String): String? {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.Contacts.DISPLAY_NAME
        )
        val q = "%${query.trim()}%"
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            "${ContactsContract.Contacts.DISPLAY_NAME} LIKE ?",
            arrayOf(q),
            null
        )?.use { c ->
            if (c.moveToFirst()) {
                return c.getString(c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER))
            }
        }
        val digits = query.filter { it.isDigit() }
        if (digits.length >= 4) return query
        return null
    }

    fun call(target: String): String {
        if (!hasPermission(Manifest.permission.CALL_PHONE))
            return "Нет разрешения звонить. Выдайте его в настройках приложения."
        val number = resolveContact(target) ?: target
        return try {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number)))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Звоню $target"
        } catch (e: Exception) {
            "Не удалось позвонить: ${e.message}"
        }
    }

    fun sms(target: String, message: String): String {
        if (!hasPermission(Manifest.permission.SEND_SMS))
            return "Нет разрешения отправлять СМС."
        val number = resolveContact(target) ?: target
        return try {
            @Suppress("DEPRECATION")
            SmsManager.getDefault().sendTextMessage(number, null, message, null, null)
            "Сообщение отправлено: $target"
        } catch (e: Exception) {
            "Не удалось отправить СМС: ${e.message}"
        }
    }

    fun openApp(name: String): String {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val match = apps.firstOrNull { it.loadLabel(pm).toString().equals(name, ignoreCase = true) }
            ?: apps.firstOrNull { it.loadLabel(pm).toString().contains(name, ignoreCase = true) }
        return if (match != null) {
            val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
                ?: return "Не удалось запустить «${match.loadLabel(pm)}»"
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            "Открываю ${match.loadLabel(pm)}"
        } else {
            "Приложение «$name» не найдено"
        }
    }

    fun openUrl(url: String): String {
        val u = if (url.startsWith("http")) url else "https://$url"
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(u))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Открываю $u"
        } catch (e: Exception) {
            "Не удалось открыть ссылку: ${e.message}"
        }
    }

    fun setWifi(enable: Boolean): String {
        return try {
            @Suppress("DEPRECATION")
            wifiManager.isWifiEnabled = enable
            if (enable) "Wi-Fi включён" else "Wi-Fi выключен"
        } catch (e: Exception) {
            "Не удалось переключить Wi-Fi: ${e.message}"
        }
    }

    fun setBluetooth(enable: Boolean): String {
        return try {
            val adapter = BluetoothAdapter.getDefaultAdapter()
                ?: return "Bluetooth не поддерживается"
            @Suppress("DEPRECATION")
            if (enable) adapter.enable() else adapter.disable()
            if (enable) "Bluetooth включаю" else "Bluetooth выключаю"
        } catch (e: Exception) {
            "Не удалось переключить Bluetooth: ${e.message}"
        }
    }

    fun adjustVolume(up: Boolean): String {
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
        return if (up) "Громче" else "Тише"
    }

    fun setFlashlight(on: Boolean): String {
        return try {
            val camId = cameraManager.cameraIdList.firstOrNull { id ->
                val facing = cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) as? Int
                facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cameraManager.cameraIdList.firstOrNull()
            if (camId == null) return "Камера недоступна"
            cameraManager.setTorchMode(camId, on)
            if (on) "Фонарик включён" else "Фонарик выключен"
        } catch (e: Exception) {
            "Фонарик: ${e.message}"
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String): String {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Валера" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Будильник на %02d:%02d".format(hour, minute)
        } catch (e: Exception) {
            "Не удалось поставить будильник: ${e.message}"
        }
    }

    fun setTimer(seconds: Int, label: String): String {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Валера" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Таймер на $seconds секунд"
        } catch (e: Exception) {
            "Не удалось запустить таймер: ${e.message}"
        }
    }

    fun globalAction(action: Int): String =
        if (AccessibilityController.performGlobalAction(action)) "Готово"
        else "Включите службу доступности Валеры в настройках"

    fun clickByText(text: String): String =
        if (AccessibilityController.clickByText(text)) "Нажимаю «$text»"
        else "Не нашёл «$text» на экране. Включите службу доступности."

    fun scroll(direction: Int): String =
        if (AccessibilityController.scroll(direction)) "Листаю"
        else "Не могу листать. Включите службу доступности."
}
