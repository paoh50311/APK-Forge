package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.ApkEntryItem
import com.example.engine.ApkWorkspaceData
import com.example.engine.ArscStringEntry
import com.example.engine.AxmlCodec
import com.example.engine.AxmlDocument
import com.example.engine.EntryStatus
import com.example.i18n.LocalAppStrings
import com.example.ui.components.formatByteSize
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File

private enum class FileCategoryFilter {
    ALL,
    IMAGES,
    XML,
    ASSETS,
    DEX,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    workspace: ApkWorkspaceData?,
    lastBuiltApk: File?,
    onGoHome: () -> Unit,
    onApplyIdentityPatch: (
        appName: String,
        packageName: String,
        versionName: String,
        versionCode: Int?,
        minSdk: Int?,
        targetSdk: Int?,
    ) -> Unit,
    onSwapAppIcon: () -> Unit,
    onLoadEntryBytes: suspend (ApkEntryItem) -> ByteArray?,
    onSaveEntryText: (path: String, content: String) -> Unit,
    onImportNewFileToArchive: (targetPath: String) -> Unit,
    onReplaceEntry: (targetPath: String) -> Unit,
    onSwapImageEntry: (targetPath: String) -> Unit,
    onPatchBinaryXmlString: (entryPath: String, index: Int, newValue: String) -> Unit,
    onDeleteEntry: (path: String) -> Unit,
    onRestoreEntry: (path: String) -> Unit,
    onPatchManifestString: (index: Int, newValue: String) -> Unit,
    onPatchArscString: (index: Int, newValue: String) -> Unit,
    onBuildAndSign: () -> Unit,
    onSaveSignedApk: () -> Unit,
    onShareSignedApk: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current

