package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.StudioDestination
import com.example.ui.StudioViewModel
import com.example.ui.components.TopBarLanguageButton
import com.example.ui.screens.BuilderScreen
import com.example.ui.screens.HomeStudioScreen
import com.example.ui.screens.InstalledAppsScreen
import com.example.ui.screens.SignerScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.ApkForgeTheme
import com.example.ui.theme.ThemeMode

private const val DEVELOPER_EMAIL = "htunofficial9@gmail.com"
private const val DEVELOPER_FACEBOOK_URL = "https://www.facebook.com/share/1MrdEedtCr/"

class MainActivity : ComponentActivity() {
    private val viewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val strings = stringsFor(state.language)

            ApkForgeTheme(
                themeMode = state.themeMode,
                languageCode = state.language.code,
            ) {
                CompositionLocalProvider(LocalAppStrings provides strings) {
                    ApkForgeApp(viewModel = viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApkForgeApp(viewModel: StudioViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Pending state for SAF pickers
    var pendingReplacePath by remember { mutableStateOf<String?>(null) }
    var pendingImageEntryPath by remember { mutableStateOf<String?>(null) }
    var builderBaseApkUri by remember { mutableStateOf<Uri?>(null) }
    var builderIconUri by remember { mutableStateOf<Uri?>(null) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val openApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importApkUri(uri)
    }

    val builderBaseApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) builderBaseApkUri = uri
    }

    val replaceEntryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val path = pendingReplacePath
        pendingReplacePath = null
        if (uri != null && path != null) {
            viewModel.replaceOrAddEntryFromUri(path, uri)
        }
    }

    val swapImageEntryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val path = pendingImageEntryPath
        pendingImageEntryPath = null
        if (uri != null && path != null) {
            viewModel.replaceImageEntry(path, uri)
        }
    }

