package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.CertSubjectConfig
import com.example.i18n.LocalAppStrings
import com.example.ui.components.LanguagePillSelector
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ThemeMode

@Composable
fun SignerScreen(
    currentLanguage: AppLanguage,
    themeMode: ThemeMode,
    certConfig: CertSubjectConfig,
    certFingerprint: String,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onRegenerateKey: (CertSubjectConfig) -> Unit,
    onEmailClick: () -> Unit,
    onFacebookClick: () -> Unit,
    onUpdateClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    var cn by remember(certConfig) { mutableStateOf(certConfig.commonName) }
    var org by remember(certConfig) { mutableStateOf(certConfig.organization) }
    var ou by remember(certConfig) { mutableStateOf(certConfig.orgUnit) }
    var country by remember(certConfig) { mutableStateOf(certConfig.country) }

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
                        text = strings.signerTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = strings.signerSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Language Switcher Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(strings.languageSectionTitle, style = MaterialTheme.typography.titleMedium)
                        LanguagePillSelector(
                            currentLanguage = currentLanguage,
                            onSelectLanguage = onSelectLanguage,
                        )
                    }
                }
            }

            // 3-Way Theme Mode Card (System / Light / Dark)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(strings.themeModeTitle, style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilterChip(
                                selected = themeMode == ThemeMode.SYSTEM,
                                onClick = { onSetThemeMode(ThemeMode.SYSTEM) },
                                label = { Text(strings.systemModeLabel) },
                                leadingIcon = { Icon(Icons.Rounded.BrightnessAuto, contentDescription = null) },
                                modifier = Modifier.testTag("theme_system_chip"),
                            )
                            FilterChip(
                                selected = themeMode == ThemeMode.LIGHT,
                                onClick = { onSetThemeMode(ThemeMode.LIGHT) },
                                label = { Text(strings.lightModeLabel) },
                                leadingIcon = { Icon(Icons.Rounded.LightMode, contentDescription = null) },
                                modifier = Modifier.testTag("theme_light_chip"),
                            )
                            FilterChip(
                                selected = themeMode == ThemeMode.DARK,
                                onClick = { onSetThemeMode(ThemeMode.DARK) },
                                label = { Text(strings.darkModeLabel) },
                                leadingIcon = { Icon(Icons.Rounded.DarkMode, contentDescription = null) },
                                modifier = Modifier.testTag("theme_dark_chip"),
                            )
                        }
                    }
                }
            }

            // About, Contact & Update Card
            item {
                AboutContactUpdateCard(
                    onEmailClick = onEmailClick,
                    onFacebookClick = onFacebookClick,
                    onUpdateClick = onUpdateClick,
                )
            }

            // Certificate Card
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(strings.activeCertificateTitle, style = MaterialTheme.typography.titleMedium)
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(strings.signatureSchemeLabel, style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = strings.schemeV1V2,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(strings.fingerprintLabel, style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = certFingerprint,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = cn,
                            onValueChange = { cn = it },
                            label = { Text(strings.commonNameLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = org,
                            onValueChange = { org = it },
                            label = { Text(strings.organizationLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = ou,
                                onValueChange = { ou = it },
                                label = { Text(strings.orgUnitLabel) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = country,
                                onValueChange = { country = it.take(2).uppercase() },
                                label = { Text(strings.countryLabel) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Button(
                            onClick = {
                                onRegenerateKey(
                                    CertSubjectConfig(
                                        commonName = cn.trim().ifBlank { "APK Forge Studio" },
                                        organization = org.trim().ifBlank { "Mobile Craft" },
                                        orgUnit = ou.trim().ifBlank { "Engineering" },
                                        country = country.trim().ifBlank { "MM" },
                                    ),
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("regenerate_rsa_key_button"),
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(strings.regenerateKeyButton)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
