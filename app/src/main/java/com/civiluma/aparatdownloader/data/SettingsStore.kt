package com.civiluma.aparatdownloader.data

import android.content.Context
import com.civiluma.aparatdownloader.model.AppFontChoice
import com.civiluma.aparatdownloader.model.AppLanguage
import com.civiluma.aparatdownloader.model.AppSettings
import com.civiluma.aparatdownloader.model.CollisionPolicy

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("aparat_downloader_prefs", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val langStr = prefs.getString("language", AppLanguage.FA.name) ?: AppLanguage.FA.name
        val fontStr = prefs.getString("fontChoice", AppFontChoice.GOHAR.name) ?: AppFontChoice.GOHAR.name
        val collisionStr = prefs.getString("collisionPolicy", CollisionPolicy.AUTO_RENAME.name)
            ?: CollisionPolicy.AUTO_RENAME.name

        return AppSettings(
            language = runCatching { AppLanguage.valueOf(langStr) }.getOrDefault(AppLanguage.FA),
            isDarkTheme = prefs.getBoolean("isDarkTheme", false),
            fontChoice = runCatching { AppFontChoice.valueOf(fontStr) }.getOrDefault(AppFontChoice.GOHAR),
            textSizeSp = prefs.getFloat("textSizeSp", 14f).coerceIn(12f, 20f),
            defaultQuality = prefs.getString("defaultQuality", "720p") ?: "720p",
            maxRetries = prefs.getInt("maxRetries", 4).coerceIn(0, 10),
            retryDelaySeconds = prefs.getInt("retryDelaySeconds", 2).coerceIn(1, 30),
            timeoutSeconds = prefs.getInt("timeoutSeconds", 30).coerceIn(10, 120),
            speedLimitKbps = prefs.getInt("speedLimitKbps", 0).coerceAtLeast(0),
            collisionPolicy = runCatching { CollisionPolicy.valueOf(collisionStr) }
                .getOrDefault(CollisionPolicy.AUTO_RENAME),
            createPlaylistSubfolder = prefs.getBoolean("createPlaylistSubfolder", true),
            customTreeUri = prefs.getString("customTreeUri", null),
            customFolderDisplayName = prefs.getString("customFolderDisplayName", "Downloads/AparatDownloader")
                ?: "Downloads/AparatDownloader"
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString("language", settings.language.name)
            .putBoolean("isDarkTheme", settings.isDarkTheme)
            .putString("fontChoice", settings.fontChoice.name)
            .putFloat("textSizeSp", settings.textSizeSp)
            .putString("defaultQuality", settings.defaultQuality)
            .putInt("maxRetries", settings.maxRetries)
            .putInt("retryDelaySeconds", settings.retryDelaySeconds)
            .putInt("timeoutSeconds", settings.timeoutSeconds)
            .putInt("speedLimitKbps", settings.speedLimitKbps)
            .putString("collisionPolicy", settings.collisionPolicy.name)
            .putBoolean("createPlaylistSubfolder", settings.createPlaylistSubfolder)
            .putString("customTreeUri", settings.customTreeUri)
            .putString("customFolderDisplayName", settings.customFolderDisplayName)
            .apply()
    }
}
