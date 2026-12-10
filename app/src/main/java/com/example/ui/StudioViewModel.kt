package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.ApkEntryItem
import com.example.engine.ApkProjectManager
import com.example.engine.ApkProjectMeta
import com.example.engine.ApkWorkspaceData
import com.example.engine.AppBlueprintPreset
import com.example.engine.InstalledAppItem
import com.example.engine.KeystoreManager
import com.example.engine.SigningKeyMaterial
import com.example.i18n.AppLanguage
import com.example.i18n.CertSubjectConfig
import com.example.i18n.StudioPreferences
import com.example.i18n.stringsFor
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class StudioDestination(val route: String) {
    STUDIO("studio"),
    APPS("apps"),
    WORKSPACE("workspace"),
    BUILDER("builder"),
    SIGNER("signer"),
}

data class StudioUiState(
    val language: AppLanguage = AppLanguage.MYANMAR,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val certConfig: CertSubjectConfig = CertSubjectConfig(),
    val certFingerprint: String = "",
    val projects: List<ApkProjectMeta> = emptyList(),
    val activeWorkspace: ApkWorkspaceData? = null,
    val installedApps: List<InstalledAppItem> = emptyList(),
    val isScanningApps: Boolean = false,
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val snackbarMessage: String? = null,
    val lastBuiltApk: File? = null,
    val currentRoute: StudioDestination = StudioDestination.STUDIO,
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = StudioPreferences(application)
    private val projectManager = ApkProjectManager(application)
    private val keystoreManager = KeystoreManager(application)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var activeSigningKey: SigningKeyMaterial? = null

    init {
        viewModelScope.launch {
            val lang = prefs.languageFlow.first()
            val mode = prefs.themeModeFlow.first()
            val certCfg = prefs.certConfigFlow.first()
            val keyMat = withContext(Dispatchers.IO) { keystoreManager.loadOrCreate(certCfg) }
            activeSigningKey = keyMat
            val projects = withContext(Dispatchers.IO) { projectManager.listProjects() }
            _uiState.update {
                it.copy(
                    language = lang,
                    themeMode = mode,
                    certConfig = certCfg,
                    certFingerprint = keyMat.sha256Fingerprint,
                    projects = projects,
                )
            }
        }
    }

    fun navigate(destination: StudioDestination) {
        _uiState.update { it.copy(currentRoute = destination) }
        if (destination == StudioDestination.APPS && _uiState.value.installedApps.isEmpty()) {
            refreshInstalledApps()
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(language = language) }
        viewModelScope.launch { prefs.setLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun cycleThemeMode() {
        val next = when (_uiState.value.themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
        }
        setThemeMode(next)
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningApps = true) }
            val apps = withContext(Dispatchers.IO) { projectManager.scanInstalledApps() }
            _uiState.update { it.copy(installedApps = apps, isScanningApps = false) }
        }
    }

    fun importApkUri(uri: Uri) {
        val strings = stringsFor(_uiState.value.language)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = strings.parsingApkMsg) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val meta = projectManager.importFromUri(uri)
                    val ws = projectManager.loadWorkspace(meta.id)
                    val list = projectManager.listProjects()
                    Triple(ws, list, meta.lastSignedApkPath?.let(::File)?.takeIf(File::exists))
                }
            }.onSuccess { (ws, list, signedFile) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        activeWorkspace = ws,
                        projects = list,
                        lastBuiltApk = signedFile,
                        currentRoute = StudioDestination.WORKSPACE,
                        snackbarMessage = strings.apkLoadedMsg,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "${strings.errorOpeningApk} (${err.message ?: ""})",
                    )
                }
            }
        }
    }

    fun extractInstalledApp(app: InstalledAppItem) {
        val strings = stringsFor(_uiState.value.language)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = strings.parsingApkMsg) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val meta = projectManager.importFromFile(File(app.sourceApkPath), app.label)
                    val ws = projectManager.loadWorkspace(meta.id)
                    val list = projectManager.listProjects()
                    ws to list
                }
            }.onSuccess { (ws, list) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        activeWorkspace = ws,
                        projects = list,
                        lastBuiltApk = null,
                        currentRoute = StudioDestination.WORKSPACE,
                        snackbarMessage = strings.apkLoadedMsg,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "${strings.errorOpeningApk} (${err.message ?: ""})",
                    )
                }
            }
        }
    }

    fun shareInstalledAppApk(app: InstalledAppItem, onIntentReady: (Intent) -> Unit) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val application = getApplication<Application>()
                    val shareDir = File(application.cacheDir, "shared_apks").apply { mkdirs() }
                    val cleanName = app.label.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { app.packageName }
                    val dest = File(shareDir, "${cleanName}_v${app.versionName}.apk")
                    File(app.sourceApkPath).inputStream().use { inp ->
                        dest.outputStream().use { out -> inp.copyTo(out) }
                    }
                    buildShareFileIntent(dest)
                }
            }.onSuccess { intent ->
                onIntentReady(intent)
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = err.message) }
            }
        }
    }

    fun shareThisAppApk(onIntentReady: (Intent) -> Unit) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val application = getApplication<Application>()
                    val srcPath = application.applicationInfo.sourceDir
                    val shareDir = File(application.cacheDir, "shared_apks").apply { mkdirs() }
                    val dest = File(shareDir, "APK_Forge_v${com.example.BuildConfig.VERSION_NAME}.apk")
                    File(srcPath).inputStream().use { inp ->
                        dest.outputStream().use { out -> inp.copyTo(out) }
                    }
                    buildShareFileIntent(dest)
                }
            }.onSuccess { intent ->
                onIntentReady(intent)
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = err.message) }
            }
        }
    }

    fun shareProjectApk(project: ApkProjectMeta, onIntentReady: (Intent) -> Unit) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val application = getApplication<Application>()
                    val signedFile = project.lastSignedApkPath?.let(::File)?.takeIf(File::exists)
                    val source = signedFile ?: File(application.filesDir, "projects/${project.id}/base.apk")
                    require(source.exists()) { "APK file not found" }
                    val shareDir = File(application.cacheDir, "shared_apks").apply { mkdirs() }
                    val cleanName = project.displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "app" }
                    val dest = File(shareDir, "${cleanName}.apk")
                    if (source.absolutePath != dest.absolutePath) {
                        source.inputStream().use { inp -> dest.outputStream().use { out -> inp.copyTo(out) } }
                    }
                    buildShareFileIntent(dest)
                }
            }.onSuccess { intent ->
                onIntentReady(intent)
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = err.message) }
            }
        }
    }

    fun openProject(projectId: String) {
        val strings = stringsFor(_uiState.value.language)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = strings.parsingApkMsg) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val ws = projectManager.loadWorkspace(projectId)
                    val built = ws.meta.lastSignedApkPath?.let(::File)?.takeIf(File::exists)
                    ws to built
                }
            }.onSuccess { (ws, built) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        activeWorkspace = ws,
                        lastBuiltApk = built,
                        currentRoute = StudioDestination.WORKSPACE,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = err.message ?: strings.errorOpeningApk,
                    )
                }
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                projectManager.deleteProject(projectId)
                projectManager.listProjects()
            }
            _uiState.update { state ->
                val clearedActive = if (state.activeWorkspace?.meta?.id == projectId) null else state.activeWorkspace
                state.copy(projects = updated, activeWorkspace = clearedActive)
            }
        }
    }

    fun patchIdentity(
        appName: String,
        packageName: String,
        versionName: String,
        versionCode: Int?,
        minSdk: Int?,
        targetSdk: Int?,
    ) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        val strings = stringsFor(_uiState.value.language)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    projectManager.patchIdentity(
                        projectId = projectId,
                        newAppLabel = appName,
                        newPackageName = packageName,
                        newVersionName = versionName,
                        newVersionCode = versionCode,
                        newMinSdk = minSdk,
                        newTargetSdk = targetSdk,
                    )
                    projectManager.loadWorkspace(projectId) to projectManager.listProjects()
                }
            }.onSuccess { (ws, list) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeWorkspace = ws,
                        projects = list,
                        snackbarMessage = strings.quickEditsApplied,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message) }
            }
        }
    }

    fun patchManifestString(index: Int, newValue: String) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        viewModelScope.launch {
            val (ws, list) = withContext(Dispatchers.IO) {
                projectManager.patchManifestString(projectId, index, newValue)
                projectManager.loadWorkspace(projectId) to projectManager.listProjects()
            }
            _uiState.update { it.copy(activeWorkspace = ws, projects = list) }
        }
    }

    fun patchBinaryXmlString(entryPath: String, index: Int, newValue: String) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        viewModelScope.launch {
            val (ws, list) = withContext(Dispatchers.IO) {
                projectManager.patchBinaryXmlString(projectId, entryPath, index, newValue)
                projectManager.loadWorkspace(projectId) to projectManager.listProjects()
            }
            _uiState.update { it.copy(activeWorkspace = ws, projects = list) }
        }
    }

    fun patchArscString(index: Int, newValue: String) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        viewModelScope.launch {
            val ws = withContext(Dispatchers.IO) {
                projectManager.patchArscString(projectId, index, newValue)
                projectManager.loadWorkspace(projectId)
            }
            _uiState.update { it.copy(activeWorkspace = ws) }
        }
    }

    suspend fun loadEntryBytes(entry: ApkEntryItem): ByteArray? {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return null
        return withContext(Dispatchers.IO) {
            projectManager.readEffectiveEntryBytes(projectId, entry.path)
        }
    }

    fun saveEntryText(entryPath: String, content: String) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        viewModelScope.launch {
            val (ws, list) = withContext(Dispatchers.IO) {
                projectManager.writeOverride(projectId, entryPath, content.toByteArray(Charsets.UTF_8))
                projectManager.loadWorkspace(projectId) to projectManager.listProjects()
            }
            _uiState.update { it.copy(activeWorkspace = ws, projects = list) }
        }
    }

    fun replaceOrAddEntryFromUri(entryPath: String, uri: Uri) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    projectManager.importFileIntoEntry(projectId, entryPath, uri)
                    projectManager.loadWorkspace(projectId) to projectManager.listProjects()
                }
            }.onSuccess { (ws, list) ->
                _uiState.update { it.copy(activeWorkspace = ws, projects = list) }
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = err.message) }
            }
        }
    }

    fun replaceImageEntry(entryPath: String, imageUri: Uri) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    projectManager.replaceImageEntry(projectId, entryPath, imageUri)
                    projectManager.loadWorkspace(projectId) to projectManager.listProjects()
                }
            }.onSuccess { (ws, list) ->
                _uiState.update { it.copy(activeWorkspace = ws, projects = list) }
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = err.message) }
            }
        }
    }

    fun deleteEntry(entryPath: String) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        viewModelScope.launch {
            val (ws, list) = withContext(Dispatchers.IO) {
                projectManager.markDeleted(projectId, entryPath)
                projectManager.loadWorkspace(projectId) to projectManager.listProjects()
            }
            _uiState.update { it.copy(activeWorkspace = ws, projects = list) }
        }
    }

    fun restoreEntry(entryPath: String) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        viewModelScope.launch {
            val (ws, list) = withContext(Dispatchers.IO) {
                projectManager.restoreEntry(projectId, entryPath)
                projectManager.loadWorkspace(projectId) to projectManager.listProjects()
            }
            _uiState.update { it.copy(activeWorkspace = ws, projects = list) }
        }
    }

    fun replaceLauncherIcons(imageUri: Uri) {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        val strings = stringsFor(_uiState.value.language)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    projectManager.replaceLauncherIcons(projectId, imageUri)
                    projectManager.loadWorkspace(projectId) to projectManager.listProjects()
                }
            }.onSuccess { (ws, list) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeWorkspace = ws,
                        projects = list,
                        snackbarMessage = strings.iconReplacedMsg,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message) }
            }
        }
    }

    fun createAppFromBuilder(
        baseApkUri: Uri?,
        appName: String,
        packageName: String,
        versionName: String,
        versionCode: Int,
        preset: AppBlueprintPreset,
        configJson: String,
        customIconUri: Uri?,
    ) {
        val strings = stringsFor(_uiState.value.language)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = strings.creatingProjectMsg) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val meta = projectManager.createFromBuilder(
                        baseSourceUri = baseApkUri,
                        appName = appName,
                        packageName = packageName,
                        versionName = versionName,
                        versionCode = versionCode,
                        preset = preset,
                        configJson = configJson,
                        customIconUri = customIconUri,
                    )
                    projectManager.loadWorkspace(meta.id) to projectManager.listProjects()
                }
            }.onSuccess { (ws, list) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        activeWorkspace = ws,
                        projects = list,
                        lastBuiltApk = null,
                        currentRoute = StudioDestination.WORKSPACE,
                        snackbarMessage = strings.apkLoadedMsg,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = err.message ?: strings.errorOpeningApk,
                    )
                }
            }
        }
    }

    fun buildAndSignActiveProject() {
        val projectId = _uiState.value.activeWorkspace?.meta?.id ?: return
        val strings = stringsFor(_uiState.value.language)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = strings.buildingApk) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val keyMat = activeSigningKey ?: keystoreManager.loadOrCreate(_uiState.value.certConfig)
                        .also { activeSigningKey = it }
                    val outFile = projectManager.buildAndSignProject(projectId, keyMat)
                    val ws = projectManager.loadWorkspace(projectId)
                    val list = projectManager.listProjects()
                    Triple(outFile, ws, list)
                }
            }.onSuccess { (outFile, ws, list) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        lastBuiltApk = outFile,
                        activeWorkspace = ws,
                        projects = list,
                        snackbarMessage = strings.buildSuccessTitle,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "${strings.buildErrorTitle}: ${err.message}",
                    )
                }
            }
        }
    }

    fun exportBuiltApkToUri(destinationUri: Uri) {
        val built = _uiState.value.lastBuiltApk ?: return
        val strings = stringsFor(_uiState.value.language)
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(destinationUri)?.use { out ->
                        built.inputStream().use { inp -> inp.copyTo(out) }
                    } ?: error("Cannot write destination file")
                }
            }.onSuccess {
                _uiState.update { it.copy(snackbarMessage = strings.exportedToMsg) }
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = err.message) }
            }
        }
    }

    fun createShareApkIntent(): Intent? {
        val built = _uiState.value.lastBuiltApk
        val ws = _uiState.value.activeWorkspace
        val targetFile = when {
            built != null && built.exists() -> built
            ws != null -> File(getApplication<Application>().filesDir, "projects/${ws.meta.id}/base.apk")
            else -> null
        } ?: return null
        if (!targetFile.exists()) return null
        return buildShareFileIntent(targetFile)
    }

    private fun buildShareFileIntent(file: File): Intent {
        val app = getApplication<Application>()
        val authority = "${app.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(app, authority, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun regenerateSigningKey(config: CertSubjectConfig) {
        val strings = stringsFor(_uiState.value.language)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val keyMat = withContext(Dispatchers.IO) {
                prefs.saveCertConfig(config)
                keystoreManager.regenerate(config)
            }
            activeSigningKey = keyMat
            _uiState.update {
                it.copy(
                    isBusy = false,
                    certConfig = config,
                    certFingerprint = keyMat.sha256Fingerprint,
                    snackbarMessage = strings.keyGeneratedMsg,
                )
            }
        }
    }
}
