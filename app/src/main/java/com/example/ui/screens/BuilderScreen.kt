package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.engine.AppBlueprintPreset
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun BuilderScreen(
    selectedBaseApkUri: Uri?,
    selectedIconUri: Uri?,
    onPickBaseApk: () -> Unit,
    onClearBaseApk: () -> Unit,
    onPickIcon: () -> Unit,
    onCreateProject: (
        baseApkUri: Uri?,
        appName: String,
        packageName: String,
        versionName: String,
        versionCode: Int,
        preset: AppBlueprintPreset,
        configJson: String,
        customIconUri: Uri?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    var appName by remember { mutableStateOf("My Custom App") }
    var packageName by remember { mutableStateOf("com.craft.myapp.studio") }
    var versionName by remember { mutableStateOf("1.0.0") }
    var versionCode by remember { mutableStateOf("1") }
    var selectedPreset by remember { mutableStateOf(AppBlueprintPreset.UTILITY) }
    var configJson by remember { mutableStateOf(AppBlueprintPreset.UTILITY.defaultConfigJson) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.builderTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = strings.builderSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Base Source Selection
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(strings.baseSourceTitle, style = MaterialTheme.typography.titleMedium)

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = selectedBaseApkUri == null,
                                onClick = onClearBaseApk,
                                label = { Text(strings.useSelfAsTemplate) },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                                modifier = Modifier.testTag("builder_template_self"),
                            )
                            FilterChip(
                                selected = selectedBaseApkUri != null,
                                onClick = onPickBaseApk,
                                label = { Text(strings.pickBaseApkTemplate) },
                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                                modifier = Modifier.testTag("builder_template_custom"),
                            )
                        }

                        Text(
                            text = if (selectedBaseApkUri == null) strings.useSelfTemplateDesc else strings.pickBaseApkDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // App Identity & Preset Configuration
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(strings.appIdentityTitle, style = MaterialTheme.typography.titleMedium)

                        OutlinedTextField(
                            value = appName,
                            onValueChange = { appName = it },
                            label = { Text(strings.appNameField) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("builder_app_name_field"),
                        )
                        OutlinedTextField(
                            value = packageName,
                            onValueChange = { packageName = it },
                            label = { Text(strings.packageNameField) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("builder_package_name_field"),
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
                                value = versionCode,
                                onValueChange = { versionCode = it.filter(Char::isDigit) },
                                label = { Text(strings.versionCodeField) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Text(
                            text = strings.builderPresetLabel,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AppBlueprintPreset.entries.forEach { preset ->
                                val label = when (preset) {
                                    AppBlueprintPreset.UTILITY -> strings.presetUtility
                                    AppBlueprintPreset.WEB_PORTAL -> strings.presetWebPortal
                                    AppBlueprintPreset.MEDIA_KIT -> strings.presetMediaKit
                                    AppBlueprintPreset.LANGUAGE_PACK -> strings.presetLanguagePack
                                }
                                FilterChip(
                                    selected = selectedPreset == preset,
                                    onClick = {
                                        selectedPreset = preset
                                        configJson = preset.defaultConfigJson
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("preset_${preset.id}"),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = configJson,
                            onValueChange = { configJson = it },
                            label = { Text(strings.customConfigJsonLabel) },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = strings.customAppIconLabel,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            OutlinedButton(
                                onClick = onPickIcon,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("builder_pick_icon_button"),
                            ) {
                                Icon(
                                    imageVector = if (selectedIconUri != null) Icons.Rounded.CheckCircle else Icons.Rounded.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(strings.chooseIconFromGallery)
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = strings.templateNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            item {
                Button(
                    onClick = {
                        onCreateProject(
                            selectedBaseApkUri,
                            appName.trim().ifBlank { "Custom App" },
                            packageName.trim().ifBlank { "com.custom.app" },
                            versionName.trim().ifBlank { "1.0.0" },
                            versionCode.toIntOrNull() ?: 1,
                            selectedPreset,
                            configJson,
                            selectedIconUri,
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("builder_generate_project_button"),
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(strings.createAndOpenProject)
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