    val swapWorkspaceIconLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.replaceLauncherIcons(uri)
    }

    val builderIconLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) builderIconUri = uri
    }

    val saveSignedApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),
    ) { uri ->
        if (uri != null) viewModel.exportBuiltApkToUri(uri)
    }

    val openEmail: () -> Unit = { openDeveloperEmail(context) }
    val openFacebook: () -> Unit = { openUrl(context, DEVELOPER_FACEBOOK_URL) }
    val checkUpdate: () -> Unit = {
        viewModel.showMessage("${strings.appVersionLabel}: v${BuildConfig.VERSION_NAME} — ${strings.updateCheckedMsg}")
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (state.currentRoute != StudioDestination.STUDIO) {
        BackHandler {
            viewModel.navigate(StudioDestination.STUDIO)
        }
    }

    val navItems = listOf(
        Triple(StudioDestination.STUDIO, strings.navStudio, Icons.Rounded.Home),
        Triple(StudioDestination.APPS, strings.navApps, Icons.Rounded.Apps),
        Triple(StudioDestination.WORKSPACE, strings.navWorkspace, Icons.Rounded.Build),
        Triple(StudioDestination.BUILDER, strings.navBuilder, Icons.Rounded.RocketLaunch),
        Triple(StudioDestination.SIGNER, strings.navSigner, Icons.Rounded.Key),
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = strings.appTitle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val wsIntent = viewModel.createShareApkIntent()
                                if (wsIntent != null && state.currentRoute == StudioDestination.WORKSPACE) {
                                    context.startActivity(Intent.createChooser(wsIntent, strings.shareApkDirectButton))
                                } else {
                                    viewModel.shareThisAppApk { shareIntent ->
                                        context.startActivity(Intent.createChooser(shareIntent, strings.shareApkDirectButton))
                                    }
                                }
                            },
                            modifier = Modifier.testTag("topbar_share_apk_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = strings.shareApkDirectButton,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = viewModel::cycleThemeMode,
                            modifier = Modifier.testTag("topbar_theme_cycle_button"),
                        ) {
                            Icon(
                                imageVector = when (state.themeMode) {
                                    ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                    ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                    ThemeMode.DARK -> Icons.Rounded.DarkMode
                                },
                                contentDescription = strings.themeModeTitle,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = { showAboutDialog = true },
                            modifier = Modifier.testTag("topbar_about_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = strings.aboutSectionTitle,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        TopBarLanguageButton(
                            currentLanguage = state.language,
                            onSelectLanguage = viewModel::setLanguage,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        navItems.forEach { (dest, label, icon) ->
                            NavigationBarItem(
                                selected = state.currentRoute == dest,
                                onClick = { viewModel.navigate(dest) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("nav_bar_${dest.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        navItems.forEach { (dest, label, icon) ->
                            NavigationRailItem(
                                selected = state.currentRoute == dest,
                                onClick = { viewModel.navigate(dest) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("nav_rail_${dest.route}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (state.currentRoute) {
                        StudioDestination.STUDIO -> HomeStudioScreen(
                            currentLanguage = state.language,
                            projects = state.projects,
                            onSelectLanguage = viewModel::setLanguage,
                            onPickApkClick = {
                                openApkLauncher.launch(
                                    arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"),
                                )
                            },
                            onCreateNewAppClick = { viewModel.navigate(StudioDestination.BUILDER) },
                            onBrowseInstalledClick = { viewModel.navigate(StudioDestination.APPS) },
                            onOpenProject = viewModel::openProject,
                            onShareProject = { project ->
                                viewModel.shareProjectApk(project) { shareIntent ->
                                    context.startActivity(Intent.createChooser(shareIntent, strings.shareApkDirectButton))
                                }
                            },
                            onDeleteProject = viewModel::deleteProject,
                            onShareThisAppApk = {
                                viewModel.shareThisAppApk { shareIntent ->
                                    context.startActivity(Intent.createChooser(shareIntent, strings.shareApkDirectButton))
                                }
                            },
                            onEmailClick = openEmail,
                            onFacebookClick = openFacebook,
                            onUpdateClick = checkUpdate,
                        )
                        StudioDestination.APPS -> InstalledAppsScreen(
                            apps = state.installedApps,
                            isScanning = state.isScanningApps,
                            onRefresh = viewModel::refreshInstalledApps,
                            onExtractApp = viewModel::extractInstalledApp,
                            onShareAppApk = { app ->
                                viewModel.shareInstalledAppApk(app) { shareIntent ->
                                    context.startActivity(Intent.createChooser(shareIntent, strings.shareApkDirectButton))
                                }
                            },
                        )
                        StudioDestination.WORKSPACE -> WorkspaceScreen(
                            workspace = state.activeWorkspace,
                            lastBuiltApk = state.lastBuiltApk,
                            onGoHome = { viewModel.navigate(StudioDestination.STUDIO) },
                            onApplyIdentityPatch = viewModel::patchIdentity,
                            onSwapAppIcon = {
                                swapWorkspaceIconLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onLoadEntryBytes = viewModel::loadEntryBytes,
                            onSaveEntryText = viewModel::saveEntryText,
                            onImportNewFileToArchive = { targetPath ->
                                pendingReplacePath = targetPath
                                replaceEntryLauncher.launch(arrayOf("*/*"))
                            },
                            onReplaceEntry = { targetPath ->
                                pendingReplacePath = targetPath
                                replaceEntryLauncher.launch(arrayOf("*/*"))
                            },
                            onSwapImageEntry = { targetPath ->
                                pendingImageEntryPath = targetPath
                                swapImageEntryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onPatchBinaryXmlString = viewModel::patchBinaryXmlString,
                            onDeleteEntry = viewModel::deleteEntry,
                            onRestoreEntry = viewModel::restoreEntry,
                            onPatchManifestString = viewModel::patchManifestString,
                            onPatchArscString = viewModel::patchArscString,
                            onBuildAndSign = viewModel::buildAndSignActiveProject,
                            onSaveSignedApk = {
                                val defaultName = state.lastBuiltApk?.name ?: "signed_app.apk"
                                saveSignedApkLauncher.launch(defaultName)
                            },
                            onShareSignedApk = {
                                viewModel.createShareApkIntent()?.let { shareIntent ->
                                    context.startActivity(Intent.createChooser(shareIntent, strings.shareApkDirectButton))
                                }
                            },
                        )
                        StudioDestination.BUILDER -> BuilderScreen(
                            selectedBaseApkUri = builderBaseApkUri,
                            selectedIconUri = builderIconUri,
                            onPickBaseApk = {
                                builderBaseApkLauncher.launch(
                                    arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"),
                                )
                            },
                            onClearBaseApk = { builderBaseApkUri = null },
                            onPickIcon = {
                                builderIconLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onCreateProject = { baseUri, name, pkg, verName, verCode, preset, cfg, iconUri ->
                                viewModel.createAppFromBuilder(
                                    baseApkUri = baseUri,
                                    appName = name,
                                    packageName = pkg,
                                    versionName = verName,
                                    versionCode = verCode,
                                    preset = preset,
                                    configJson = cfg,
                                    customIconUri = iconUri,
                                )
                            },
                        )
                        StudioDestination.SIGNER -> SignerScreen(
                            currentLanguage = state.language,
                            themeMode = state.themeMode,
                            certConfig = state.certConfig,
                            certFingerprint = state.certFingerprint,
                            onSelectLanguage = viewModel::setLanguage,
                            onSetThemeMode = viewModel::setThemeMode,
                            onRegenerateKey = viewModel::regenerateSigningKey,
                            onEmailClick = openEmail,
                            onFacebookClick = openFacebook,
                            onUpdateClick = checkUpdate,
                        )
                    }
                }
            }
        }

        if (showAboutDialog) {
            AlertDialog(
                onDismissRequest = { showAboutDialog = false },
                title = { Text(strings.aboutSectionTitle) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(strings.developerLabel, style = MaterialTheme.typography.labelSmall)
                                Text(strings.developerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text("${strings.appVersionLabel}: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        OutlinedButton(
                            onClick = openEmail,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.contactEmailButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = openFacebook,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.contactFacebookButton)
                        }
                        Button(
                            onClick = {
                                showAboutDialog = false
                                checkUpdate()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.updateButton)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAboutDialog = false }) {
                        Text(strings.confirm)
                    }
                },
            )
        }

        if (state.isBusy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        state.busyMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun openDeveloperEmail(context: Context) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:$DEVELOPER_EMAIL")
        putExtra(Intent.EXTRA_SUBJECT, "APK Forge Feedback")
    }
    runCatching { context.startActivity(intent) }
}

private fun openUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
}
