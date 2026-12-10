package com.example.i18n

import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val shortBadge: String,
) {
    MYANMAR("my", "မြန်မာ", "MY"),
    PAO("blk", "ပအိုဝ်ႏ", "PAO"),
    THAI("th", "ไทย", "TH"),
    ENGLISH("en", "English", "EN");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: MYANMAR
    }
}

data class AppStrings(
    val appTitle: String,
    val appSubtitle: String,
    val navStudio: String,
    val navApps: String,
    val navWorkspace: String,
    val navBuilder: String,
    val navSigner: String,

    // Home Studio
    val heroHeadline: String,
    val heroDescription: String,
    val pickApkButton: String,
    val createNewAppButton: String,
    val quickInspectInstalled: String,
    val recentProjectsTitle: String,
    val noProjectsTitle: String,
    val noProjectsDesc: String,
    val openProject: String,
    val deleteProject: String,
    val modifiedEntriesLabel: String,
    val languageSectionTitle: String,

    // Installed Apps Browser
    val installedAppsTitle: String,
    val searchAppsHint: String,
    val userAppsTab: String,
    val allAppsTab: String,
    val extractAndEdit: String,
    val packageLabel: String,
    val versionLabel: String,
    val sizeLabel: String,
    val loadingApps: String,
    val noMatchingApps: String,

    // Workspace Tabs & Actions
    val workspaceTitle: String,
    val noActiveProjectTitle: String,
    val noActiveProjectDesc: String,
    val tabOverview: String,
    val tabFiles: String,
    val tabManifest: String,
    val tabResources: String,
    val buildAndSignButton: String,
    val buildingApk: String,
    val saveApkButton: String,
    val shareApkButton: String,
    val buildSuccessTitle: String,
    val buildSuccessDesc: String,
    val buildErrorTitle: String,

    // Overview
    val appInfoCardTitle: String,
    val appNameField: String,
    val packageNameField: String,
    val versionNameField: String,
    val versionCodeField: String,
    val minSdkField: String,
    val targetSdkField: String,
    val apkStatsTitle: String,
    val totalFilesLabel: String,
    val dexFilesLabel: String,
    val resFilesLabel: String,
    val nativeLibsLabel: String,
    val permissionsTitle: String,
    val noPermissionsFound: String,
    val applyQuickEdits: String,
    val quickEditsApplied: String,
    val replaceAppIcon: String,
    val iconReplacedMsg: String,

    // File Explorer
    val searchFilesHint: String,
    val addFileButton: String,
    val newAssetButton: String,
    val replaceFile: String,
    val deleteFile: String,
    val viewEditFile: String,
    val restoreOriginal: String,
    val modifiedBadge: String,
    val addedBadge: String,
    val deletedBadge: String,
    val saveFileChanges: String,
    val cancel: String,
    val confirm: String,
    val newFilePathLabel: String,
    val newFileContentLabel: String,
    val binaryPreviewNote: String,

    // Manifest XML
    val manifestXmlTitle: String,
    val manifestSearchHint: String,
    val manifestStringsTitle: String,
    val editStringTitle: String,
    val originalValueLabel: String,
    val newValueLabel: String,
    val decodedXmlView: String,
    val manifestStringPoolView: String,

    // Resources (ARSC)
    val resourcesTitle: String,
    val searchResourcesHint: String,
    val arscStringsCount: String,
    val arscNotFound: String,
    val editResourceString: String,

    // App Creator / Builder Studio
    val builderTitle: String,
    val builderSubtitle: String,
    val baseSourceTitle: String,
    val useSelfAsTemplate: String,
    val useSelfTemplateDesc: String,
    val pickBaseApkTemplate: String,
    val pickBaseApkDesc: String,
    val appIdentityTitle: String,
    val builderPresetLabel: String,
    val presetUtility: String,
    val presetWebPortal: String,
    val presetMediaKit: String,
    val presetLanguagePack: String,
    val customConfigJsonLabel: String,
    val customAppIconLabel: String,
    val chooseIconFromGallery: String,
    val createAndOpenProject: String,
    val creatingProjectMsg: String,
    val templateNotes: String,

    // Signer & Keystore
    val signerTitle: String,
    val signerSubtitle: String,
    val activeCertificateTitle: String,
    val commonNameLabel: String,
    val organizationLabel: String,
    val orgUnitLabel: String,
    val countryLabel: String,
    val signatureSchemeLabel: String,
    val schemeV1V2: String,
    val regenerateKeyButton: String,
    val keyGeneratedMsg: String,
    val fingerprintLabel: String,
    val themeModeTitle: String,
    val systemModeLabel: String,
    val darkModeLabel: String,
    val lightModeLabel: String,

    // About, Contact & Update
    val aboutSectionTitle: String,
    val developerLabel: String,
    val developerName: String,
    val contactTitle: String,
    val contactEmailButton: String,
    val contactFacebookButton: String,
    val updateButton: String,
    val appVersionLabel: String,
    val updateCheckedMsg: String,
    val shareApkDirectButton: String,
    val filterAllFiles: String,
    val filterImages: String,
    val filterXml: String,
    val filterAssets: String,
    val filterDex: String,
    val swapImageFromGallery: String,
    val decompiledXmlNote: String,
    val dexInfoTitle: String,
    val dexClassesCountLabel: String,
    val dexStringsCountLabel: String,

    // Status & Errors
    val parsingApkMsg: String,
    val apkLoadedMsg: String,
    val errorOpeningApk: String,
    val exportedToMsg: String,
)

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.MYANMAR -> MyanmarStrings
    AppLanguage.PAO -> PaoStrings
    AppLanguage.THAI -> ThaiStrings
}
