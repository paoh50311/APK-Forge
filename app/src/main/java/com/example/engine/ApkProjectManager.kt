package com.example.engine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class ApkProjectManager(private val context: Context) {
    private val projectsRoot = File(context.filesDir, "projects").apply { mkdirs() }

    fun listProjects(): List<ApkProjectMeta> {
        return projectsRoot.listFiles()
            ?.filter { it.isDirectory && File(it, "project_meta.json").exists() }
            ?.mapNotNull { readMeta(it) }
            ?.sortedByDescending { it.updatedAt }
            ?: emptyList()
    }

    fun importFromUri(uri: Uri, fallbackTitle: String = "Imported App"): ApkProjectMeta {
        val id = UUID.randomUUID().toString().take(8)
        val dir = projectDir(id).apply { mkdirs() }
        val baseApk = File(dir, "base.apk")
        context.contentResolver.openInputStream(uri)?.use { input ->
            baseApk.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Cannot read selected APK URI")
        return initializeProjectFromBaseApk(id, dir, baseApk, fallbackTitle)
    }

    fun importFromFile(sourceApk: File, fallbackTitle: String): ApkProjectMeta {
        val id = UUID.randomUUID().toString().take(8)
        val dir = projectDir(id).apply { mkdirs() }
        val baseApk = File(dir, "base.apk")
        sourceApk.inputStream().use { input ->
            baseApk.outputStream().use { output -> input.copyTo(output) }
        }
        return initializeProjectFromBaseApk(id, dir, baseApk, fallbackTitle)
    }

    fun createFromBuilder(
        baseSourceUri: Uri?,
        appName: String,
        packageName: String,
        versionName: String,
        versionCode: Int,
        preset: AppBlueprintPreset,
        configJson: String,
        customIconUri: Uri?,
    ): ApkProjectMeta {
        val id = UUID.randomUUID().toString().take(8)
        val dir = projectDir(id).apply { mkdirs() }
        val baseApk = File(dir, "base.apk")

        if (baseSourceUri != null) {
            context.contentResolver.openInputStream(baseSourceUri)?.use { input ->
                baseApk.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read selected base APK")
        } else {
            val selfApk = File(context.applicationInfo.sourceDir)
            selfApk.inputStream().use { input ->
                baseApk.outputStream().use { output -> input.copyTo(output) }
            }
        }

        val meta = initializeProjectFromBaseApk(id, dir, baseApk, appName)

        // Immediately patch identity, embedded config asset, and optional custom icon
        patchIdentity(
            projectId = meta.id,
            newAppLabel = appName,
            newPackageName = packageName,
            newVersionName = versionName,
            newVersionCode = versionCode,
            newMinSdk = null,
            newTargetSdk = null,
        )

        val finalConfig = configJson.ifBlank { preset.defaultConfigJson }
        writeOverride(meta.id, "assets/app_config.json", finalConfig.toByteArray(Charsets.UTF_8))

        if (customIconUri != null) {
            replaceLauncherIcons(meta.id, customIconUri)
        }

        return readMeta(dir) ?: meta
    }

    fun deleteProject(projectId: String) {
        projectDir(projectId).deleteRecursively()
    }

    fun loadWorkspace(projectId: String): ApkWorkspaceData {
        val dir = projectDir(projectId)
        val meta = readMeta(dir) ?: error("Project not found: $projectId")
        val baseApk = File(dir, "base.apk")
        val overridesDir = File(dir, "overrides")

        val entriesMap = linkedMapOf<String, ApkEntryItem>()
        ZipFile(baseApk).use { zip ->
            val enumEntries = zip.entries()
            while (enumEntries.hasMoreElements()) {
                val e = enumEntries.nextElement()
                if (e.isDirectory) continue
                val overrideFile = File(overridesDir, e.name)
                val status = when {
                    meta.deletedPaths.contains(e.name) -> EntryStatus.DELETED
                    overrideFile.exists() -> EntryStatus.MODIFIED
                    else -> EntryStatus.ORIGINAL
                }
                val effectiveSize = if (overrideFile.exists()) overrideFile.length() else e.size
                entriesMap[e.name] = ApkEntryItem(
                    path = e.name,
                    size = effectiveSize,
                    compressedSize = e.compressedSize,
                    method = e.method,
                    status = status,
                )
            }
        }

        // Add newly created override files not in base.apk
        if (overridesDir.exists()) {
            overridesDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(overridesDir).invariantSeparatorsPath
                if (!entriesMap.containsKey(rel) && !meta.deletedPaths.contains(rel)) {
                    entriesMap[rel] = ApkEntryItem(
                        path = rel,
                        size = file.length(),
                        compressedSize = file.length(),
                        method = ZipEntry.DEFLATED,
                        status = EntryStatus.ADDED,
                    )
                }
            }
        }

        val manifestBytes = readEffectiveEntryBytes(projectId, "AndroidManifest.xml")
        val parsedManifest = manifestBytes?.let { runCatching { AxmlCodec.parse(it) }.getOrNull() }

        val arscBytes = readEffectiveEntryBytes(projectId, "resources.arsc")
        val arscStrings = arscBytes?.let { runCatching { ArscCodec.readStrings(it) }.getOrElse { emptyList() } }
            ?: emptyList()

        val sortedEntries = entriesMap.values.sortedWith(
            compareBy<ApkEntryItem> {
                when {
                    it.path == "AndroidManifest.xml" -> 0
                    it.path == "resources.arsc" -> 1
                    it.path.endsWith(".dex") -> 2
                    it.path.startsWith("assets/") -> 3
                    it.path.startsWith("res/") -> 4
                    else -> 5
                }
            }.thenBy { it.path },
        )

        val dexBytesList = sortedEntries
            .filter { it.status != EntryStatus.DELETED && it.path.endsWith(".dex") }
            .take(8)
            .mapNotNull { readEffectiveEntryBytes(projectId, it.path) }
        val dexSummary = DexInspector.inspectDexBytes(dexBytesList)

        val modCount = sortedEntries.count { it.status != EntryStatus.ORIGINAL }

        return ApkWorkspaceData(
            meta = meta,
            entries = sortedEntries,
            manifest = parsedManifest,
            arscStrings = arscStrings,
            dexSummary = dexSummary,
            modifiedCount = modCount,
        )
    }

    fun readEffectiveEntryBytes(projectId: String, entryPath: String): ByteArray? {
        val dir = projectDir(projectId)
        val meta = readMeta(dir)
        if (meta?.deletedPaths?.contains(entryPath) == true) return null
        val overrideFile = File(dir, "overrides/$entryPath")
        if (overrideFile.exists() && overrideFile.isFile) {
            return overrideFile.readBytes()
        }
        val baseApk = File(dir, "base.apk")
        if (!baseApk.exists()) return null
        ZipFile(baseApk).use { zip ->
            val ze = zip.getEntry(entryPath) ?: return null
            return zip.getInputStream(ze).use { it.readBytes() }
        }
    }

    fun writeOverride(projectId: String, entryPath: String, bytes: ByteArray) {
        val cleanPath = entryPath.trimStart('/')
        require(cleanPath.isNotEmpty() && !cleanPath.contains("..")) { "Invalid archive path" }
        val dir = projectDir(projectId)
        val target = File(dir, "overrides/$cleanPath")
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)

        val meta = readMeta(dir) ?: return
        val updatedDeleted = meta.deletedPaths - cleanPath
        saveMeta(dir, meta.copy(deletedPaths = updatedDeleted, updatedAt = System.currentTimeMillis()))
    }

    fun importFileIntoEntry(projectId: String, entryPath: String, sourceUri: Uri) {
        val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: error("Unable to read selected file")
        writeOverride(projectId, entryPath, bytes)
    }

    fun markDeleted(projectId: String, entryPath: String) {
        val dir = projectDir(projectId)
        val overrideFile = File(dir, "overrides/$entryPath")
        if (overrideFile.exists()) overrideFile.delete()
        val meta = readMeta(dir) ?: return
        saveMeta(dir, meta.copy(deletedPaths = meta.deletedPaths + entryPath, updatedAt = System.currentTimeMillis()))
    }

    fun restoreEntry(projectId: String, entryPath: String) {
        val dir = projectDir(projectId)
        val overrideFile = File(dir, "overrides/$entryPath")
        if (overrideFile.exists()) overrideFile.delete()
        val meta = readMeta(dir) ?: return
        saveMeta(dir, meta.copy(deletedPaths = meta.deletedPaths - entryPath, updatedAt = System.currentTimeMillis()))
    }

    fun patchIdentity(
        projectId: String,
        newAppLabel: String?,
        newPackageName: String?,
        newVersionName: String?,
        newVersionCode: Int?,
        newMinSdk: Int?,
        newTargetSdk: Int?,
    ) {
        val dir = projectDir(projectId)
        val manifestBytes = readEffectiveEntryBytes(projectId, "AndroidManifest.xml")
            ?: error("AndroidManifest.xml missing in APK")
        val oldParsed = AxmlCodec.parse(manifestBytes)

        val patchedManifest = AxmlCodec.patch(
            axmlBytes = manifestBytes,
            newAppLabel = newAppLabel?.takeIf { it.isNotBlank() },
            newPackageName = newPackageName?.takeIf { it.isNotBlank() },
            newVersionName = newVersionName?.takeIf { it.isNotBlank() },
            newVersionCode = newVersionCode,
            newMinSdk = newMinSdk,
            newTargetSdk = newTargetSdk,
        )
        writeOverride(projectId, "AndroidManifest.xml", patchedManifest)

        // Also update matching app_name strings in resources.arsc if found
        if (!newAppLabel.isNullOrBlank()) {
            val arscBytes = readEffectiveEntryBytes(projectId, "resources.arsc")
            if (arscBytes != null) {
                val strings = runCatching { ArscCodec.readStrings(arscBytes) }.getOrNull()
                val oldLabel = oldParsed.appLabel
                if (strings != null && !oldLabel.isNullOrBlank() && !oldLabel.startsWith("@0x")) {
                    val replacements = strings.filter { it.value == oldLabel }
                        .associate { it.index to newAppLabel }
                    if (replacements.isNotEmpty()) {
                        val patchedArsc = ArscCodec.patchStrings(arscBytes, replacements)
                        writeOverride(projectId, "resources.arsc", patchedArsc)
                    }
                }
            }
        }

        val meta = readMeta(dir) ?: return
        saveMeta(
            dir,
            meta.copy(
                displayName = newAppLabel?.takeIf { it.isNotBlank() } ?: meta.displayName,
                packageName = newPackageName?.takeIf { it.isNotBlank() } ?: meta.packageName,
                versionName = newVersionName?.takeIf { it.isNotBlank() } ?: meta.versionName,
                versionCode = newVersionCode ?: meta.versionCode,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    fun patchManifestString(projectId: String, index: Int, newValue: String) {
        val manifestBytes = readEffectiveEntryBytes(projectId, "AndroidManifest.xml") ?: return
        val patched = AxmlCodec.patch(
            axmlBytes = manifestBytes,
            stringReplacements = mapOf(index to newValue),
        )
        writeOverride(projectId, "AndroidManifest.xml", patched)
        val parsed = runCatching { AxmlCodec.parse(patched) }.getOrNull()
        val dir = projectDir(projectId)
        val meta = readMeta(dir) ?: return
        if (parsed != null) {
            saveMeta(
                dir,
                meta.copy(
                    packageName = parsed.packageName.ifBlank { meta.packageName },
                    versionName = parsed.versionName ?: meta.versionName,
                    displayName = parsed.appLabel?.takeIf { !it.startsWith("@0x") } ?: meta.displayName,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun patchArscString(projectId: String, index: Int, newValue: String) {
        val arscBytes = readEffectiveEntryBytes(projectId, "resources.arsc") ?: return
        val patched = ArscCodec.patchStrings(arscBytes, mapOf(index to newValue))
        writeOverride(projectId, "resources.arsc", patched)
    }

    fun patchBinaryXmlString(projectId: String, entryPath: String, index: Int, newValue: String) {
        val xmlBytes = readEffectiveEntryBytes(projectId, entryPath) ?: return
        val patched = AxmlCodec.patch(
            axmlBytes = xmlBytes,
            stringReplacements = mapOf(index to newValue),
        )
        writeOverride(projectId, entryPath, patched)
        if (entryPath == "AndroidManifest.xml") {
            val parsed = runCatching { AxmlCodec.parse(patched) }.getOrNull()
            val dir = projectDir(projectId)
            val meta = readMeta(dir) ?: return
            if (parsed != null) {
                saveMeta(
                    dir,
                    meta.copy(
                        packageName = parsed.packageName.ifBlank { meta.packageName },
                        versionName = parsed.versionName ?: meta.versionName,
                        displayName = parsed.appLabel?.takeIf { !it.startsWith("@0x") } ?: meta.displayName,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun replaceImageEntry(projectId: String, entryPath: String, imageUri: Uri) {
        val bitmap = context.contentResolver.openInputStream(imageUri)?.use {
            BitmapFactory.decodeStream(it)
        } ?: error("Cannot decode selected image")
        val bos = ByteArrayOutputStream()
        val format = when {
            entryPath.endsWith(".jpg", true) || entryPath.endsWith(".jpeg", true) -> Bitmap.CompressFormat.JPEG
            entryPath.endsWith(".webp", true) -> {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            else -> Bitmap.CompressFormat.PNG
        }
        bitmap.compress(format, 95, bos)
        writeOverride(projectId, entryPath, bos.toByteArray())
    }

    fun replaceLauncherIcons(projectId: String, imageUri: Uri): Int {
        val bitmap = context.contentResolver.openInputStream(imageUri)?.use {
            BitmapFactory.decodeStream(it)
        } ?: error("Cannot decode selected icon image")

        val workspace = loadWorkspace(projectId)
        var replacedCount = 0

        val densitySizes = mapOf(
            "mdpi" to 48,
            "hdpi" to 72,
            "xhdpi" to 96,
            "xxhdpi" to 144,
            "xxxhdpi" to 192,
        )

        val iconEntries = workspace.entries.filter { item ->
            item.status != EntryStatus.DELETED &&
                item.isImage &&
                (item.path.contains("ic_launcher", ignoreCase = true) ||
                    item.path.contains("app_icon", ignoreCase = true))
        }

        if (iconEntries.isNotEmpty()) {
            for (entry in iconEntries) {
                val size = densitySizes.entries.firstOrNull { entry.path.contains(it.key) }?.value ?: 192
                val isRound = entry.path.contains("round", ignoreCase = true)
                val outBytes = encodeIconBitmap(bitmap, size, isRound)
                writeOverride(projectId, entry.path, outBytes)
                replacedCount++
            }
        } else {
            // Add standard mipmap launcher PNGs if none existed as raster
            densitySizes.forEach { (density, size) ->
                writeOverride(
                    projectId,
                    "res/mipmap-$density/ic_launcher.png",
                    encodeIconBitmap(bitmap, size, false),
                )
                writeOverride(
                    projectId,
                    "res/mipmap-$density/ic_launcher_round.png",
                    encodeIconBitmap(bitmap, size, true),
                )
                replacedCount += 2
            }
        }
        return replacedCount
    }

    fun buildAndSignProject(projectId: String, signingKey: SigningKeyMaterial): File {
        val dir = projectDir(projectId)
        val meta = readMeta(dir) ?: error("Project not found")
        val baseApk = File(dir, "base.apk")
        val overridesDir = File(dir, "overrides")
        val outputApk = File(dir, "output/${sanitizeFilename(meta.displayName)}_signed.apk")

        val zipEntries = mutableListOf<ApkSigner.ZipSourceEntry>()
        val seenPaths = mutableSetOf<String>()

        ZipFile(baseApk).use { zip ->
            val enumEntries = zip.entries()
            while (enumEntries.hasMoreElements()) {
                val e = enumEntries.nextElement()
                if (e.isDirectory) continue
                if (meta.deletedPaths.contains(e.name)) continue
                seenPaths.add(e.name)
                val overrideFile = File(overridesDir, e.name)
                val bytes = if (overrideFile.exists()) {
                    overrideFile.readBytes()
                } else {
                    zip.getInputStream(e).use { it.readBytes() }
                }
                zipEntries.add(
                    ApkSigner.ZipSourceEntry(
                        name = e.name,
                        bytes = bytes,
                        storeUncompressed = e.method == ZipEntry.STORED,
                    ),
                )
            }
        }

        if (overridesDir.exists()) {
            overridesDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(overridesDir).invariantSeparatorsPath
                if (!seenPaths.contains(rel) && !meta.deletedPaths.contains(rel)) {
                    zipEntries.add(
                        ApkSigner.ZipSourceEntry(
                            name = rel,
                            bytes = file.readBytes(),
                            storeUncompressed = false,
                        ),
                    )
                }
            }
        }

        ApkSigner.buildAndSignApk(
            entries = zipEntries,
            outputFile = outputApk,
            keyPair = signingKey.keyPair,
            certDer = signingKey.certDer,
        )

        saveMeta(
            dir,
            meta.copy(
                lastSignedApkPath = outputApk.absolutePath,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        return outputApk
    }

    fun scanInstalledApps(): List<InstalledAppItem> {
        val pm = context.packageManager
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val seenPackages = mutableSetOf<String>()
        val items = mutableListOf<InstalledAppItem>()
        for (ri in resolved) {
            val appInfo = ri.activityInfo?.applicationInfo ?: continue
            if (!seenPackages.add(appInfo.packageName)) continue
            val src = appInfo.sourceDir ?: continue
            val srcFile = File(src)
            if (!srcFile.exists() || !srcFile.canRead()) continue

            val pkgInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(appInfo.packageName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(appInfo.packageName, 0)
                }
            }.getOrNull()

            val verName = pkgInfo?.versionName ?: "1.0"
            val verCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo?.longVersionCode ?: 1L
            } else {
                @Suppress("DEPRECATION")
                (pkgInfo?.versionCode?.toLong() ?: 1L)
            }
            val label = pm.getApplicationLabel(appInfo).toString()
            val icon = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull()
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

            items.add(
                InstalledAppItem(
                    label = label,
                    packageName = appInfo.packageName,
                    versionName = verName,
                    versionCode = verCode,
                    sourceApkPath = src,
                    apkSizeBytes = srcFile.length(),
                    isSystemApp = isSystem,
                    icon = icon,
                ),
            )
        }
        return items.sortedBy { it.label.lowercase() }
    }

    private fun initializeProjectFromBaseApk(
        id: String,
        dir: File,
        baseApk: File,
        fallbackTitle: String,
    ): ApkProjectMeta {
        var displayName = fallbackTitle
        var pkgName = "com.custom.app"
        var verName = "1.0"
        var verCode = 1

        ZipFile(baseApk).use { zip ->
            val manifestEntry = zip.getEntry("AndroidManifest.xml")
            if (manifestEntry != null) {
                val bytes = zip.getInputStream(manifestEntry).use { it.readBytes() }
                val parsed = runCatching { AxmlCodec.parse(bytes) }.getOrNull()
                if (parsed != null) {
                    if (parsed.packageName.isNotBlank()) pkgName = parsed.packageName
                    if (!parsed.versionName.isNullOrBlank()) verName = parsed.versionName
                    if (parsed.versionCode != null) verCode = parsed.versionCode
                    if (!parsed.appLabel.isNullOrBlank() && !parsed.appLabel.startsWith("@0x")) {
                        displayName = parsed.appLabel
                    }
                }
            }
        }

        // Also ask PackageManager for archive label/package as fallback
        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    baseApk.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(baseApk.absolutePath, 0)
            }
        }.getOrNull()

        if (archiveInfo != null) {
            if (pkgName == "com.custom.app" && !archiveInfo.packageName.isNullOrBlank()) {
                pkgName = archiveInfo.packageName
            }
            if (!archiveInfo.versionName.isNullOrBlank()) {
                verName = archiveInfo.versionName ?: verName
            }
            archiveInfo.applicationInfo?.let { appInfo ->
                appInfo.sourceDir = baseApk.absolutePath
                appInfo.publicSourceDir = baseApk.absolutePath
                val pmLabel = runCatching {
                    context.packageManager.getApplicationLabel(appInfo).toString()
                }.getOrNull()
                if (!pmLabel.isNullOrBlank() && pmLabel != pkgName && displayName == fallbackTitle) {
                    displayName = pmLabel
                }
            }
        }

        val now = System.currentTimeMillis()
        val meta = ApkProjectMeta(
            id = id,
            displayName = displayName,
            packageName = pkgName,
            versionName = verName,
            versionCode = verCode,
            createdAt = now,
            updatedAt = now,
        )
        saveMeta(dir, meta)
        return meta
    }

    private fun encodeIconBitmap(source: Bitmap, size: Int, roundMask: Boolean): ByteArray {
        val scaled = Bitmap.createScaledBitmap(source, size, size, true)
        val outBmp = if (roundMask) {
            val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = Rect(0, 0, size, size)
            canvas.drawARGB(0, 0, 0, 0)
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(scaled, rect, rect, paint)
            output
        } else {
            scaled
        }
        val bos = ByteArrayOutputStream()
        outBmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
        return bos.toByteArray()
    }

    private fun projectDir(id: String): File = File(projectsRoot, id)

    private fun readMeta(dir: File): ApkProjectMeta? {
        val file = File(dir, "project_meta.json")
        if (!file.exists()) return null
        return runCatching {
            val obj = JSONObject(file.readText())
            val deletedArr = obj.optJSONArray("deletedPaths") ?: JSONArray()
            val deleted = buildSet {
                for (i in 0 until deletedArr.length()) {
                    add(deletedArr.getString(i))
                }
            }
            ApkProjectMeta(
                id = obj.getString("id"),
                displayName = obj.getString("displayName"),
                packageName = obj.getString("packageName"),
                versionName = obj.getString("versionName"),
                versionCode = obj.getInt("versionCode"),
                createdAt = obj.getLong("createdAt"),
                updatedAt = obj.getLong("updatedAt"),
                deletedPaths = deleted,
                lastSignedApkPath = obj.optString("lastSignedApkPath").takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }

    private fun saveMeta(dir: File, meta: ApkProjectMeta) {
        val obj = JSONObject().apply {
            put("id", meta.id)
            put("displayName", meta.displayName)
            put("packageName", meta.packageName)
            put("versionName", meta.versionName)
            put("versionCode", meta.versionCode)
            put("createdAt", meta.createdAt)
            put("updatedAt", meta.updatedAt)
            put("deletedPaths", JSONArray(meta.deletedPaths.toList()))
            put("lastSignedApkPath", meta.lastSignedApkPath ?: "")
        }
        File(dir, "project_meta.json").writeText(obj.toString(2))
    }

    private fun sanitizeFilename(name: String): String =
        name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "app" }.take(32)
}
