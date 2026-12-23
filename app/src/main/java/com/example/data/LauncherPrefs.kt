package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.LauncherItem
import com.example.model.LauncherSettings
import com.example.model.SpacingPreset
import com.example.model.TextSizePreset
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class LauncherPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadItems(appRepository: AppRepository): List<LauncherItem> {
        val raw = prefs.getString(KEY_ITEMS_JSON, null)
        if (raw == null) {
            val seeded = buildDefaultItems(appRepository)
            saveItems(seeded)
            return seeded
        }
        return parseItems(raw)
    }

    fun saveItems(items: List<LauncherItem>) {
        val array = JSONArray()
        for (item in items) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("label", item.label)
            obj.put("packageName", item.packageName)
            obj.put("className", item.className)
            array.put(obj)
        }
        prefs.edit().putString(KEY_ITEMS_JSON, array.toString()).apply()
    }

    fun resetToDefaults(appRepository: AppRepository): List<LauncherItem> {
        val seeded = buildDefaultItems(appRepository)
        saveItems(seeded)
        return seeded
    }

    fun addItem(label: String, packageName: String, className: String, appRepository: AppRepository): LauncherItem {
        val current = loadItems(appRepository).toMutableList()
        val item = LauncherItem(
            id = UUID.randomUUID().toString(),
            label = label.trim(),
            packageName = packageName,
            className = className
        )
        current.add(item)
        saveItems(current)
        return item
    }

    fun updateItem(updated: LauncherItem, appRepository: AppRepository) {
        val current = loadItems(appRepository).map {
            if (it.id == updated.id) updated else it
        }
        saveItems(current)
    }

    fun linkItem(
        id: String,
        packageName: String,
        className: String,
        appRepository: AppRepository
    ): LauncherItem? {
        var result: LauncherItem? = null
        val current = loadItems(appRepository).map { item ->
            if (item.id == id) {
                val updated = item.copy(packageName = packageName, className = className)
                result = updated
                updated
            } else {
                item
            }
        }
        if (result != null) {
            saveItems(current)
        }
        return result
    }

    fun deleteItem(id: String, appRepository: AppRepository) {
        val current = loadItems(appRepository).filterNot { it.id == id }
        saveItems(current)
    }

    fun moveItem(id: String, delta: Int, appRepository: AppRepository): List<LauncherItem> {
        val current = loadItems(appRepository).toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return current
        val target = index + delta
        if (target < 0 || target >= current.size) return current
        val item = current.removeAt(index)
        current.add(target, item)
        saveItems(current)
        return current
    }

    fun loadSettings(): LauncherSettings {
        return LauncherSettings(
            forceLowercase = prefs.getBoolean(KEY_FORCE_LOWERCASE, true),
            showStatusHeader = prefs.getBoolean(KEY_SHOW_STATUS_HEADER, true),
            fullscreenMode = prefs.getBoolean(KEY_FULLSCREEN, true),
            textSize = TextSizePreset.fromKey(prefs.getString(KEY_TEXT_SIZE, TextSizePreset.MEDIUM.key)),
            spacing = SpacingPreset.fromKey(prefs.getString(KEY_SPACING, SpacingPreset.NORMAL.key))
        )
    }

    fun saveSettings(settings: LauncherSettings) {
        prefs.edit()
            .putBoolean(KEY_FORCE_LOWERCASE, settings.forceLowercase)
            .putBoolean(KEY_SHOW_STATUS_HEADER, settings.showStatusHeader)
            .putBoolean(KEY_FULLSCREEN, settings.fullscreenMode)
            .putString(KEY_TEXT_SIZE, settings.textSize.key)
            .putString(KEY_SPACING, settings.spacing.key)
            .apply()
    }

    private fun parseItems(raw: String): List<LauncherItem> {
        val result = mutableListOf<LauncherItem>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val label = obj.optString("label", "").trim()
                if (label.isEmpty()) continue
                result.add(
                    LauncherItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        label = label,
                        packageName = obj.optString("packageName", ""),
                        className = obj.optString("className", "")
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return result
    }

    private fun buildDefaultItems(appRepository: AppRepository): List<LauncherItem> {
        val installed = appRepository.getInstalledApps(includeIcons = false)
        return DEFAULT_PRESETS.map { preset ->
            val matched = appRepository.findBestMatch(installed, preset.keywords)
            LauncherItem(
                id = UUID.randomUUID().toString(),
                label = preset.label,
                packageName = matched?.packageName ?: "",
                className = matched?.className ?: ""
            )
        }
    }

    private data class DefaultPreset(val label: String, val keywords: List<String>)

    companion object {
        private const val PREFS_NAME = "mono_launcher_prefs"
        private const val KEY_ITEMS_JSON = "items_json"
        private const val KEY_FORCE_LOWERCASE = "force_lowercase"
        private const val KEY_SHOW_STATUS_HEADER = "show_status_header"
        private const val KEY_FULLSCREEN = "fullscreen_mode"
        private const val KEY_TEXT_SIZE = "text_size"
        private const val KEY_SPACING = "item_spacing"

        // Matches the exact 8 classic minimalist items from the reference launcher.
        private val DEFAULT_PRESETS = listOf(
            DefaultPreset("music", listOf("music", "player", "audio", "spotify", "mp3", "phonograph", "vlc")),
            DefaultPreset("pictures + video", listOf("gallery", "photos", "picture", "album", "media")),
            DefaultPreset("radio", listOf("radio", "fmradio", "fm")),
            DefaultPreset("movies & tv", listOf("video", "movie", "youtube", "vlc", "mxplayer")),
            DefaultPreset("capture", listOf("camera", "cam", "snap")),
            DefaultPreset("share", listOf("bluetooth", "share", "messaging", "sms", "mms", "mail")),
            DefaultPreset("internet", listOf("browser", "chrome", "firefox", "internet", "web", "opera")),
            DefaultPreset("content manager", listOf("myfiles", "filemanager", "files", "explorer", "documents"))
        )
    }
}
