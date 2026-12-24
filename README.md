<p align="center">
  <img src="docs/assets/drakegfx.svg" width="88" height="88" alt="DrakeGFX icon">
</p>

<h1 align="center">DrakeGFX</h1>

<p align="center">
  An Android skin manager for the India and Global editions of MLBB.<br>
  Browse heroes offline, save skin ZIPs and restore your original files.
</p>

<p align="center">
  <a href="https://github.com/Pandee69420/DrakeGFX/releases/tag/v1.1"><img src="docs/assets/version.svg" alt="Release v1.1"></a>
  <a href="#install"><img src="docs/assets/android.svg" alt="Android 11 or newer"></a>
  <a href="LICENSE"><img src="docs/assets/license.svg" alt="License GPL-3.0-only"></a>
</p>

<p align="center">
  <a href="https://github.com/Pandee69420/DrakeGFX/releases/download/v1.1/DrakeGFX-v1.1.apk"><img src="docs/assets/download.svg" width="240" alt="Download the signed DrakeGFX v1.1 APK"></a>
</p>

<p align="center">
  <a href="#install">Installation</a> ·
  <a href="https://github.com/Pandee69420/DrakeGFX/releases/download/v1.1/DrakeGFX-v1.1.apk.sha256">SHA-256 checksum</a> ·
  <a href="CHANGELOG.md">Release notes</a> ·
  <a href="#build-and-test">Build from source</a>
</p>

> [!WARNING]
> **Modifying game files can lead to an account ban.** Only make changes you are authorized to make. Finish your match, close the game and remove it from recents before using DrakeGFX. These precautions cannot guarantee protection from a ban.

## Explore DrakeGFX

<p align="center">
  <a href="docs/screenshots/heroes.png"><img src="docs/screenshots/heroes.png" width="32%" alt="Heroes catalogue with search and role filters"></a>
  <a href="docs/screenshots/skins.png"><img src="docs/screenshots/skins.png" width="32%" alt="Alucard’s profile and starting skin options"></a>
  <a href="docs/screenshots/favorites.png"><img src="docs/screenshots/favorites.png" width="32%" alt="Favorites grid with four saved pairings and batch actions"></a>
</p>

| Feature | What you can do in v1.1 |
| --- | --- |
| **Offline catalogue** | Search 134 heroes, filter by role and preview skins. Find sources for 3,416 starting and target skin pairings. |
| **ZIP library** | Import a ZIP from your device or download from a source you trust. Track or cancel a transfer and reuse saved ZIPs offline. |
| **Favorites** | Save one pairing per hero. Replacing an applied favorite restores it first and keeps the ZIP in your Library. |
| **File conflicts** | DrakeGFX skips overlapping files by default. Turn off **Always skip files with conflicts** in Settings to review them yourself. |
| **Restoration** | Restore one skin or a group. DrakeGFX keeps backups separate for each edition and preserves files changed by game updates. |

## Install

