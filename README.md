# DrakeGFX

DrakeGFX is an Android skin manager for MLBB. Browse the offline catalogue, save a skin ZIP from a source you trust or import one from your device, and keep one favorite pairing per hero. The app tracks applied files separately for the India and Global editions.

**Account risk.** Modifying game files can lead to a ban. Only make changes you are authorized to make. Finish your match, close the game and remove it from recents before using DrakeGFX. These precautions cannot guarantee protection from a ban.

## Install

1. On Android 11 or newer, open this repository’s **Releases** page and download the signed APK under **Assets**. GitHub’s source archives contain the project files.
2. Open the APK to install it. You can browse the catalogue and save ZIPs without Shizuku.
3. To change game files, install [Shizuku](https://shizuku.rikka.app/) and follow its [wireless debugging guide](https://shizuku.rikka.app/guide/setup/#start-via-wireless-debugging). Start Shizuku again after restarting your device.
4. In **Settings**, check the selected edition and grant Shizuku access. **Help** reopens the first-launch guide.

The release signing certificate’s SHA-256 fingerprint is
`AE1C471DEFBBCE5B8EE45389AD191755FE373B9520A4D16909A8CB731BF4E5F0`.
You can compare it with the certificate reported by `apksigner verify --print-certs` for the downloaded APK.

## Use

- In **Heroes**, choose a hero, the starting skin you use in game, and the skin you want to see. Download or import the matching ZIP, then select **Inject**.
- **Favorites** groups frequently used pairings. Inject all uses saved ZIPs. Restore all here affects only applied favorites.
- **Library** shows all saved ZIPs. Restore a skin before switching to another for the same hero to avoid mixed effects. Restore all here covers the selected edition.
- **Restore before updating the game, clearing app data or uninstalling DrakeGFX.** Private restore records are lost if you clear app data or uninstall. If an operation is interrupted, reopen Library and follow the recovery prompt.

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

## License and credits

Copyright © 2026 Pandee. DrakeGFX’s original source code and tools are licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). The software comes without warranty. If you distribute an APK, make the corresponding source for that exact build available under the same license.

DrakeGFX is an independent fan project. It is unaffiliated with Moonton. The [third-party notices](app/src/main/assets/THIRD-PARTY.md) describe the catalogue, artwork and libraries. Skin archives are hosted by their respective uploaders. The app includes links and uploader credits.
