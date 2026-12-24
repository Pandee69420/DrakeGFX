# DrakeGFX development

## v1.1 release · 24 December 2026

Published the [signed APK and checksum](https://github.com/Pandee69420/DrakeGFX/releases/tag/v1.1) from tag `v1.1` to the private repository. Both GitHub asset digests matched the local files. The public distribution review below remains open.

README screenshots in `docs/screenshots/` come from the signed release running on an isolated emulator without MLBB installed. The icon and badges live in `docs/assets/`. When publishing another version, update the version badge, release links, APK filename and checksum links together.

## v1.1 release preparation · 24 December 2026

Both Android variants use version code 2. The signed release is version 1.1 and debug is 1.1-debug. The release includes first-launch Help, the source catalogue, GPL-3.0-only terms for DrakeGFX and separate third-party notices. Keep the bundled `GPL-3.0.txt` identical to the repository's `LICENSE`.

Before publishing, confirm redistribution rights for the bundled artwork and data, including the reviewed additions. The upstream MIT notice explicitly excludes game artwork and wiki data. Public listing metadata does not establish permission to distribute a linked archive. Review linked sources and remove unauthorized entries before distribution. Keep sample ZIPs, credentials, local history backups and generated outputs out of Git.

For a release, run the Gradle checks for both build types and the Python catalogue tests. Verify the signed APK's application ID, version, certificate and upgrade path. Publish the APK and its SHA-256 checksum alongside the matching source at the release tag. Keep the release key private. The [README](README.md) covers installation and building from source. The [changelog](CHANGELOG.md) summarizes changes since v1.0.

## Shorter Help and restored release key · 24 December 2026

The welcome screen and Settings share the revised MLBB introduction, account warning and usage tips. The guide now explains skin mixing separately from the ban warning and removes the skin-count anecdote. The Library and Favorites summary replaces the previous Inject all reminder. Shizuku instructions and app behavior are unchanged.

The owner restored the original signing file from backup. Keytool read the private key entry and its certificate matched the previous release. Gradle signed the updated APK at `app/build/outputs/apk/release/app-release.apk`. Android’s signature verifier confirmed the original fingerprint, and an isolated API 37 emulator accepted the update over `artifacts/DrakeGFX-Help-release.apk` without uninstalling. Checked the revised text on the installed release.

Both variants built and passed lint. All 45 debug JVM, 16 release JVM and 15 offline Android tests passed. No game files were changed.

## First-launch Help · 23 December 2026

Both builds show a scrollable welcome guide after the opening logo. Continue to Heroes or Android Back records dismissal. Closing the app or following a link before dismissal leaves the welcome pending. Settings has a Help button that reopens the guide and returns to Settings. Existing installations see the guide once when first updated to this build.

`HelpState` stores the dismissal in a dedicated `onboarding` preference file. Cloud backups and device transfers exclude only that file so a new installation can show Help even after restoring other preferences. The guide opens the [official Shizuku wireless debugging instructions](https://shizuku.rikka.app/guide/setup/#start-via-wireless-debugging) in the browser and offers a selectable URL when no browser is available.

The guide covers game edition selection, permission, ZIP imports, downloads, Favorites, injection and restoration. It explains the account risk of changing game files by any method, advises finishing matches and closing the game first, and recommends one skin per hero to avoid mixing effects.

Both variants built and passed lint. All 45 debug JVM, 16 release JVM and 15 offline Android tests passed. The signed release was checked on an isolated API 37 emulator for fresh launch, dismissal, cold restart, Help from Settings, rotation, Android Back and a replacement install. The wireless debugging link was checked against the official page and the missing-browser fallback was tested with a simulated browser failure. No game files were changed.

**Signing issue resolved on 24 December.** A packaging attempt failed when Windows and keytool reported the configured `release.p12` as zero bytes. The cause is unknown. The original signed Help build was preserved at `artifacts/DrakeGFX-Help-release.apk`. No new key was substituted.

## Installable release APK · 23 December 2026

Run `gradlew.bat :app:assembleRelease` and install `app/build/outputs/apk/release/app-release.apk`. The previous unsigned APK failed on a fresh API 37 emulator with `INSTALL_PARSE_FAILED_NO_CERTIFICATES`. The release build now uses a dedicated signing certificate. Debug keeps its existing Android debug signature and separate application ID.

The Windows signing folder is `%USERPROFILE%\.android\DrakeGFX`. It contains the PKCS12 keystore `release.p12` (alias `drakegfx`) and `release.password`. The folder and files are restricted to the current user. Keep an encrypted backup of both files outside the repository. Future APK updates require the same signing identity. On another build machine, restore both files under the same user-relative path or provide the folder in PowerShell with `gradlew.bat :app:assembleRelease '-Pdrakegfx.signingDir=C:\private\DrakeGFX'`. Missing credentials block release packaging while debug builds remain available. Never distribute the signing files.

The release certificate SHA-256 fingerprint is `AE1C471DEFBBCE5B8EE45389AD191755FE373B9520A4D16909A8CB731BF4E5F0`. Check it with `apksigner verify --verbose --print-certs`. An older debug-signed installation using the original application ID cannot be upgraded with this certificate. Restore applied skins from the old installation before removing it. Uninstalling deletes its private library and backups.

Verified the Gradle output with Android's signature and alignment tools. The signed APK installed and opened on the fresh emulator. Repackaging with the saved key produced the same APK and a same-version replacement install succeeded. The app opened after a cold restart. The APK contained no sandbox implementation or signing files. Both variants built, all 16 release JVM tests passed and release lint was clean. The missing-key check blocked release packaging and allowed debug. No physical devices or live game files were touched.

## Debug and release destinations · 23 December 2026

| Variant | Launcher name | Application ID | First launch |
| --- | --- | --- | --- |
| Debug | DrakeGFX Debug | `com.example.drakegfx.debug` | Private Sandbox, with installed game editions available in Settings |
| Release | DrakeGFX | `com.example.drakegfx` | Selects the only installed edition, or waits for a choice in Settings |

Release remembers the selected game. If that edition is missing at launch, DrakeGFX leaves the destination unset and never silently switches to the other game. Browsing, favorites, ZIP imports and downloads remain available. Game operations require an installed edition, Shizuku access and confirmation. The available editions remain India and Global.

Only `src/debug` supplies the Sandbox implementation and label. The release source set provides no local destination. Shared storage can read the ZIP library with no game selected, rejects local writes in release and ignores legacy private test records. Game ownership checks, originals and recovery journals still apply per edition. The Shizuku provider authority follows the application ID.

**Switching builds** is safest after restoring applied skins in the app that applied them. The two installations have separate downloads, preferences, Shizuku grants and restore records. Avoid managing the same game from both installations at once. Earlier debug APKs used the release application ID. Android requires a compatible signing key for an in-place upgrade. Uninstalling clears private files including backups.

Build with `gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease`. The installable debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. See the signing instructions above for the release APK.

Verification used `gradlew.bat :app:testDebugUnitTest :app:testReleaseUnitTest :app:lintDebug :app:lintRelease`. Gradle explicitly enables release host tests. All 45 debug and 16 release JVM tests passed, including temporary game directory tests in both variants. Both lint reports were clean. All 14 offline instrumentation tests passed under `com.example.drakegfx.debug.test`. On an isolated API 37 emulator, a disposable copy of the release APK signed with the debug key ran alongside debug. Home, Library and Settings showed no sandbox and both missing editions were disabled. The release DEX contained no sandbox class or text. The temporary emulator and signed test copy were removed. No live game files or Shizuku permissions were used.

## SFile uploaders and coverage · 23 December 2026

The bundled catalogue grew from 2,102 to 3,416 pairings across 130 heroes. It now has 9,973 links, including 8,985 SFile browser pages across 3,405 pairings. Of the 6,923 newly listed SFile URLs, 13 replace older uploads from the same account for the same pairing. The catalogue gained 1,314 previously unsupported pairings and 189 previously unsupported target skins. All five pairings that depended exclusively on SafeFileKu or ScriptMLBB.com have SFile replacements. Removed 57 SafeFileKu and 116 ScriptMLBB.com links. GitHub, ModsFire, MediaFire and user-added links are preserved.

The picker shows the host and uploader above the original listing title. The browser and newly saved ZIP details also credit the uploader. If an existing custom URL becomes a bundled source, the picker shows one credited option. Removing that custom entry reveals the bundled one.

The importer checked 43,119 distinct ZIP listings within the size filter. It keeps at most three SFile options per pairing, one per account, preferring the newest match within an account. It retains the existing collections and prioritizes large public catalogues with substantial download counts. The profiles did not expose a comparable like count. The last two accounts fill gaps only. The earlier Dapur Script entries on SFile belong to mawan.

| SFile uploader | Selected links |
| --- | ---: |
| [Script Skin MLBB](https://sfile.co/user/7147661725370744/files) | 2,113 |
| [mawan](https://sfile.co/user/7955471775754238/files) | 163 |
| [Ronzmlbb](https://sfile.co/user/6959101708516498/files) | 2,619 |
| [Akira Official](https://sfile.co/user/7344261738111681/files) | 2,539 |
| [vemozky](https://sfile.co/user/6820211697273814/files) | 547 |
| [Dany Oktavian](https://sfile.co/user/6797971695661675/files) | 291 |
| [Cosmos Quantum](https://sfile.co/user/6940411706280184/files) | 422 |
| [Kyellmlbb](https://sfile.co/user/8086211784268298/files) | 28 |
| [YT Fanxz](https://sfile.co/user/8265081796416157/files) | 9 |
| [K4IJ1](https://sfile.co/user/7379621740648618/files) | 233 |
| [Crow1](https://sfile.co/user/7306791735554302/files) | 17 |
| [Bhakemon](https://sfile.co/user/7210841729448039/files) | 4 |

Run `python -B tools/sfile.py --fetch` to cache public listing pages under `build/sfile-listings`. Review the totals, lost pairings and `build/sfile-listings/unmatched.txt`. Run `python -B tools/sfile.py --write` to regenerate the bundled JSON from that cache. Bare Collector titles are ambiguous for Sun and Balmond. Four dated Sun file IDs predate [Celestial Rebel](https://www.youtube.com/watch?v=CS2fHNqF7nc) and identify Wicked Flames. Explicit Titans labels use the [official lineup](https://www.youtube.com/watch?v=c_357g_B1G8).

Both debug APKs built. Lint found no issues. All 44 JVM tests, 14 offline Android tests on a temporary emulator and four Python tests (`python -B -m unittest discover -s tools`) passed. Verified that regeneration produces the same catalogue, every SFile URL and title occurs in its credited listing, and the debug APK contains the expected JSON. No matching roster uploads were confirmed for Dori, Lolita, Marcel or Sora. Listing titles cannot establish ZIP contents, availability or game compatibility. No skin ZIPs were downloaded or applied for this refresh.

## Multiple skins per hero and favorite replacement · 23 December 2026

Injection preflight groups applied ZIPs by hero on the selected destination, independent of the starting skin or favorite. Single and bulk injections pause before any writes if a planned skin would overlap an existing hero or another skin in the batch. The warning offers Cancel and Inject anyway. Automatic conflict skipping still protects shared paths and cannot suppress the hero warning. Already applied, duplicate and fully blocked ZIPs add no new skin.

Previews and custom skins share the same favorite action. When replacing an applied favorite, the app restores only its ZIP on the selected destination, using the normal confirmation for game files. Restoration must succeed before the new favorite is saved. The previous ZIP remains in the Library. All pairings sharing that ZIP share its applied status. Removing a favorite alone leaves its applied state unchanged.

Both debug APKs built and lint found no issues. All 44 JVM, 14 offline Android and three Python tests passed. Tests covered cross-pairing and custom skin warnings, target isolation, cancellation and override controls, preservation on restore failure and replacement with a temporary sandbox ZIP. No live game files were changed.

## Catalogue and recent skin releases · 23 December 2026

The offline roster has 134 heroes and 1,105 appearances including defaults. [MLBBDex](https://github.com/achedon12/mlbb/tree/e25f3968dc407fbd98559d10a2e3c698a984ba6d) adds Dori with her default Shepherd of Smiles, portrait and banner, and lists Fredrinn as Tank first. The snapshot has no new alternate skin IDs.

The 12 additions in [skin_releases.json](tools/skin_releases.json) cover Aamon, Aurora, Bane, Dori, Faramis, Kadita, Khufra, Lesley, Lylia, Natan, Valentina and Zilong. Each record links to supporting evidence and the preview image. Use [MLBB Pulse](https://mlbbpulse.ru/en/events) to discover events, then check names and availability against publisher announcements and original-server notes. [MOONTON confirmed both Avatar skins](https://en.moonton.com/news/402.html). Katara remains labelled Announced pending confirmation of availability. The [M7 delay](https://esports.gg/news/mobile-legends-bang-bang/m7-skins-delayed/) overrides the earlier Lapu-Lapu and Grock schedule.

The importer appends reviewed records using persistent DrakeGFX keys prefixed with `event-`. These keys are local to the catalogue. If a future upstream release matches by name, generation stops for reconciliation so favorites and saved pairings keep their keys. Preview files live in the roster folder under `<hero>-<id>.<extension>`. Check artwork permissions before redistribution. No new ZIP sources were added. Four older Natan listings that specify only Elite refer to Chaos Hunter. The SFile importer recognizes those exact file IDs and rejects ambiguous new Elite listings now that Tempus Admiral shares the tier.

The December 21 data sync omitted 19 previously listed skins and their art. The importer merges by hero slug and skin ID, using current records first and retaining older entries for compatibility with saved favorites, Library associations and 88 existing source pairings. The [website gallery](https://github.com/achedon12/mlbb/blob/e25f3968dc407fbd98559d10a2e3c698a984ba6d/src/lib/hero-skins.ts) also counts standalone illustrations that lack a catalogue ID and may depict existing skins under alternate names. These are excluded from pairing choices. Download sources are unchanged.

To reproduce, save the [December 22 archive](https://codeload.github.com/achedon12/mlbb/zip/e25f3968dc407fbd98559d10a2e3c698a984ba6d) as `build/v11/dex.zip` and the [December 14 archive](https://codeload.github.com/achedon12/mlbb/zip/f87524ba1b0af913142fd9f88c5251838326c019) as `build/dex.zip`. Run `python tools/catalogue.py build/v11/dex.zip build/dex.zip` from the project root.

Both debug APKs built. All 42 JVM, 12 offline Android and three Python tests passed. Verification covered opening Seabreeze Whimsy from Dori search, decoding all 1,223 images in the built APK, preserving all prior appearance records and resolving all 2,102 existing source pairings. Lint reported no issues. No live game operations were performed.

## Device ZIPs for catalogue skins · 22 December 2026

Unsaved catalogue pairings offer Import ZIP from device above the source list, including when no links exist. The shared Android document picker and Library import path validate and save the ZIP under the selected pairing. Custom imports still use the hero and archive ID. Injection remains a separate action.

Both debug APKs built and all 42 JVM tests passed. Lint reported only the existing Compose plugin update warning. The updated preview assertion compiled. The Android picker flow still needs a device check.

## Opening screen and Favorites count · 22 December 2026

Fresh launches show the DrakeGFX mark, wordmark and “Skin Manager for MLBB” for at least 900 ms while the roster loads. The roster loads on the IO dispatcher in LibraryModel and survives rotation. The opening screen replaces the home spinner and hides navigation until the roster is ready. Resuming an existing session keeps the current page.

The Favorites header counts the entries displayed in the grid, including favorites without a saved ZIP. The Inject all and Restore all counts remain independent.

Both debug APKs built. All 42 JVM and 11 offline emulator tests passed, including the launch transition and a favorite without a download. Lint reported only the existing Compose plugin update warning.

## Explicit ZIP downloads and cancellation · 22 December 2026

Inject and Inject all use saved ZIPs only. The Favorites count and batch come from the same downloaded pairings. Missing favorites open the source picker, and the preview offers Inject once the ZIP is saved. The automatic download preference and combined action were removed. Injection receives no source links or download callback and checks the Library again before writing.

Direct downloads and browser transfers offer Cancel while connecting and receiving bytes. Each transfer tracks its current HTTPS connection across redirects. A cancellation interrupts the connection on an IO worker and stops the stream before verification. The existing import cleanup removes staged data. Once the stream reaches EOF, verification takes over and cancellation closes. Imports, injection and restore keep running without a cancel action.

The Gradle wrapper built both debug APKs. All 42 JVM tests and 10 offline Android tests passed. Lint reported zero errors and one existing update warning. Tests covered a simulated stalled read, cancellation at the last chunk, cleanup and retry, and an unsaved direct-link favorite on a temporary emulator. Live network cancellation remains unverified. No game files were touched.

## Download and file progress · 22 December 2026

The shared progress dialog shows downloaded and total decimal MB to two decimal places alongside a bar and whole percentage. If the server omits the total, the dialog shows downloaded MB with an indeterminate bar. Direct downloads and browser captures use the same byte counter. Verification has its own stage and percentage.

ProgressUpdate carries the stage, completed work, total, asset path and optional skin label. Injection gives each planned skin equal weight and includes the backup phase for game destinations. The dialog keeps the batch position and skin name visible alongside the current filename and percentage. Restore also shows the filename. Fast file operations can finish between screen updates. Full per-file results remain available in Settings.

The Gradle wrapper built the debug and Android test APKs. All 40 JVM tests and eight offline Android tests passed. Lint reported zero errors and one existing Compose plugin update warning. Tests covered known, unknown and truncated download lengths, batch progress and dialog transitions. A temporary emulator showed filenames and percentages during injection and restore of a synthetic 1,400-file sandbox ZIP. No live network downloads or game changes were performed.

## Lime and graphite actions · 22 December 2026

Inject and Inject all stay lime. Restore and Restore all use graphite (`#3B4049`) with light text (`#F4F6F9`) across Favorites, Library, Custom and previews. Disabled restore controls use a dimmer neutral fill and text. The Material 3 secondary palette stays blue for Applied labels, headers, destination indicators, Settings and restore confirmations.

The user selected graphite from five emulator previews using sandbox fixtures. The final debug and Android test APKs built successfully. All 36 JVM tests passed. Lint reported zero errors and one existing Compose plugin update warning. Seven offline Android tests passed before the graphite adjustment and were not rerun afterward.

## Favorites, Library and conflict preferences · 22 December 2026

Favorites reserves two lines for the starting skin so actions line up. Inject all still counts downloaded favorites, including applied ones. Restore all counts distinct applied ZIPs for the exact favorite pairings on the selected destination, including custom entries. A ZIP shared by multiple pairings has one applied record. Restoring it affects all of its pairings. Library's Restore all continues to cover every applied skin on that destination.

Both storage backends validate the selected IDs before restoring the group in one sandbox snapshot or game journal. Only an explicit full restore uses a null selection. Empty and stale selections cannot expand to a full restore.

Library uses an adaptive grid across the screen. Tap artwork for the same preview and favorite controls as Heroes and Favorites, including file details and deletion. For ZIPs with multiple pairings, choose which one to open. Custom ZIPs use the hero artwork. Assign legacy ZIPs in Heroes → Custom. Live game actions request confirmation separately from conflict review.

Settings → Always skip files with conflicts defaults to on. All injection entry points use the same preflight. The first skin keeps its files and later skins only receive available paths. Fully blocked skins stay unapplied. Settings retains the last operation's details. With the switch off, review covers every overlap, including file/directory conflicts and all three formerly exempt files. Skipping files can change the appearance or sound of a skin.

The Gradle wrapper built the debug and Android test APKs. All 36 JVM tests and seven offline Android tests passed. Lint reported zero errors and one existing Compose plugin update warning. Sandbox checks on phone and tablet layouts verified aligned actions, Library preview and favorite changes, conflict review for previously exempt files, and selective restore. With six favorites among seven applied ZIPs, Favorites restored six and left the other applied. No live game operations or online downloads were tested in this iteration.

## Restore after game updates · 22 December 2026

Restore and Restore all now release the selected skins even when every file has already changed or disappeared. Both the sandbox and game backends restore or remove a file only if it still matches the injected bytes. They leave original, missing and externally changed files alone. Settings shows the per-file results. A successful restore clears the selected destination's applied records and backups, keeping saved ZIPs, pairings, favorites and other destinations intact. Reinjection backs up the current game files.

GameTransactions checks the manifest, verifies the private copies needed for writes and rechecks each asset before journaling. Skipped paths use zero journal entries. Recovery preserves external changes made during an interrupted restore and leaves the skin marked applied until Restore is retried. Read-only checks can recognize a retired resource folder under an accessible assets directory. Backups and writes still require an existing, unambiguous resource folder.

An external change could come from the game or another app. DrakeGFX cannot verify its origin. Access errors, unsafe paths, damaged manifests and corrupt backups needed for restoration still block completion. Close the game before modifying files. Interrupted injection recovery retains its stricter checks.

The Gradle wrapper built the debug APK and all 33 JVM tests passed with no skips, including the local sample archives. Tests in temporary directories cover mixed and fully stale restores, reinjection, isolated targets, missing resource folders, interrupted restore and failure safeguards. Lint reported zero errors and one Kotlin Compose plugin update warning. The user verified Restore and Restore all.

## Launcher icon

The header and standard, round and monochrome launcher icons share the DrakeGFX vector mark. The debug APK built successfully and the lime mark on the dark background was verified in the emulator app drawer.

## Shared skin files · Historical behavior superseded by conflict preferences

When two skins include the same file at `Art/android/h/heroshow_ip03_add.unity3d`, `AstcInPack/UI/android/Atlas_Hero_Head.unity3d` or `UI/android/Atlas_Hero_Head.unity3d`, the first applied skin keeps ownership. Later skins skip these exact paths without prompting. Matching ignores case. All other overlaps require review, including file/directory collisions. Details retain the skipped paths. Restoring the original owner restores its backup without transferring ownership to another skin.

## Everyday use

Routine successes use brief confirmations. Slow actions show progress, and errors, skipped skins, conflicts and recovery still get explicit attention. Settings offers file details for the last non-delete action until another operation runs. Library uses catalogue artwork and names with optional technical details. The sandbox backup fixture is no longer accessible from the app. Automatic backups, recovery and restore are unchanged.

Verified custom import and deletion on emulator-5554 with the temporary fixture. Confirming deletion returned directly to the hero page with a short “Download deleted” message.

## Settings

Settings owns the destination selector and Shizuku status, permission and refresh controls. Library retains the active destination, summary, package controls, reports and recovery. Favorites, Custom and skin previews show the current destination without a second selector.

AppSettings persists two preferences using SharedPreferences. Source counts on skin cards and automatic downloads during Inject all are enabled by default. With automatic downloads off, Inject all includes saved favorites only. Individual downloads remain available.

The debug build, unit tests, lint and offline emulator tests passed. Verified the Settings layout in portrait and landscape and checked Library on emulator-5554. The emulator has no Shizuku installation, so live permission requests were not exercised.

## Default and Basic skins

Default to skin starts with the hero’s original appearance. Skin to skin includes Basic skins, displayed from the roster’s Common tier. The distinction follows the starting skin into previews, Favorites and new download labels. Skin IDs, saved ZIPs and favorites are unchanged.

## Script Skin MLBB on SFile

The [public listing](https://sfile.co/user/714766/files) contained 5,448 entries across 218 pages, including 5,374 ZIPs. The importer added 1,996 browser links covering 120 heroes and 1,067 previously unsupported pairings. It selects the first matching upload in listing order for each pairing, ignores ambiguous tiers and keeps existing sources. Filename matches do not verify the contents.

On emulator-5554, Aamon showed Default for Duke of Shards and Basic for Night’s Edge. The 27.23 MB SFile ZIP for Default to Vessel of Deceit downloaded, validated and linked successfully. The test copy was removed without applying it. SFile showed unrelated advertising, so DrakeGFX restricts SFile browser requests to sfile.co, sfile.mobi and their subdomains. Long-press the file link after the countdown if tapping opens a popup. No game compatibility test was performed.

## Hero-linked downloads and injection · 16 December 2026

The Inject all count includes downloaded favorites even when already applied. Missing direct downloads still run automatically. Favorites omits the routine game reminder while retaining access and recovery warnings. A regression test covers seven favorites with two applied downloads and an unrelated ZIP.

Favorites and the skin download sheet support Inject and Restore for the selected destination. Heroes → Custom accepts a local ZIP without asking for a starting or target skin. Each custom entry uses the hero and ZIP digest. Deleting it clears its custom favorite. Catalogue favorites persist across deletion. Library retains package diagnostics, recovery and restore controls. Unassigned legacy packages can be restored or assigned from a hero’s Custom section before applying again.

PackageLibrary persists association keys beside each private ZIP. It checks uniqueness during import and when reusing an existing digest. A pairing can have many sources and one saved ZIP. Delete that ZIP to switch sources. Identical bytes can serve several entries. Migration uses known checksums or legacy download records and leaves unmatched files for manual assignment.

Inject all checks favorites in display order, reuses local packages and tries configured direct downloads for missing ones. Browser-only downloads need user interaction first. Injection checks paths against active modifications and earlier entries, asks once before skipping partial conflicts and reports full conflicts, unavailable downloads and already applied entries. Each skin has its own transaction. A write failure stops the batch and earlier successes remain separately restorable.

DownloadBrowser captures WebView download events, asks the user to confirm the matching ZIP and passes the HTTPS request to the existing bounded downloader and archive checks. Browser session headers are dropped across origin changes. POST-only flows, blob URLs, one-use links and sites requiring external apps may fail. ZIP validation cannot establish that a creator’s files match the advertised skin.

Debug APK, Android test APK, unit tests and lint built successfully. All 23 JVM tests passed on the final build, including the Favorites regression and the two optional archive tests. Seven emulator tests passed with the liveBrowser instrumentation argument set to true, including a hosted ZIP capture, checksum and pairing check in temporary storage. Manually verified Martis custom import, sandbox injection and restore. No live game changes or tablet testing in this iteration.


## Multiple sources and Favorites · 16 December 2026

Heroes, Favorites and Library are separate tabs. Each favorite records one starting skin and one target per hero. Choosing another pairing for the same hero replaces the old choice. Favorites work without a ZIP and persist independently of deleting, applying or restoring a package. SharedPreferences stores one value per hero. Bulk application and presets remain future work.

The bundled `app/src/main/assets/sources.json` snapshot has 1,240 options for 1,035 pairings across 87 heroes. Of these, 172 pairings start from default and 863 start from alternate skins. 165 have alternatives. There are 1,146 distinct URLs because some creator articles list several starting skins. Matches use public release filenames, post titles and replacement labels. Ambiguous matches were omitted where identified. Labels, asset contents, game versions and link availability can still differ.

- 270 public ZIP downloads across 18 heroes use [mawangtx GitHub releases](https://github.com/mawangtx?tab=repositories) and published SHA-256 digests. Downloads run on user request, check the digest before publication, then use the existing bounded ZIP validator and persistent library. Files are never automatically applied. Interrupted downloads need a retry.
- 854 browser links were indexed from [Dapur Script](https://dapurscript.com/) and 116 options link to [Script MLBB](https://www.scriptmlbb.com/) articles. Browser pages keep the hosts' download workflows. Use the indicated replacement on article pages. A browser download is separate from the app and can be brought into Library with Import ZIP. No external files are hosted by DrakeGFX. Confirm permissions before redistributing content.
- To add sources in the app, choose the exact pairing, tap Add source, enter a name and a public HTTPS URL, and select Direct ZIP only for a URL that serves archive bytes. Custom links are device-local and removable. Their checksums are computed locally, without independent publisher verification. For bundled sources, use a JSON array under each key of the form `heroSlug:startingId:targetId` (e.g. `dyrroth:851:853`). Each entry has `name`, `url` and for direct downloads a lowercase `sha256`. Do not commit secrets or signed temporary links. Changing bundled links requires rebuilding.

Validation included the actual Dyrroth default to Orochi Chris GitHub download on the emulator. The published checksum matched, the app verified 57 resources, and both the favorite and saved status survived restart. The game was untouched. Only this download was exercised end to end.

## Hero catalogue UI · 16 December 2026

Heroes is the new start page. Role filters include Fighters and match secondary roles. Hero profiles summarize specialties, damage, attack style, lanes and region. Default to skin uses the default appearance. Skin to skin lets the user select another starting appearance and preview a different target. Packages keeps existing management and testing controls separate. No download links have been supplied. Download stays disabled. Future authorized links should be keyed by hero slug, source appearance ID and target appearance ID.

The initial offline snapshot included 133 heroes and 1,092 appearances including defaults. Source data and images came from [MLBBDex](https://github.com/achedon12/mlbb/tree/f87524ba1b0af913142fd9f88c5251838326c019). See the December 23 refresh above for current regeneration instructions. The importer maps defaults by ID, uses portraits and fills twelve missing previews from corresponding illustrations. Hero descriptions are generated from factual attributes. The community snapshot may differ from specific game builds.

Data adapted from [Mobile Legends Wiki](https://mobilelegends.fandom.com) under CC BY-SA via MLBBDex. Upstream notices are bundled with the assets. Moonton retains artwork rights. Check redistribution permissions before public release.

Debug build and 16 JVM tests passed. Three Android tests passed on the existing emulator including checks for all image headers. Verified search, details and skin previews in portrait and landscape. Lint found two dependency notices and no errors. The physical tablet was left unchanged.

## Selective conflict handling · 16 December 2026

The user confirmed the revised Dyrroth restoration on the tablet. Conflict review now supersedes the original blanket rejection. Sandbox and game operations show a warning before publishing changes. Users can cancel or skip the listed conflicts. An entirely conflicting archive remains blocked. Only accepted paths are backed up and managed. Skipped files remain with their first owner and are never automatically reassigned. Restore and reapply the partial skin to include newly available paths.

The debug build, lint and all 16 JVM tests passed. The Selena-first sample test applied 64 Dyrroth assets and skipped three. Temporary game trees verified both restore orders. The in-place tablet update succeeded and all three saved ZIPs remained present. No India records were active after installation. Live visual results for partial skins remain unverified.

## Restore fix · 16 December 2026

The user confirmed live India apply and restoration and later reported a blocked Dyrroth restore after testing multiple packages. A read-only comparison found 63 paths matching the skin and four already matching their pre-apply originals, including `Audio/android/sfx_1851.2021.bnk`. The manifest and private file copies verified successfully. The cause of the four reversions is unknown.

Restore now accepts original hashes, rechecks and skips those paths, and records a zero in the write journal so recovery cannot reapply them. Unknown hashes still block modification. Existing journal entries with value one remain compatible. Debug build, lint and 15 JVM tests passed, including interrupted restoration with an already-original path. The revised restore still needs live testing.

The three Dyrroth/Selena collisions below have distinct payloads in each ZIP. Keep blocking those simultaneous replacements. The reported background effect has not been isolated to a specific asset.

## Current build · Edition selection and resource routing

The original test build supported a private sandbox and two installed-game destinations. Sandbox remains the debug default. See the variant notes above for release behavior. The picker saves the user's explicit choice across restarts and disables absent editions. Package visibility and version names refresh on resume and on demand. No package name in an archive can change the selected destination.

| Target | Primary user directory confirmed by project owner |
| --- | --- |
| India | `/storage/emulated/0/Android/data/com.mobiin.gp/files/dragon2017/assets` |
| Global | `/storage/emulated/0/Android/data/com.mobile.legends/files/dragon2017/assets` |

### ZIP routing

The scanner accepts direct resource folders, Android/data trees, dragon2017, assets and mixed creator wrappers, including ZIPs without explicit directory entries. It matches resource folder names case-insensitively, strips wrappers, preserves the path below the resource root and keeps AstcInPack/UI distinct from top-level UI. Files outside resource trees are ignored. Unsafe paths, colliding outputs and unsupported files within the selected trees fail validation. Only the observed .bnk and .unity3d types are accepted. The same valid ZIP can be used for both targets. This does not prove every skin is compatible with every game release.

### Game operations

- `ResourceService` is a non-daemon Shizuku UserService with a small AIDL interface. It accepts only two fixed package IDs, validates every relative resource path again and requires existing accessible assets and unambiguous resource directories. It uses their on-disk root casing. It never falls back to a different game or to the parent dragon2017 directory. Android access restrictions can still block operations.
- Before changes, close the game, check the displayed path and confirm authorization. DrakeGFX cannot determine whether the game permits a package or whether the game is closed. The elevated service transfers file contents using descriptors. Every replacement uses a verified temporary file in the destination directory followed by an atomic rename. Removal requires matching the recorded hash.
- `GameTransactions` preflights overlaps and stages originals and skin bytes privately under `noBackupFilesDir/drake/installations/<package>`. Committed records support individual and full restore. A package used by another target cannot be removed. The displayed ZIP total excludes staging and backup bytes. Restore before clearing app storage, uninstalling DrakeGFX or updating either game.
- Multi-file changes use a rollback journal. A failed operation attempts immediate rollback. A process crash or missing Shizuku connection can leave interim files visible until recovery. Reconnect Shizuku, select that edition and use **Recover** before reopening the game. Recovery avoids overwriting unknown content. A file changed externally can require manual investigation. No guarantees are made for power loss, concurrent game updates or orphaned temporary files.

### Verification and remaining limits

The debug Gradle build passed with 14 JVM tests, 2 API 37 instrumentation tests and zero lint errors. Two dependency update notices remain. The three valid supplied archives passed game-backend tests in temporary India and Global trees, including conflict rejection, individual and full restore. Other tests simulate lost service replies, changed files and failed rollback. The Compose picker test supplies simulated installation states. The emulator showed Sandbox selected and both missing games disabled.

No connected device had Shizuku and a real game installed. Live package discovery, permission callbacks, filesystem access, descriptor transfer, game compatibility and recovery through a real service disconnect still need on-device verification. No actual game files were modified during development. Retest with the following Gradle tasks on a dedicated test emulator.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest
```

## Milestone 1 · Historical sandbox baseline · 15 December 2026

The Android Studio starter used one app module, Kotlin, Compose, Material 3, AGP 9.5.3, Gradle 9.6.0, minimum SDK 30 and target/compile SDK 37. The application ID remains `com.example.drakegfx`. Git was initialized in the existing project. The local ZIPs in `sample_skins/` are ignored and are never bundled with the app.

The [Indian Play listing](https://play.google.com/store/apps/details?gl=IN&id=com.mobiin.gp) identifies Moba Legends as `com.mobiin.gp`. The UI checks package visibility and shows an installed version when available. Neither the listing nor the samples establishes a valid Indian resource destination. The requested `mobiin` mapping, compatible game versions and authorization for changes are unverified. No game files are read or written.

## Archive inspection

| Local ZIP | Files | Layout | Integrity |
| --- | ---: | --- | --- |
| Basic - Alpha Legend NEW UPDATE | 122 | One wrapper, global prefix | Rejected. Five entries failed to read, including a CRC mismatch and invalid local headers |
| Dyrroth Kof Orochi Chris | 67 | Direct asset roots | Passed, including one empty file |
| Martis Epic Wild Renegade - Default | 54 | Two wrappers, global prefix, lowercase roots | Passed, including three empty files |
| Selena Aspirant - Default | 206 | One wrapper, global prefix | Passed |

The global prefix is `com.mobile.legends/files/dragon2017/assets/`. Only paths below it are used in the test tree. Direct roots are also accepted. Names retain their original case. The four observed roots are Art, Audio, AstcInPack and UI. Payloads use .unity3d and .bnk. Integrity checks do not establish provenance or confirm cosmetic content. Empty files remain confined to the test environment.

Dyrroth and Selena collide on three paths after case folding. The app rejects the entire second application even when an overlapping file might have identical bytes.

- `art/android/h/heroshow_ip03_add.unity3d`
- `astcinpack/ui/android/atlas_hero_head.unity3d`
- `ui/android/atlas_hero_head.unity3d`

## Architecture

- `MainActivity` and `LibraryScreen` use a dark responsive Compose layout, a system document picker, progress, operation reports and independent Shizuku controls. `LibraryModel` retains UI state across rotations, serializes storage operations and runs them on the IO dispatcher. The latest report is held in memory.
- `ShizukuConnection` follows the [Shizuku API guide](https://github.com/RikkaApps/Shizuku-API) with API/provider 13.1.5, package visibility, binder callbacks, permission checks, user-initiated requests, denial handling and refresh on resume. No elevated service or broad storage access is needed for this milestone.
- `PackageLibrary` copies selected documents to private persistent `noBackupFilesDir/drake`. A verified archive and display metadata are published together under `packages/<sha256>/`. The display name never selects a filesystem path. Identical imports reuse the stored copy. The app checks the archive digest before use. Active ZIPs must be restored before deletion. Usage counts saved ZIP bytes only. Clearing app data or uninstalling removes this storage.
- `SkinArchive` checks path segments, layout, file types, case-insensitive duplicate paths, file/directory conflicts, compression, actual expanded sizes and CRC. Only regular files are written. Current limits are 192 MiB per ZIP, 2,048 entries, 64 MiB per file and 384 MiB total expanded data. These local safeguards may reject other formats.
- `Sandbox` stores test files in `test/current/assets` and per-package manifests with original copies in `test/current/records`. Each operation copies the current snapshot to `next`, edits that copy and publishes via same-filesystem atomic directory renames. Startup recovers `previous` if publication was interrupted and discards unfinished staging. Restore verifies recorded hashes, removes only files created by that package and preserves unrelated files. Empty directories can remain. The optional test original deliberately survives restoration.
- This design requires space for a second test tree during edits. It targets single-process private storage and process interruption. Power-loss durability and atomic updates across external storage providers have not been established. Do not reuse the snapshot swap against a live game tree.

## Verification

Run from the project root with the Android Studio JDK and configured SDK.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The debug build passed. All eight JVM tests passed, including seven storage tests and the starter test. The local sample test ran with all four archives present and skips when fixtures are missing. It expects the supplied Alpha copy to fail. Revisit that expectation if the sample is replaced. Other tests cover malformed paths, tampering, backup corruption, duplicate imports, conflicts, changed targets, interrupted edits, recovery, deletion and individual/full restoration. Lint reported zero errors and two dependency update notices for Kotlin Compose and the Compose BOM. The debug APK is in `app/build/outputs/apk/debug/app-debug.apk`.

A temporary read-only API 37 emulator verified the missing-Shizuku state, document picker, import, test apply, per-file reports, cold restart, individual restore, restore all and phone portrait, landscape and simulated tablet layouts. Dyrroth and Martis together restored 121 paths, leaving exactly the two test originals. The emulator was closed after testing.

### Manual checks

1. Copy a valid local sample to the device and choose **Import ZIP**. Import it again to confirm the saved count stays unchanged.
2. Choose **Set up backup test**, confirm, then **Test apply**. Open the report and verify the first path was backed up and replaced.
3. Restart, then use **Restore**. Check the report for the restored original and removed new files. Apply Dyrroth and try Selena to check conflict handling. Add Martis and use **Restore all**.
4. Try the supplied Alpha archive. Expect an import failure with no new package. Delete an inactive ZIP to remove only its private copy.
5. On a device with Shizuku installed, test stopped, running, denial, grant, disconnect and reconnect. Verify the Indian package version separately. These live checks remain outstanding.

## Next milestones

Verify live Shizuku access and the selected edition on a permitted test installation. No download source is configured. Plan a data-driven hero catalogue with previews, search and filters, Room for favorites and saved presets, conflict-aware bulk apply, downloads from an authorized source, and expanded Home, Heroes, Favorites, Downloads and Settings screens. Wait for user confirmation after testing before committing.
