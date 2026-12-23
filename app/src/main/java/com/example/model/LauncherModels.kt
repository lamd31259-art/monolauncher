package com.example.model

import android.graphics.drawable.Drawable

data class LauncherItem(
    val id: String,
    val label: String,
    val packageName: String = "",
    val className: String = ""
) {
    val isLinked: Boolean
        get() = packageName.isNotEmpty()
}

data class InstalledApp(
    val label: String,
    val packageName: String,
    val className: String,
    val icon: Drawable? = null
)

enum class TextSizePreset(val key: String, val itemSp: Float) {
    SMALL("small", 22f),
    MEDIUM("medium", 26f),
    LARGE("large", 31f);

    companion object {
        fun fromKey(key: String?): TextSizePreset =
            values().firstOrNull { it.key == key } ?: MEDIUM
    }
}

enum class SpacingPreset(val key: String, val verticalPaddingDp: Int) {
    COMPACT("compact", 7),
    NORMAL("normal", 11),
    SPACIOUS("spacious", 16);

    companion object {
        fun fromKey(key: String?): SpacingPreset =
            values().firstOrNull { it.key == key } ?: NORMAL
    }
}

data class LauncherSettings(
    val forceLowercase: Boolean = true,
    val showStatusHeader: Boolean = true,
    val fullscreenMode: Boolean = true,
    val textSize: TextSizePreset = TextSizePreset.MEDIUM,
    val spacing: SpacingPreset = SpacingPreset.NORMAL
)
