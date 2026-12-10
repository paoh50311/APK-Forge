# APK Forge

Multilingual Android APK Editor & App Studio (**မြန်မာ · ပအိုဝ်ႏ · ไทย · English**).

- **Developer:** ခွန်အေးထွန် (Khun Aye Htun)
- **Email:** htunofficial9@gmail.com
- **Facebook:** https://www.facebook.com/share/1MrdEedtCr/

## Download APK from GitHub Releases

1. Open the **Releases** page on GitHub.
2. Download **`APK-Forge-v*.apk`** directly from the release assets.
3. Install on Android 7.0 (API 24) or higher.

## Automatic GitHub Release APK Build

This repository includes `.github/workflows/release-apk.yml`, which automatically builds and attaches ready-to-download `.apk` files (`APK-Forge-<tag>.apk`, debug APK, and `SHA256SUMS.txt`) to GitHub Releases whenever:

- You push a version tag:
  ```bash
  git tag v1.0.0
  git push origin v1.0.0
  ```
- Or you publish a Release on GitHub,
- Or you manually trigger **Actions → Build & Release APK → Run workflow**.

### Optional Persistent Release Keystore (GitHub Secrets)

If you want all GitHub Release builds to use your own upload keystore:
- `KEYSTORE_BASE64`: Base64-encoded `.jks` keystore (`base64 -w0 my-upload-key.jks`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password (alias: `upload`)

If those secrets are not configured yet, the workflow automatically generates a valid signing key on CI so your Release APK still builds and uploads without errors.
