package com.example.engine

import android.graphics.drawable.Drawable

enum class EntryStatus {
    ORIGINAL,
    MODIFIED,
    ADDED,
    DELETED,
}

data class ApkEntryItem(
    val path: String,
    val size: Long,
    val compressedSize: Long,
    val method: Int,
    val status: EntryStatus,
) {
    val isTextEditable: Boolean
        get() = path.endsWith(".txt", true) ||
            path.endsWith(".json", true) ||
            path.endsWith(".html", true) ||
            path.endsWith(".htm", true) ||
            path.endsWith(".js", true) ||
            path.endsWith(".css", true) ||
            path.endsWith(".properties", true) ||
            path.endsWith(".cfg", true) ||
            path.endsWith(".ini", true) ||
            path.endsWith(".md", true) ||
            path.endsWith(".svg", true) ||
            path.endsWith(".MF", true) ||
            path.endsWith(".SF", true) ||
            (path.endsWith(".xml", true) && !isLikelyBinaryXml())

    fun isLikelyBinaryXml(): Boolean =
        path == "AndroidManifest.xml" || (path.startsWith("res/") && path.endsWith(".xml", true))

    val isImage: Boolean
        get() = path.endsWith(".png", true) ||
            path.endsWith(".jpg", true) ||
            path.endsWith(".jpeg", true) ||
            path.endsWith(".webp", true)
}

data class ApkProjectMeta(
    val id: String,
    val displayName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedPaths: Set<String> = emptySet(),
    val lastSignedApkPath: String? = null,
)

data class ApkWorkspaceData(
    val meta: ApkProjectMeta,
    val entries: List<ApkEntryItem>,
    val manifest: AxmlDocument?,
    val arscStrings: List<ArscStringEntry>,
    val dexSummary: DexSummary,
    val modifiedCount: Int,
)

data class InstalledAppItem(
    val label: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sourceApkPath: String,
    val apkSizeBytes: Long,
    val isSystemApp: Boolean,
    val icon: Drawable?,
)

enum class AppBlueprintPreset(val id: String, val defaultConfigJson: String) {
    UTILITY(
        "utility",
        """
        {
          "template": "utility_tool",
          "theme": "midnight_cyan",
          "offline_mode": true,
          "languages": ["my", "blk", "th", "en"]
        }
        """.trimIndent(),
    ),
    WEB_PORTAL(
        "web_portal",
        """
        {
          "template": "web_portal",
          "start_url": "https://example.org",
          "enable_js": true,
          "languages": ["my", "blk", "th", "en"]
        }
        """.trimIndent(),
    ),
    MEDIA_KIT(
        "media_kit",
        """
        {
          "template": "media_gallery",
          "grid_columns": 3,
          "auto_cache": true,
          "languages": ["my", "blk", "th", "en"]
        }
        """.trimIndent(),
    ),
    LANGUAGE_PACK(
        "language_pack",
        """
        {
          "template": "multilingual_pack",
          "default_locale": "my",
          "supported_locales": ["my", "blk", "th", "en"]
        }
        """.trimIndent(),
    ),
}