1. On Android 11 or newer, [download DrakeGFX-v1.1.apk](https://github.com/Pandee69420/DrakeGFX/releases/download/v1.1/DrakeGFX-v1.1.apk) or select the signed APK under **Assets** on the [v1.1 release page](https://github.com/Pandee69420/DrakeGFX/releases/tag/v1.1). GitHub’s source archives contain the project files.
2. Open the APK to install it. You can browse the catalogue and save ZIPs without Shizuku.
3. To change game files, install [Shizuku](https://shizuku.rikka.app/) and follow its [wireless debugging guide](https://shizuku.rikka.app/guide/setup/#start-via-wireless-debugging). Start Shizuku again after restarting your device.
4. In **Settings**, check the selected edition and grant Shizuku access. **Help** reopens the first-launch guide.

**Updating an existing installation?** Restore applied skins first. See the [upgrade instructions](CHANGELOG.md#updating) if Android reports a signature conflict.

<details>
<summary>Verify the APK and signing certificate</summary>

Compare the APK’s SHA-256 hash with the [published checksum](https://github.com/Pandee69420/DrakeGFX/releases/download/v1.1/DrakeGFX-v1.1.apk.sha256). To check the signature, run the following command with Android SDK Build Tools.

```sh
apksigner verify --print-certs DrakeGFX-v1.1.apk
```

The signing certificate’s SHA-256 fingerprint should match this value.

```text
AE1C471DEFBBCE5B8EE45389AD191755FE373B9520A4D16909A8CB731BF4E5F0
```

</details>

## Apply and restore skins

1. In **Heroes**, choose a hero, the starting skin you use in the game and the skin you want to see.
2. Download or import the matching ZIP, then select **Inject**. Restore the previous skin before applying another to the same hero to avoid mixed effects.
3. Open **Library** to find all saved ZIPs and restore individual skins. Save frequently used pairings to **Favorites** for quick access.

**Inject all** in Favorites uses ZIPs you have already saved. The scope of **Restore all** depends on where you tap it.

| Where | What Restore all affects |
| --- | --- |
| **Favorites** | Only applied favorites in the selected edition |
| **Library** | Every applied skin in the selected edition |

> [!IMPORTANT]
> **Restore before updating the game, clearing app data or uninstalling DrakeGFX.** Clearing app data or uninstalling erases private restore records. If an operation is interrupted, reopen Library and follow the recovery prompt.

Game operations support the primary Android user and the existing assets directory for India (`com.mobiin.gp`) or Global (`com.mobile.legends`). Archive contents cannot select the destination.

## Privacy and external sources

The catalogue is bundled with the app. Opening a source contacts the third-party host, which can receive your IP address and browser information and may set cookies. Some pages contain ads. Check the host and file before downloading. Browser links can change or expire. A listing title does not establish that an archive is safe, authorized or compatible with your game version.

The library, original files and recovery records are stored in private app storage. Android can back up preferences, including favorites and custom source links. Keep private or temporary credentials out of saved URLs.

## Build and test

Use Android Studio with Android SDK Platform 37 or the included Gradle wrapper. The Gradle daemon uses Java 25. The first build needs network access for the toolchain and dependencies. For command-line builds configure the Android SDK through `ANDROID_HOME` or the local `sdk.dir` property in `local.properties`.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
python -B -m unittest discover -s tools
```

On Windows use `.\gradlew.bat` in PowerShell. The Python checks use Python 3.9 or newer. Tests that require local sample ZIPs skip when those fixtures are absent. Use `:app:connectedDebugAndroidTest` with an isolated emulator for the Android tests.

| Build | Application ID | Behavior |
| --- | --- | --- |
| Debug | `com.example.drakegfx.debug` | Starts in the private Sandbox. Use this build for development. |
| Release | `com.example.drakegfx` | Supports installed game editions only. Release packaging requires a private signing key. |

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Both builds can be installed together. Each has separate storage, permission grants and backups. Restore changes in the build that applied them.

See [development notes](DEVELOPMENT.md) for architecture, release signing and catalogue maintenance. See [v1.1 release notes](CHANGELOG.md) for changes since v1.0.

## Third-party credits

DrakeGFX is an independent fan project unaffiliated with Moonton. Mobile Legends, Moba Legends, hero names and artwork belong to Moonton and their respective rights holders.

- The catalogue adapts records from [MLBBDex](https://github.com/achedon12/mlbb) by achedon12 and the [Mobile Legends Wiki](https://mobilelegends.fandom.com/). Wiki-derived material is shared under [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/).
- Skin ZIPs are hosted by their respective uploaders. DrakeGFX lists source links and credits SFile uploaders in the app.
- See the [third-party notices](app/src/main/assets/THIRD-PARTY.md) for catalogue sources, artwork rights and library licenses, including Shizuku, AndroidX and Kotlin.

## Copyright and contact

Copyright © 2026 Pandee · [drakegfx0@gmail.com](mailto:drakegfx0@gmail.com)

Pandee created DrakeGFX with help from [OpenAI Codex](https://openai.com/codex/) on implementation, testing and documentation.

DrakeGFX’s original source code and tools are licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). The software comes without warranty. If you distribute an APK, make the corresponding source for that exact build available under the same license.
