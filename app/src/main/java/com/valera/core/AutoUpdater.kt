package com.valera.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.valera.BuildConfig
import com.valera.Config
import com.valera.ValeraState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Checks GitHub Releases for a newer build, downloads its APK and opens the installer. */
object AutoUpdater {
    private val mutex = Mutex()

    suspend fun checkAndInstall(context: Context): String = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val latest = fetchLatestRelease()
                val tag = latest.tag.trimStart('v')
                if (!isNewer(tag, BuildConfig.VERSION_NAME)) {
                    return@withContext "Установлена последняя версия ($tag)"
                }
                ValeraState.log("Найдено обновление: $tag (текущая ${BuildConfig.VERSION_NAME})")
                val apk = downloadApk(context, latest)
                install(context, apk)
                "Обновление $tag скачано, открываю установщик"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ValeraState.log("Ошибка обновления: ${e.message}")
                "Не удалось проверить обновления: ${e.message}"
            }
        }
    }

    private data class Release(val tag: String, val apkUrl: String)

    private fun fetchLatestRelease(): Release {
        val req = Request.Builder()
            .url("https://api.github.com/repos/${Config.GITHUB_REPO}/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Valera-Android-Updater")
            .build()
        Network.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("GitHub HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val obj = JSONObject(body)
            val tag = obj.getString("tag_name")
            val assets = obj.getJSONArray("assets")
            var apkUrl = ""
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.getString("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.getString("browser_download_url")
                    break
                }
            }
            if (apkUrl.isBlank()) throw IllegalStateException("В релизе нет APK")
            return Release(tag, apkUrl)
        }
    }

    private fun downloadApk(context: Context, release: Release): File {
        val req = Request.Builder().url(release.apkUrl).build()
        val target = File(context.cacheDir, "valera-update.apk")
        val partial = File(context.cacheDir, "valera-update.apk.part")
        Network.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("APK HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("Пустой ответ APK")
            FileOutputStream(partial).use { output ->
                body.byteStream().use { input -> input.copyTo(output) }
            }
        }
        if (partial.length() == 0L) {
            partial.delete()
            throw IOException("Скачанный APK пуст")
        }
        if (target.exists() && !target.delete()) throw IOException("Не удалось заменить старый APK")
        if (!partial.renameTo(target)) throw IOException("Не удалось сохранить APK")
        return target
    }

    private fun install(context: Context, apk: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        }
        val uri: Uri = FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    /** Compares "1.0.12" style versions numerically. */
    fun isNewer(candidate: String, current: String): Boolean {
        val c = candidate.trimStart('v').split(".").map { it.toIntOrNull() ?: 0 }
        val cur = current.trimStart('v').split(".").map { it.toIntOrNull() ?: 0 }
        val n = maxOf(c.size, cur.size)
        for (i in 0 until n) {
            val a = c.getOrElse(i) { 0 }
            val b = cur.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }
}