    if (workspace == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.widthIn(max = 460.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = strings.noActiveProjectTitle,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = strings.noActiveProjectDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onGoHome,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("workspace_go_home_button"),
                    ) {
                        Text(strings.navStudio)
                    }
                }
            }
        }
        return
    }

    var selectedTab by remember(workspace.meta.id) { mutableIntStateOf(0) }
    val tabs = listOf(
        strings.tabOverview,
        strings.tabFiles,
        strings.tabManifest,
        strings.tabResources,
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
        ) {
            // Project Header + Build / Save / Share Action Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = workspace.meta.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${workspace.meta.packageName} • ${workspace.modifiedCount} ${strings.modifiedEntriesLabel}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = onShareSignedApk,
                            modifier = Modifier.testTag("workspace_header_share_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = strings.shareApkDirectButton,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Button(
                            onClick = onBuildAndSign,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("build_sign_apk_button"),
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.buildAndSignButton, maxLines = 1)
                        }
                    }

                    if (lastBuiltApk != null && lastBuiltApk.exists()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.buildSuccessTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = "${lastBuiltApk.name} (${formatByteSize(lastBuiltApk.length())})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onSaveSignedApk,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("save_signed_apk_button"),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(strings.saveApkButton)
                                }
                                FilledTonalButton(
                                    onClick = onShareSignedApk,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("share_signed_apk_button"),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(strings.shareApkButton)
                                }
                            }
                        }
                    }
                }
            }

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("workspace_tab_$idx"),
                    )
                }
            }

            when (selectedTab) {
                0 -> OverviewSubTab(
                    workspace = workspace,
                    onApplyIdentityPatch = onApplyIdentityPatch,
                    onSwapAppIcon = onSwapAppIcon,
                )
                1 -> FilesSubTab(
                    workspace = workspace,
                    onLoadEntryBytes = onLoadEntryBytes,
                    onSaveEntryText = onSaveEntryText,
                    onImportNewFileToArchive = onImportNewFileToArchive,
                    onReplaceEntry = onReplaceEntry,
                    onSwapImageEntry = onSwapImageEntry,
                    onPatchBinaryXmlString = onPatchBinaryXmlString,
                    onDeleteEntry = onDeleteEntry,
                    onRestoreEntry = onRestoreEntry,
                )
                2 -> ManifestSubTab(
                    workspace = workspace,
                    onPatchManifestString = onPatchManifestString,
                )
                3 -> ResourcesSubTab(
                    workspace = workspace,
                    onPatchArscString = onPatchArscString,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewSubTab(
    workspace: ApkWorkspaceData,
    onApplyIdentityPatch: (String, String, String, Int?, Int?, Int?) -> Unit,
    onSwapAppIcon: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val manifest = workspace.manifest

    var appName by remember(workspace.meta.id, workspace.meta.displayName) {
        mutableStateOf(workspace.meta.displayName)
    }
    var packageName by remember(workspace.meta.id, manifest?.packageName) {
        mutableStateOf(manifest?.packageName?.ifBlank { workspace.meta.packageName } ?: workspace.meta.packageName)
    }
    var versionName by remember(workspace.meta.id, manifest?.versionName) {
        mutableStateOf(manifest?.versionName ?: workspace.meta.versionName)
    }
    var versionCodeText by remember(workspace.meta.id, manifest?.versionCode) {
        mutableStateOf((manifest?.versionCode ?: workspace.meta.versionCode).toString())
    }
    var minSdkText by remember(workspace.meta.id, manifest?.minSdk) {
        mutableStateOf(manifest?.minSdk?.toString() ?: "")
    }
    var targetSdkText by remember(workspace.meta.id, manifest?.targetSdk) {
        mutableStateOf(manifest?.targetSdk?.toString() ?: "")
    }

    val totalEntries = workspace.entries.count { it.status != EntryStatus.DELETED }
    val dexCount = workspace.entries.count { it.status != EntryStatus.DELETED && it.path.endsWith(".dex") }
    val resCount = workspace.entries.count { it.status != EntryStatus.DELETED && it.path.startsWith("res/") }
    val libCount = workspace.entries.count { it.status != EntryStatus.DELETED && it.path.endsWith(".so") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(strings.appInfoCardTitle, style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(
                            onClick = onSwapAppIcon,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("swap_app_icon_button"),
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.replaceAppIcon)
                        }
                    }

                    OutlinedTextField(
                        value = appName,
                        onValueChange = { appName = it },
                        label = { Text(strings.appNameField) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_app_name_field"),
                    )
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it },
                        label = { Text(strings.packageNameField) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_package_name_field"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = versionName,
                            onValueChange = { versionName = it },
                            label = { Text(strings.versionNameField) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = versionCodeText,
                            onValueChange = { versionCodeText = it.filter(Char::isDigit) },
                            label = { Text(strings.versionCodeField) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = minSdkText,
                            onValueChange = { minSdkText = it.filter(Char::isDigit) },
                            label = { Text(strings.minSdkField) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = targetSdkText,
                            onValueChange = { targetSdkText = it.filter(Char::isDigit) },
                            label = { Text(strings.targetSdkField) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Button(
                        onClick = {
                            onApplyIdentityPatch(
                                appName.trim(),
                                packageName.trim(),
                                versionName.trim(),
                                versionCodeText.toIntOrNull(),
                                minSdkText.toIntOrNull(),
                                targetSdkText.toIntOrNull(),
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("apply_identity_patch_button"),
                    ) {
                        Text(strings.applyQuickEdits)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(strings.apkStatsTitle, style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatBadge(strings.totalFilesLabel, totalEntries.toString(), Modifier.weight(1f))
                        StatBadge(strings.dexFilesLabel, dexCount.toString(), Modifier.weight(1f))
                        StatBadge(strings.resFilesLabel, resCount.toString(), Modifier.weight(1f))
                        StatBadge(strings.nativeLibsLabel, libCount.toString(), Modifier.weight(1f))
                    }
                }
            }
        }

        if (workspace.dexSummary.dexFilesCount > 0) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(strings.dexInfoTitle, style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatBadge(
                                strings.dexClassesCountLabel,
                                workspace.dexSummary.totalClasses.toString(),
                                Modifier.weight(1f),
                            )
                            StatBadge(
                                "Methods",
                                workspace.dexSummary.totalMethods.toString(),
                                Modifier.weight(1f),
                            )
                            StatBadge(
                                strings.dexStringsCountLabel,
                                workspace.dexSummary.totalStrings.toString(),
                                Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(strings.permissionsTitle, style = MaterialTheme.typography.titleMedium)
                    val perms = manifest?.permissions.orEmpty()
                    if (perms.isEmpty()) {
                        Text(
                            text = strings.noPermissionsFound,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            perms.forEach { perm ->
                                AssistChip(
                                    onClick = {},
                                    label = {
                                        Text(
                                            text = perm.removePrefix("android.permission."),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FilesSubTab(
    workspace: ApkWorkspaceData,
    onLoadEntryBytes: suspend (ApkEntryItem) -> ByteArray?,
    onSaveEntryText: (String, String) -> Unit,
    onImportNewFileToArchive: (String) -> Unit,
    onReplaceEntry: (String) -> Unit,
    onSwapImageEntry: (String) -> Unit,
    onPatchBinaryXmlString: (String, Int, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onRestoreEntry: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(FileCategoryFilter.ALL) }
    var inspectingEntry by remember { mutableStateOf<ApkEntryItem?>(null) }
    var showNewAssetDialog by remember { mutableStateOf(false) }
    var showImportPathDialog by remember { mutableStateOf(false) }

    val filtered = remember(workspace.entries, search, category) {
        workspace.entries.filter { entry ->
            val matchesCat = when (category) {
                FileCategoryFilter.ALL -> true
                FileCategoryFilter.IMAGES -> entry.isImage
                FileCategoryFilter.XML -> entry.path.endsWith(".xml", true)
                FileCategoryFilter.ASSETS -> entry.path.startsWith("assets/")
                FileCategoryFilter.DEX -> entry.path.endsWith(".dex", true)
            }
            matchesCat && (search.isBlank() || entry.path.contains(search, ignoreCase = true))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(strings.searchFilesHint) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("files_search_field"),
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = category == FileCategoryFilter.ALL,
                    onClick = { category = FileCategoryFilter.ALL },
                    label = { Text(strings.filterAllFiles) },
                )
                FilterChip(
                    selected = category == FileCategoryFilter.IMAGES,
                    onClick = { category = FileCategoryFilter.IMAGES },
                    label = { Text(strings.filterImages) },
                )
                FilterChip(
                    selected = category == FileCategoryFilter.XML,
                    onClick = { category = FileCategoryFilter.XML },
                    label = { Text(strings.filterXml) },
                )
                FilterChip(
                    selected = category == FileCategoryFilter.ASSETS,
                    onClick = { category = FileCategoryFilter.ASSETS },
                    label = { Text(strings.filterAssets) },
                )
                FilterChip(
                    selected = category == FileCategoryFilter.DEX,
                    onClick = { category = FileCategoryFilter.DEX },
                    label = { Text(strings.filterDex) },
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { showImportPathDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_file_entry_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.addFileButton, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { showNewAssetDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("new_text_asset_button"),
                ) {
                    Icon(Icons.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.newAssetButton, maxLines = 1)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.path }) { entry ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { inspectingEntry = entry },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                entry.isImage -> Icons.Rounded.Image
                                entry.isTextEditable || entry.isLikelyBinaryXml() -> Icons.Rounded.Code
                                else -> Icons.Rounded.Description
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.path,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatByteSize(entry.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (entry.status != EntryStatus.ORIGINAL) {
                            val badgeText = when (entry.status) {
                                EntryStatus.MODIFIED -> strings.modifiedBadge
                                EntryStatus.ADDED -> strings.addedBadge
                                EntryStatus.DELETED -> strings.deletedBadge
                                EntryStatus.ORIGINAL -> ""
                            }
                            Surface(
                                color = when (entry.status) {
                                    EntryStatus.DELETED -> MaterialTheme.colorScheme.errorContainer
                                    EntryStatus.ADDED -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        IconButton(onClick = {
                            if (entry.isImage) onSwapImageEntry(entry.path) else onReplaceEntry(entry.path)
                        }) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = strings.replaceFile)
                        }
                        if (entry.status == EntryStatus.DELETED || entry.status == EntryStatus.MODIFIED) {
                            IconButton(onClick = { onRestoreEntry(entry.path) }) {
                                Icon(Icons.Rounded.Restore, contentDescription = strings.restoreOriginal)
                            }
                        } else {
                            IconButton(onClick = { onDeleteEntry(entry.path) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = strings.deleteFile,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    inspectingEntry?.let { entry ->
        FileInspectorDialog(
            entry = entry,
            onLoadBytes = { onLoadEntryBytes(entry) },
            onSaveText = { newText ->
                onSaveEntryText(entry.path, newText)
                inspectingEntry = null
            },
            onPatchBinaryXmlString = { idx, newVal ->
                onPatchBinaryXmlString(entry.path, idx, newVal)
            },
            onSwapImage = {
                inspectingEntry = null
                onSwapImageEntry(entry.path)
            },
            onReplace = {
                inspectingEntry = null
                onReplaceEntry(entry.path)
            },
            onDismiss = { inspectingEntry = null },
        )
    }

    if (showNewAssetDialog) {
        NewTextAssetDialog(
            onConfirm = { path, content ->
                onSaveEntryText(path, content)
                showNewAssetDialog = false
            },
            onDismiss = { showNewAssetDialog = false },
        )
    }

    if (showImportPathDialog) {
        ImportTargetPathDialog(
            onConfirm = { path ->
                showImportPathDialog = false
                onImportNewFileToArchive(path)
            },
            onDismiss = { showImportPathDialog = false },
        )
    }
}

@Composable
private fun FileInspectorDialog(
    entry: ApkEntryItem,
    onLoadBytes: suspend () -> ByteArray?,
    onSaveText: (String) -> Unit,
    onPatchBinaryXmlString: (index: Int, newValue: String) -> Unit,
    onSwapImage: () -> Unit,
    onReplace: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var loadedBytes by remember(entry.path) { mutableStateOf<ByteArray?>(null) }
    var textDraft by remember(entry.path) { mutableStateOf("") }
    var decodedBinaryXml by remember(entry.path) { mutableStateOf<AxmlDocument?>(null) }
    var editingXmlStringPair by remember { mutableStateOf<Pair<Int, String>?>(null) }

    LaunchedEffect(entry.path) {
        val bytes = onLoadBytes()
        loadedBytes = bytes
        if (bytes != null) {
            if (entry.isLikelyBinaryXml()) {
                decodedBinaryXml = runCatching { AxmlCodec.parse(bytes) }.getOrNull()
            } else if (entry.isTextEditable) {
                textDraft = String(bytes, Charsets.UTF_8)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = entry.path,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            val bytes = loadedBytes
            val axml = decodedBinaryXml
            if (bytes == null) {
                Text("...")
            } else if (entry.isImage) {
                val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = entry.path,
                            modifier = Modifier
                                .size(150.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                        Text("${bmp.width} × ${bmp.height} px • ${formatByteSize(bytes.size.toLong())}")
                    } else {
                        Text(strings.binaryPreviewNote)
                    }
                    OutlinedButton(onClick = onSwapImage, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(strings.swapImageFromGallery)
                    }
                }
            } else if (axml != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.decompiledXmlNote, style = MaterialTheme.typography.labelMedium)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp),
                    ) {
                        Text(
                            text = axml.decodedXml,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState()),
                        )
                    }
                    if (axml.strings.isNotEmpty()) {
                        Text(strings.manifestStringsTitle, style = MaterialTheme.typography.labelMedium)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            axml.strings.forEachIndexed { idx, s ->
                                if (s.isNotBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { editingXmlStringPair = idx to s },
                                    ) {
                                        Text(
                                            text = "#$idx  $s",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (entry.isTextEditable) {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                )
            } else {
                val hexPreview = remember(bytes) {
                    bytes.take(2048).chunked(16).joinToString("\n") { row ->
                        row.joinToString(" ") { "%02X".format(it) }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.binaryPreviewNote, style = MaterialTheme.typography.bodySmall)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                    ) {
                        Text(
                            text = hexPreview,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState()),
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (entry.isTextEditable && decodedBinaryXml == null) {
                Button(onClick = { onSaveText(textDraft) }) {
                    Text(strings.saveFileChanges)
                }
            } else {
                Button(onClick = onReplace) {
                    Text(strings.replaceFile)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )

    editingXmlStringPair?.let { (idx, orig) ->
        EditStringDialog(
            title = strings.editStringTitle,
            originalValue = orig,
            onConfirm = { updated ->
                onPatchBinaryXmlString(idx, updated)
                editingXmlStringPair = null
                onDismiss()
            },
            onDismiss = { editingXmlStringPair = null },
        )
    }
}

@Composable
private fun NewTextAssetDialog(
    onConfirm: (path: String, content: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var path by remember { mutableStateOf("assets/custom_config.json") }
    var content by remember { mutableStateOf("{\n  \"enabled\": true\n}") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.newAssetButton) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text(strings.newFilePathLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text(strings.newFileContentLabel) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (path.isNotBlank()) onConfirm(path.trim(), content) },
            ) {
                Text(strings.confirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun ImportTargetPathDialog(
    onConfirm: (path: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var path by remember { mutableStateOf("assets/imported_file.bin") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addFileButton) },
        text = {
            OutlinedTextField(
                value = path,
                onValueChange = { path = it },
                label = { Text(strings.newFilePathLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { if (path.isNotBlank()) onConfirm(path.trim()) }) {
                Text(strings.confirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun ManifestSubTab(
    workspace: ApkWorkspaceData,
    onPatchManifestString: (index: Int, newValue: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val manifest = workspace.manifest
    var showXml by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    var editingStringPair by remember { mutableStateOf<Pair<Int, String>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = showXml,
                onClick = { showXml = true },
                label = { Text(strings.decodedXmlView) },
                modifier = Modifier.testTag("manifest_xml_mode_chip"),
            )
            FilterChip(
                selected = !showXml,
                onClick = { showXml = false },
                label = { Text(strings.manifestStringPoolView) },
                modifier = Modifier.testTag("manifest_pool_mode_chip"),
            )
        }

        if (manifest == null) {
            Text(strings.errorOpeningApk)
            return
        }

        if (showXml) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                Text(
                    text = manifest.decodedXml,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState()),
                )
            }
        } else {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(strings.manifestSearchHint) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            val indexedStrings = remember(manifest.strings, search) {
                manifest.strings.mapIndexed { idx, s -> idx to s }
                    .filter { (_, s) -> s.isNotEmpty() && (search.isBlank() || s.contains(search, true)) }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(indexedStrings, key = { it.first }) { (idx, value) ->
                    StringEntryRow(
                        index = idx,
                        value = value,
                        onClick = { editingStringPair = idx to value },
                    )
                }
            }
        }
    }

    editingStringPair?.let { (idx, orig) ->
        EditStringDialog(
            title = strings.editStringTitle,
            originalValue = orig,
            onConfirm = { updated ->
                onPatchManifestString(idx, updated)
                editingStringPair = null
            },
            onDismiss = { editingStringPair = null },
        )
    }
}

@Composable
private fun ResourcesSubTab(
    workspace: ApkWorkspaceData,
    onPatchArscString: (index: Int, newValue: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var search by remember { mutableStateOf("") }
    var editingEntry by remember { mutableStateOf<ArscStringEntry?>(null) }

    val filtered = remember(workspace.arscStrings, search) {
        workspace.arscStrings.filter { entry ->
            entry.value.isNotBlank() &&
                (search.isBlank() || entry.value.contains(search, ignoreCase = true))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text(strings.searchResourcesHint) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("arsc_search_field"),
        )

        if (workspace.arscStrings.isEmpty()) {
            Text(
                text = strings.arscNotFound,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = "${filtered.size} / ${workspace.arscStrings.size} ${strings.arscStringsCount}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(filtered, key = { it.index }) { item ->
                    StringEntryRow(
                        index = item.index,
                        value = item.value,
                        onClick = { editingEntry = item },
                    )
                }
            }
        }
    }

    editingEntry?.let { entry ->
        EditStringDialog(
            title = strings.editResourceString,
            originalValue = entry.value,
            onConfirm = { newVal ->
                onPatchArscString(entry.index, newVal)
                editingEntry = null
            },
            onDismiss = { editingEntry = null },
        )
    }
}

@Composable
private fun StringEntryRow(
    index: Int,
    value: String,
    onClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = "#$index",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EditStringDialog(
    title: String,
    originalValue: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var draft by remember(originalValue) { mutableStateOf(originalValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${strings.originalValueLabel}: $originalValue",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text(strings.newValueLabel) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(draft) }) {
                Text(strings.confirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}
