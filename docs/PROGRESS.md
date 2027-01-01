# Progress

**Current phase:** none; 1.6.0 is published (the latest release). 1.7.0, the first with a Windows version, is being prepared as a draft.
**Last updated:** 2027-01-01
**Branch:** `master` (since 2026-11-30; earlier phases were on `claude/wizardly-wozniak-5zrlnc`, fast-forwarded into `master`). Claude sessions open pull requests into `master`.
**Where work runs:** Claude Code session on Joshua's PC, `E:\Local\Documents\universal-pokemon-randomizer-zx-APK`

## Phase 0 — finished on Joshua's PC (2026-11-25)
- Branch `claude/wizardly-wozniak-5zrlnc`, up to date with `origin` after `git fetch` (head `8f0f362` before this commit).
- ROMs in `testroms\` (directly in the folder, not in `testroms\nds\`). `git status --porcelain --ignored testroms` shows `!! testroms/`; `git ls-files testroms` is empty. Files:
  - `Pokemon - Diamond Version (USA) (Rev 5).nds` (64 MB, Gen 4)
  - `Pokemon - Platinum Version (USA) (Rev 1).nds` (128 MB, Gen 4)
  - `Pokemon - HeartGold Version (USA).nds` (128 MB, Gen 4)
  - `Pokemon - Black Version (USA, Europe) (NDSi Enhanced).nds` (256 MB, Gen 5)
  - `Pokemon - Black Version 2 (USA, Europe) (NDSi Enhanced) Randomizer.nds` (275 MB, Gen 5). **Already randomized** (Joshua confirmed 2026-11-25), so it is not a valid baseline input. Phase 1 skips it and lists Black 2 as NOT VERIFIED until Joshua supplies a clean dump. Gen 5 is covered by Black.
- Phone: Samsung Galaxy Z Fold8 Ultra, **12 GB RAM, Android 17**.
- Engine compile check on this PC (Git Bash, Temurin `javac 21.0.7`, `-encoding UTF-8`): 105 files, exactly 2 errors, both in `Utils.java` (lines 41 and 119, `newgui`). Matches the cloud result.

### Toolchain on this PC (checked 2026-11-25)
| Item | Found | Status |
|---|---|---|
| git | 2.45.2.windows.1 | OK |
| Java on PATH | Temurin 21.0.7 (`C:\Program Files\Eclipse Adoptium\jdk-21.0.7.6-hotspot`) | OK for Phase 1 |
| Android Studio | `C:\Program Files\Android\Android Studio1` (build 253.31033.145, bundled JBR 21.0.10) | OK. `C:\Program Files\Android\Android Studio` is a broken leftover (no `product-info.json`, its JBR does not start) |
| `JAVA_HOME`, `ANDROID_HOME` | not set | Phase 2 writes `sdk.dir` in `local.properties` instead |
| Android SDK | `C:\Users\joshu\AppData\Local\Android\Sdk` | platforms 34, 35; build-tools 34.0.0, 35.0.0, 35.0.1, 36.0.0 |
| API 37 platform, build-tools 37.0.0 | **missing** | Needed before Phase 2/3, not Phase 1 |
| SDK command-line tools | **missing** | Optional, lets Claude install SDK packages from the shell |
| adb | SDK `platform-tools` 35.0.2; the `adb` on PATH is scrcpy's 36.0.0 | Two versions can fight over the adb server; update platform-tools |
| Emulator | 36.4.10, AVD `Pixel_9a`; system images up to API 36 | API 37 and API 26 images needed later (Phase 3/7.2) |

## Phase 0 — cloud session results

## Releases page - status (2026-12-01)
Joshua asked for a download and "what changed" page on GitHub. Ready: `CHANGELOG.md`, README install section, `tools/release/` (build from a commit, sign, check, draft release). Every new version needs a `CHANGELOG.md` section.
Checked with a throwaway key: 0.2.0, 0.3.0, 0.3.1 and 0.4.0 build as release APKs and start on the emulator, each installed over the previous one; a file in the app's storage survives the update.
The signing key exists (Joshua, 2026-12-01). Joshua wants 1.0.0 as the main download. Publishing waits for an OK in words.

## Windows version — status (2026-12-27)
Joshua asked for a Windows version of the app that shares its code with Android, with smaller buttons and sections from left to right. A zip to try first, an installer later. Nothing is released until Joshua says so.
- `shared/` holds every screen and all logic, moved from `app/` with their history. `Platform` is what they need from the system; `AndroidPlatform` and `DesktopPlatform` implement it.
- `desktop/`: Compose Desktop window. App data in `%LOCALAPPDATA%\UPRZX`, folders in Documents\UPRZX, Windows file dialogs (FileKit), "Show in folder" instead of Share, Esc = Back, one copy at a time, a question before closing during a job.
- `RomPatcher` lets go of memory-mapped files itself, because Windows does not delete a file that is still mapped.
- No file in `src/` changed.
- Checked in the cloud (Linux): core, desktop and Android unit tests; all Android builds; the packaged app opens. GitHub Actions also builds, tests and starts it on Windows.
- Checked on Joshua's PC (2027-01-01): `FlowTest` on all 28 ROMs with none, typical and max, 112 of 112 identical to the baseline (c86554c); the packaged app opens and stays open, about 230 MB of memory.
- Checked on the emulator (Android 16, 396e0ff): default folders, other folders, options, saved settings, patches, randomizing, sharing, turning the screen, and updating from a debug build of 1.6.0 with everything kept. It found that a picked UPRZX folder was not recognised after the move to `shared/`; fixed in 396e0ff.
- Clicked through the Windows app on Joshua's PC (396e0ff): setting up and changing folders, the Windows dialogs, Red, Emerald, Platinum and X, options, saved settings, patches, saving, "Show in folder", preset files, Esc, window sizes, a second copy, closing during a job, LayeredFS folder. Fixed afterwards: the name box is ready to type in and Enter confirms it; "Show in folder" also after saving a LayeredFS folder.
- Merged in PR 7 (2027-01-01), not released.
- Checked on Joshua's phone (Android 17, cover screen, side-by-side build of 9c5574c): folders, Emerald (identical to the baseline), Platinum, X as full game and as LayeredFS folder, an imitation game update, options, saved settings, a patch, the notification, sharing, the "Play in Pokemulator" button (not pressed).
- Installer (`:desktop:packageMsi`) on Joshua's PC: installs per user without admin rights into `%LOCALAPPDATA%\UPR ZX` (app data is in `%LOCALAPPDATA%\UPRZX`), opens, and uninstalls cleanly. Its Start menu folder was called "Unknown"; fixed with `menuGroup` and checked. Not signed.
- NOT VERIFIED: a real 3DS game update, a full-size 3DS save, LayeredFS ZIP, batch and custom names on Windows; the inner screen of the phone.

## 1.6.0 Play in Pokemulator - status (2026-12-29)
Joshua asked to open a randomized game straight in the emulator, Pokemulator.
- `Controller.playGame` opens the saved file itself with `ACTION_VIEW`, sent only to Pokemulator with read access to that one file. No new permission: `<queries>` in the manifest only lets the app see whether Pokemulator is installed, which decides if the button shows.
- Needs the Pokemulator version that accepts games from other apps. An older one gives a message to update it.
- Tested on the emulator (Android 11) with imitation GBA and DS games put in place of a saved result: opened in Pokemulator, button hidden without it, message with an old version. Unit tests pass. No file in `src/` changed.
- NOT VERIFIED: a real randomized game, a phone, large DS games. Joshua can check by randomizing a game with both new versions installed and tapping "Play in Pokemulator".

## 1.5.0 patches folder — status (2026-12-26)
Joshua: choosing a folder makes an empty folder for each game, and the folders inside those are patch groups, made in the app or in a file explorer.
- `PatchLibrary` is the interface the screens use. `PatchStore` (in the app, as before) and `FolderPatches` (the patches folder) implement it. The folder is the only list: the app keeps just the drag order (`files/patch-order/`).
- "Each game" = the games in the ROMs folder, one folder per version (`FolderPatches.folderName`, e.g. "Pokemon Platinum (USA, revision 1)"), since patches fit one version. Other games get theirs when opened. Folders for new games are made after each scan of the ROMs folder.
- `FolderPatches.moveIn` moves 1.4.0 patches into the folder and deletes each from the app only after reading its copy back. Tried again whenever a game is opened if it failed.
- The list is read again when the app comes back to the front and when the Patches page opens. A patch removed in a file explorer loses its tick, so the game is patched again without it.
- Deleting a group moves every file in it to the game's folder, then deletes the folder. The ROMs folder is refused as patches folder.
- `FolderPatchesTest` uses a plain PC folder; `SafNode` is the Android side. No file in `src/` changed.
- Ticks follow the file (`PatchLibrary.follow`), not the name, since two groups may hold files of the same name.
- Default folders (Joshua, 2026-12-27): Documents/UPRZX with Roms, Output and Patches. `homeHint` makes UPRZX without any permission (Android 11+) and opens Android's folder picker in it, so the user only confirms; `useDefaults` makes the rest. No "All files access". A chosen folder can now be a folder inside a granted tree (`Saf.folderDocument`, `Saf.grant`). Folders chosen before are kept.
- Default folders tested on the emulator (Android 16, build from a4f7bcd): first start in 2 taps after the button, cancel, copying games in, patching, saving, sharing, restart, changing folders and back, update from 1.4.0, UPRZX deleted. NOT VERIFIED: Android 10 and older.
- Joshua tried it on the phone on 2026-12-27 (release build from 3b116fc) and it works; Joshua said to publish. During one emulator test a saved game was missing from a folder listing made straight afterwards; not seen again, cause unknown.
- Tested on the emulator (side-by-side build from 24a0d1c): choosing the folder, moving in, changes from outside and in the app, patching and randomizing, folder missing and back, ROMs folder unchanged. Unit tests: 59 passed, 1 skipped, 0 failed. NOT VERIFIED: Joshua's phone, folders on an SD card or in cloud storage.

## 1.4.0 menu styles — status (2026-12-24)
Joshua asked for an app that looks like the Pokemon games' own menus, and chose "match the game" from mockups: all three styles, switching with the open game, or one fixed in App settings.
- `MenuStyle.kt`: the three styles (Game Boy = gen 1-2, Game Boy Advance = gen 3, DS and 3DS = gen 4-7 and no game open) and every colour, computed from the existing themes. `MenuStyleTest` checks all text in 3 styles x 29 themes x light/dark. This replaces the old `Palette` class; `Shades` keeps the colour arithmetic.
- `MenuKit.kt`: draws bars, frames, buttons, ticks and tabs. Its `Button`, `Checkbox`, `AlertDialog` and so on have the names of the Material ones, so the screens use them without changes.
- Everything is drawn for this app. Fonts are free (OFL, Latin letters only, renamed), in `res/font`, credited in `third-party.txt`.
- "Back to my games" returns to the same place in the list (Joshua, 25 Dec): the list and an open game have separate scroll states in `Home`. If the list's size changed meanwhile (turned, unfolded, other files), it goes to the heading of that game's generation.
- No file in `src/` changed.

## 1.4.0 patching as part of randomizing — status (2026-12-26)
Joshua: too many steps; selecting patches should be enough and the app should know what can be randomized.
- `UiState.ticked` holds the ticks; `Home` calls `setPatches` when the Patches page is left with other ticks than the open game has. A failed try puts the ticks back to what the game has, so it is not repeated. The game stays on screen while it is patched again.
- `PatchedNote` on the game's page: every option, a recognised hack's parts, or cannot be randomized (with "Save without randomizing").
- `HackTransplant.recognise` replaces `forCode`: game code, the SHA-256 of the hack's title screen (`demo/title/titledemo.narc`) and the same number of entries in every part. Checked on Renegade Platinum 1.3.0 made from the 4997 ROM: that file is the same with the classic, shiny rate and speed-up add-ons, and different in plain Platinum. The hack's readme says the 3541 patch gives the same ROM (NOT VERIFIED here).
- Phone test 2026-12-26 on the unfolded inner screen (test build from 73e8fde): menus, layout, Renegade patching, drag, rotation and randomizing passed. Joshua played the randomized Renegade Platinum game on 2026-12-26 and it works. NOT VERIFIED: folding while the app is open.

## 1.3.0 patch groups — status (2026-12-08)
Joshua asked for patch groups (e.g. Renegade Platinum's patches, other Platinum hacks), picking and ordering patches before applying, and, for a transfer hack, only the options that carry over.
- Patches are per game (Joshua, like saved settings): `PatchStore.forGame(root, game)`, game = the unpatched ROM identified by `RomCatalog`; `migrate` moves 1.2.0 top-level patches to their `.game` or a group-mate's; patches with no known game stay at the top level and the Patches page asks ("They are for <game>").
- `PatchStore`: a `<name>.group` sidecar per patch, `groups.txt` for empty groups, `order.txt` for the order within groups (`reorder`, Joshua asked to sort patches); create/rename/delete group (patches kept), `setGroup`. `PatchStoreTest` covers it.
- `PatchesScreen.kt`: "Patches to apply" list (tick boxes, Up/Down/Remove, Apply, Undo changes), folding group sections with a Group menu (add all, rename, delete), multi-file import into a chosen or new group, "Move to a group".
- `HackTransplant.Profile.optionHeadings` + `OptionModel.snapshot(only)`: the options pages of a Renegade game show General, base stats, types, abilities, evolutions, starters, trades, move data, movesets and wild Pokemon only. `OptionModelTest.aHackShowsOnlyTheOptionsItsMethodCarriesOver` passed in the cloud. No file in `src/` changed.
- Tested on the phone (test build from 328976d): groups, drag to reorder (handle and hold), ordered Patches to apply, per-game patches, older-patches card; 46/46 app unit tests.

## 1.2.0 ROM patches — status (2026-12-08)
Joshua's design choice: a patch library kept in the app (import, rename, delete, export, share), patches applied to the open game in order (stacking, for hacks with add-on patches), and "Save the patched game" without randomizing.
- `:core` `uprzx.core.patch`: IPS (+ Lunar truncation), UPS, BPS, xdelta/VCDIFF incl. xdelta3's default LZMA secondary compression (one .xz stream per section kind, continued across windows; dependency `org.tukaani:xz`, 0BSD). DJW/FGK refused with a message. ROM and output are memory-mapped (2 GB limit). `RomPatcherTest`: 9 tests on made-up data from other people's encoders (`tools/patch-fixtures/make.py`), passed in the cloud. 128 MB xdelta: 0.3 s on the PC JVM.
- App: `PatchStore`, `PatchesScreen.kt`, Controller `setPatches`/`importPatch`/`savePatched`; patched copy made between copying the ROM and loading it. Options are kept when patches change.
- Renegade Platinum (2026-12-08): the engine cannot load it (NARC bounds error in `Gen4RomHandler.loadedROM`). `uprzx.core.HackTransplant` does the hack's guide method: randomize the clean Platinum, copy the guide's 7 parts (only those the randomizer changed) into the patched game with `NDSRom`. PC proof played in Joshua's emulator. Patching tested on the phone by Joshua.
- NOT VERIFIED: the in-app Renegade randomize flow on the phone; IPS/UPS/BPS with real hacks.

## 1.1.0 — status (2026-12-02)
ROMs folder (read-only persisted permission) and a games list on the main screen: tap to open, a greyed "0" or the number of saved settings with a drop-down to open the game with one of them (Joshua's design). `RomCatalog` names games from their first bytes with the engine's own tables and header checks; `GameLibrary` lists the folder (3 levels) and remembers names until a file changes. No engine change.

Shown names (`GameNames`, Joshua): "Pokemon Emerald" with "USA" as details; `GameNamesTest` covers every name in the engine tables.

Results: `RomCatalogTest` names all 28 of Joshua's ROMs exactly as the engine does (baseline.tsv romName and generation); random data and a bad CIA header are not games. Emulator: welcome page, list with a subfolder and an unrecognised file, open, save settings, count goes to 1, open with saved settings from the drop-down, randomize, back to the list, refresh, change and forget the folder, unrecognised file gives the engine's message, output folder and ROMs folder the same and then different (the read permission is kept).

Joshua used it on their phone (build from aba8120). NOT VERIFIED: folders on SD cards or cloud storage; very large folders.

Published 2026-12-02 as the latest release (tag v1.1.0, commit aba8120, versionCode 13), with Joshua's OK. APK SHA-256 6541b33f07f23f19151a9f6d2d2475979ebc698b8ce7cf7679cd4861b7b559d9, the same file as on the phone; GitHub Actions passed on aba8120.

## Phase 9 — status (2026-12-01)
Version 1.0.0 (versionCode 12; a first build with versionCode 11 from 27e6f73 is the one the results below are about. After it, Settings, Options and Seed became tabs shown once a game is open, the option categories drop-downs (tried as tabs first), the log file became optional (App settings, on by default) and the output folder moved: asked for at the first start, changed in App settings, checked by hand on the emulator with skip, cancel, restart, change and a deleted folder). No file in `src/` changed. R8 stays off.

Done: the whole GPL and other people's licences inside the app (About), README with what is needed, changelog, GitHub Actions build (`.github/workflows/build.yml`), release script marks 1.0.0 and later as the latest release. Signed APK SHA-256 86719b8f..., certificate f5483ccf... (`tools/release/certificate-sha256.txt`).

Results:
- GitHub Actions on Linux: `:core:test`, `:app:testDebugUnitTest`, debug and release builds pass; no INTERNET permission; `check-android-api.py` against android-26 passes.
- Release build (not debuggable, throwaway key) on the emulator: `AppFlowDeviceTest` OK, 6 tests (Red, Crystal, Emerald, HeartGold: 50 saved files identical, presets 12, option model 48); About and licence pages, choose, randomize and save by hand.
- The randomizer code and data in the release APK are the same as in the local build (per-file checksums); only the line endings of the licence text differed.
- **PC, generations 1 to 5, every profile, with the release code: 260 identical, 0 different** (`core-1.0.0.tsv`). Generations 6 and 7: 104/104 (`core-p7.tsv`); the engine has not changed since.
- Security review by Claude, not an audit: permissions are notifications and foreground service only; no network code; only the launcher screen and a system-only AndroidX receiver are reachable by other apps.

A slip: commit 1170528 did not compile and was on `master` for a few minutes (fixed in 27e6f73).

Joshua's phone (2026-12-01 23:46): Joshua uninstalled the test version; the signed 1.0.0 installs cleanly, and the installed APK has the SHA-256 above. 2026-12-02 00:19: the final 1.0.0 (versionCode 12, commit 118ea52, SHA-256 a8b97d5c...) installed over it as an update, so updating between signed versions works. After Joshua's screen changes the final build is commit 4df0ea6 (SHA-256 14e0aa4f...), installed as an update. Joshua: "1.0.0 works fine".

The published APK, downloaded again from GitHub, has SHA-256 14e0aa4f..., the file Joshua tried.

Joshua (2026-12-02): downloaded and installed from the releases page in the phone's browser; Play Protect scanned the unknown app and passed it.

NOT VERIFIED: Android 8 itself

## Phase 8 — status (2026-12-01)
0.8.0 (Joshua, after Phase 8: "could there also be an option to share a randomised rom"): Share button for the saved game (the file in the output folder itself, read permission only, nothing copied). Not for LayeredFS folders or batches. Emulator: the share sheet shows the file, Android grants the chosen app (Quick Share) read access to exactly that file, and a deleted file gives a message. NOT VERIFIED: another app or device actually receiving the file; `AppFlowDeviceTest` was not rerun.

Version 0.7.0. No file in `src/` changed. New in `:core`: `Presets`, `CustomNames`. Joshua: preferences go behind the settings cog.

Done: premade seeds (`.rndp` file, or seed and settings string), sharing and saving a preset after a run, settings string copy and load, custom names editor with import and export, batch with a stop button, race check value, "close the game after saving", About page, ROM diagnostics in error reports, accessibility (headings, announced progress, labels on + and -).

Differences from desktop, on purpose:
- Names warning of a typed premade seed: desktop tests bit 4 of settings byte 16, a wild Pokemon option (the offset is from an older settings layout), so it warns in the wrong cases. The app warns when an option that uses names is on and the names differ. Only a warning; the result is the same.
- A cut-off `.rndp` or `customnames.rncn` is refused; desktop accepts some and pads the names.
- `customnames.rncn` is always written with Windows line endings, so the checksum in presets matches a file made on a Windows PC.
- Batch: a file that exists is not overwritten (Android adds a number). After a stopped batch the starting number moves on by the games made.

Results:
- `:core:test`: 10 preset and names tests (round trips, layout, every cut-off length, damage, versions). `:app:testDebugUnitTest`: batch settings against the desktop class.
- PC, other custom names (`--names`, `max` profile, Gen 1-5): desktop reference `baseline-names.tsv`, `:core` 20/20 identical.
- Emulator, by hand (Emerald): names edited, unsaved-changes question, import, reset; preset saved, app restarted, preset used before the game was open: same ROM (SHA-256); batch of 40, and one stopped after 8 (starting number moved to 8); race mode gives a check value and no log, and refuses batch; game closed after saving; settings string copied and loaded.
- `tools/device/check-a11y.py` on every page: every control has a label and is at least 48 dp.
- **Joshua's phone (SM-F976B, Android 17), 0.7.0, 2026-12-01: `AppFlowDeviceTest` OK, 6 tests, on Emerald and on HeartGold** (the LayeredFS test has nothing to do there): 26/26 saved files identical, presets 6/6, option model 24/24. Copies deleted, saved settings (2) still there.
- Emulator (Android 16), `AppFlowDeviceTest`: OK, 6 tests. Red was not pushed; Crystal, Emerald, HeartGold, Black: 51/51 saved files identical, presets 12 of 12 (own `.rndp` and typed seed give the same ROM; other names equal the desktop reference), option model 48/48.

NOT VERIFIED:
- The app's `.rndp` and `customnames.rncn` opened by the real desktop program, and the other way round (same layout, read by the same engine classes, but the desktop windows were not run).
- TalkBack by ear. Importing settings strings of real older versions. (Sharing a preset and batch on the phone: Joshua, "all work".)

## Phase 7 — status (2026-12-01)
Version 0.6.0. Engine files changed: `Abstract3DSRomHandler`, `Gen6RomHandler`, `Gen7RomHandler` (ENGINE_CHANGES change 7).

Done:
- **Memory (M3):** Ultra Sun/Moon failed even at 448 MB because the engine read a whole file into memory to checksum it. Now in chunks.
- 3DS games open in the app; output as full game (`.cxi`), LayeredFS folder or LayeredFS ZIP, every saved file read back and compared.
- Game updates: one per game code, the app keeps its own copy (`noBackupFilesDir/updates`) until unloaded; title ID checked as desktop does; with an update only LayeredFS, as desktop.
- Free-space checks for 3DS (`Names.freeSpaceToOpen3DS`, `freeSpaceToRun3DS`). Large copies are synced every 64 MB: without it a 4 GB emulator killed the app for low memory while copying Ultra Sun (app itself at 200 MB); with it the same test passes.
- Harness: `--directory`, `--update`, `make-3ds-variants.py`, `GOLDEN_LABEL`.

Results:
- PC, all eight 3DS games, `none` and `max` at -Xmx256M: 16/16 identical to `baseline.tsv`. Ultra Sun `none` also at 192 MB.
- **PC, full Gen 6-7 comparison after M3, every profile: 104/104 identical** (`core-p7.tsv`, finished 2026-12-01).
- PC LayeredFS (`none`, `typical`, `max`, `misc-all`): reference from the desktop engine in `baseline-layeredfs.tsv`; `:core` at 512 MB 40/40 identical.
- PC game update (stand-in, see below): reference `baseline-update.tsv`; `:core` 5/5 identical.
- PC containers, X as `.cxi`, `.app` and in a synthetic `.cia`: all give the `.cci` output. An update file opened as a game, and a game flagged encrypted (synthetic), are refused.
- Emulator (Android 16, 4 GB): LayeredFS 12/12 and update 10/10 identical (X, Ultra Sun). Screens driven by hand: X opened, encrypted file and wrong update refused, folder, ZIP and full game saved, update kept after a restart and unloaded.
- **Joshua's phone (SM-F976B, Android 17, 512 MB heap), app closed, 24/24 test runs OK, 0 failures:** for each of the eight games, full game `none` and `max` 16/16 identical (`device-results.tsv`), LayeredFS test OK (46 of the 48 result lines kept by logcat, all identical), and the memory and disk test below (max profile, app path). It kept running while the phone was unplugged.

| Game | ROM MB | Peak disk MB | Check asks MB | Peak Java heap MB | Peak PSS MB | Seconds |
|---|---|---|---|---|---|---|
| X | 2048 | 5511 | 7680 | 153 | 230 | 214 |
| Y | 2048 | 5515 | 7680 | 160 | 229 | 170 |
| Omega Ruby | 2048 | 5661 | 7680 | 167 | 238 | 121 |
| Alpha Sapphire | 2048 | 5673 | 7680 | 158 | 236 | 85 |
| Sun | 4096 | 10573 | 13824 | 141 | 224 | 105 |
| Moon | 4096 | 10559 | 13824 | 141 | 235 | 58 |
| Ultra Sun | 4096 | 11634 | 13824 | 133 | 242 | 88 |
| Ultra Moon | 4096 | 11654 | 13824 | 143 | 231 | 116 |

**Joshua's own run (2026-12-01, phone, 0.6.0):** Sun as full game, Joshua's own options, random seed 264104177284290. SHA-256 9c7a6ba5... equals the reference desktop engine run on the PC with the same settings and seed. Joshua: "i tried pokemon sun and it loads in emulator".

A mistake, repaired: the LayeredFS reference run overwrote `baseline.tsv` (the PowerShell script ignored the label variable). It was restored from git, unchanged, before anything was compared with it; the runner now refuses `--directory` and `--update` into `baseline.tsv` or `core.tsv`.

NOT VERIFIED:
- Booting the other seven 3DS games, and any LayeredFS output. How far Sun was played was not reported.
- A real game update: Joshua has none on the PC. The stand-in is a randomized X under the update's title ID.
- A real encrypted ROM and a real `.cia` game: only synthetic ones were tried.
- The 3DS screens on Joshua's phone; the app being left while it copies a 4 GB game (copying is not in the foreground service); an output folder on an SD card or cloud.

## Phase 6 — status (2026-12-01)
Versions 0.5.0 and 0.5.1. No engine or `:core` file changed.

Done:
- Themes (Joshua's request): `Palette.kt` (29 colour themes computed from a hue, colours only), `AppSettingsScreen.kt` (picker, brightness). Default is "Match the game", keyed on the ROM name. Automatic brightness: Black themes dark, White themes light, the rest follow the phone.
- Free-space check is now 3x the ROM + 64 MB (working copy, output, saved file, extracted files).
- Out-of-space messages; saved files are synced before the read-back.

Results (Joshua's PC and emulator, 2026-12-01):
- `:app:testDebugUnitTest` passes, including 5 theme tests: text contrast of every theme in light and dark, and the right theme for all 28 ROM names (it caught Yellow being matched to Y).
- Emulator: FireRed and White themes by game, picked theme and brightness survive a restart. Full phone with White: refused before copying (832 MB asked, 585 free); out of space while saving and while randomizing both give a message and leave no file in the folder or in app storage; the next run with space works. When saving, the writes and the sync report success on a full phone and only the read-back notices.
- Emulator, `ResourceUseDeviceTest` (max profile, app path): White 2 peak disk 1079 MB (check asks 1600), peak Java heap 48 MB (sampled, limit 576), 16 s; HeartGold 387 MB (448), 44 MB. `savedFilesMatchTheDesktopReference` on Red, Emerald, HeartGold, White 2: 51/51 identical.

- **Joshua's phone (SM-F976B, Android 17, 512 MB heap), 0.5.0: `ResourceUseDeviceTest` OK, all nine DS games** (max profile, app path; sampled):

| Game | ROM MB | Peak disk MB | Check asks MB | Peak Java heap MB | Peak PSS MB | Seconds |
|---|---|---|---|---|---|---|
| Diamond | 64 | 196 | 256 | 46 | 153 | 4 |
| Pearl | 64 | 196 | 256 | 34 | 127 | 4 |
| Platinum | 128 | 345 | 448 | 37 | 162 | 6 |
| HeartGold | 128 | 387 | 448 | 63 | 158 | 14 |
| SoulSilver | 128 | 387 | 448 | 64 | 201 | 14 |
| Black | 256 | 654 | 832 | 51 | 147 | 14 |
| White | 256 | 654 | 832 | 57 | 200 | 13 |
| Black 2 | 512 | 1079 | 1600 | 72 | 165 | 18 |
| White 2 | 512 | 1079 | 1600 | 102 | 189 | 21 |

NOT VERIFIED:
- The 0.5.0 screens (themes) on Joshua's phone.
- 0.5.1 on Joshua's phone. App settings is a cog at the top right of the main screen, fixed while it scrolls (Joshua's request). Emulator, no ROM loaded: opens, Back returns, stays put when scrolled at 2x text size, light and dark. Unit tests pass; the device tests were not rerun (screen layout only). Installed on the phone 2026-12-01 15:14.
- Boot tests of the eight DS games other than Black. Joshua (2026-12-01): "the rom tests i did work in the emulator", games not named; the output folder on the phone holds two Black ROMs (10:37 with 0.2.0, 11:36 with 0.3.0), both with a `.sav`, and no other game. Asked whether to close the phase with these not booted: "yes close it".

## Phase 5 — status (2026-12-01)
Started on Joshua's "ok it worked" (Phase 4 boot check). Built and tested on an emulator and on Joshua's phone; Joshua: "it works" (0.4.0).

Design: the option rules exist only in `NewRandomizerGUI.java`, so they are not retyped. `tools/options/generate.py` copies those methods unchanged into `core/.../options/DesktopOptions.java`, compiled against small stand-ins for the Swing widgets (`Widgets.java`); layout, texts, ranges and button groups come from the `.form`. `OptionModel` is the public API (this replaces the hand-written declarative model of BUILD_SPEC 6.2). No engine file changed.
Screens: nine option pages (General plus the eight desktop categories), search, tooltips ("?"), Limit Pokemon, load/save `.rnqs`, reset.

Results (Joshua's PC, 2026-12-01):
- **`tools/options/run-oracle.sh`: the model against the real `NewRandomizerGUI` class with real Swing widgets** (baseline worktree; its constructor is not run, its option code is). All 252 controls' visible/enabled/value plus the settings string after every profile and every random action: **26,260 states on the 20 Gen 1-5 ROMs identical** (3000 tries per ROM), 1,635 on the 3DS ROMs identical (400 tries per ROM). Last Gen 1-5 run on the committed code: 7,209 identical.
- `:core:test` passes, including 8 option tests without ROMs; `:app:testDebugUnitTest` passes.
- Emulator (Android 16), `AppFlowDeviceTest`: every profile through the option model gives the desktop window's settings string, also after saving and loading the `.rnqs`: **233/233**; each of the 20 ROMs randomizes from model settings; failed-save and bad-file tests pass.
- Emulator, by hand: set options (wild random, catch rate slider, custom starter), saved the `.rnqs`, randomized Emerald with seed 4242: output SHA-256 equals the desktop reference engine given that `.rnqs`. A second run gives the same file. Rotation keeps the page. Reset, search, Limit Pokemon dialog, Black's `.rnqs` loaded on Emerald, damaged `.rnqs` refused.
- Difference from desktop, on purpose: Yellow. Desktop stops half-way when loading a settings file whose third starter is set (7 of the 12 profiles); the app ignores the third starter and loads the rest.

0.3.1 (Joshua's requests): filled selector buttons, sliders for the three Additional Pokemon counters only. Joshua used 0.3.0 and 0.3.1 on the phone: "It works", "ok it works".
0.4.0 (Joshua's request): saved settings per game inside the app (`SettingsStore`, `filesDir/settings/<game name>/<name>.rnqs`; 8 unit tests). Save, load, rename, delete, import (an imported file joins the list), export to a file, share through `FileProvider` (cache copy, no permission). Keyed on the ROM name. Deleted on uninstall; the screen says so. Settings loaded from a list are not carried to another ROM. Driven on the emulator: all of these, app restart and game switching, except actually sending a share to another app.

**Joshua's phone (SM-F976B, Android 17), app 0.4.0, 2026-12-01: `AppFlowDeviceTest` OK, 4 tests.** 254/254 saved files identical to `baseline.tsv`; the option model test passed (its per-profile count line had rotated out of logcat; 233 profiles on the emulator); failed-save and bad-file tests pass. The first attempt failed on every ROM ("Could not read"): files made by `adb shell cp` from `/sdcard/Roms` are mode 660 and owned by shell, so run `chmod 666` on the copies.

NOT VERIFIED:
- The 0.4.0 saved settings screens on Joshua's phone (the automated tests do not open them). 
- A `.rnqs` saved by the app opened in the desktop program by hand (the engine reads it; the window was not opened).
- Compose UI tests (none written), TalkBack, unfolded layout, dark mode.

## Phase 4 — status (2026-12-01)
Joshua started Phase 4 (2026-11-30). Scope: Gen 1 to 5; settings come from a `.rnqs` saved on the PC (options screen is Phase 5). No engine file changed; `:core`'s facade `Engine.load` now also releases the ROM after a fatal error (7d05720).

Done:
- `RomJob` (load settings, desktop tweak and visibility rules, desktop pre-save checks, randomize, save, read back and compare SHA-256, delete everything on failure), `Controller` (state, single engine thread), `RandomizeService` (foreground service, type dataSync), `SafFiles` (system folder picker), `MainActivity` (screen), `Names` (pure helpers). `SpikeMetrics` moved to the tests.
- Output: `<ROM name> randomized <seed>.<ext>` and `.log` next to it; existing files are never overwritten. Race mode saves no log (as desktop). 3DS files are refused before copying. Error reports are shareable and have paths removed.
- A run that Android kills is detected at the next start: its partial files are deleted and the app says so.
- The app applies the desktop visibility rules to every settings file; the reference does so for max profiles only. No case ended up with different settings.
- Random Every Level on Gen 1-2 is passed to the engine, as desktop does when such a file is loaded (an engine failure saves nothing).

Results (Joshua's PC, 2026-12-01):
- `:app:testDebugUnitTest`: 8 tests, 0 failures. `:core:test` passes.
- **Emulator (Pixel 9a AVD, Android 16, x86_64, 576 MB heap limit), `AppFlowDeviceTest`: OK, 3 tests; 254/254 cases identical to `baseline.tsv`** (all 20 Gen 1-5 ROMs, all profiles; the 6 N/A reference cases are skipped). Also: failed ROM save, failed read-back and failed log save leave no files; bad `.rnqs` files are rejected.
- Screens driven on the emulator with the real pickers: Emerald and HeartGold (`typical`, seed 1234567890) saved files match the reference; a second run with the same name got "(1)"; rotating and leaving the app mid-run; 3DS, ZIP and junk files give the right message; process killed while saving HeartGold: partial file removed at next start, finished files kept.
- **Joshua's phone (Galaxy Z Fold8 Ultra SM-F976B, Android 17, 512 MB heap), commit 7d05720, `AppFlowDeviceTest`: OK, 3 tests; 254/254 cases identical**, about 25 minutes. A first attempt was stopped after 10 cases (all identical): the test runs in the app's process, so opening the app during it gave "Another ROM is still loaded", and a force stop ended it. Never open the app during a device test.
- APK permissions (aapt2): FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, POST_NOTIFICATIONS, plus AndroidX's internal one. No INTERNET.

- **Joshua's own run (2026-12-01, phone):** Black, his `.rnqs` saved by the desktop app, random seed 111536466978478, saved through the app to a folder Joshua picked. Read back over adb: SHA-256 877b03a9... equals the reference desktop engine run on the PC with the same settings and seed (`run-baseline.ps1` with a one-case profile). Joshua reported it worked; the emulator wrote a `.sav` next to the ROM. Which in-game checks were done (starters, wild, trainer, reload) was not reported.

NOT VERIFIED:
- The "randomizer is in use" message and the fatal load error fix (7d05720): built and unit tests pass, neither was triggered.
- Booting outputs of games other than Black.
- Android 8 (API 26, minSdk). `check-android-api.py` was not re-run (no android-26 platform on this PC; `core.jar` sources are unchanged since it passed).
- Output folders on cloud storage or an SD card; dark mode, folded and unfolded layouts, low free space.

## Phase 3 — status (2026-11-30)
Joshua approved Phase 3 (2026-11-30). **Done: Joshua's decision is go (2026-11-30).** Not tested on the phone: the games listed under "Not run on the phone yet".

Done (cloud session, no device):
- `:app`: AGP 9.5.3 (built-in Kotlin), Kotlin 2.4.21 (Compose plugin), Compose BOM 2026.11.01, compileSdk 37.1 (Compose 1.13 requires it), minSdk 26, targetSdk 37, `largeHeap`, no `INTERNET` (aapt: only AndroidX's internal DYNAMIC_RECEIVER permission), backups off, R8 off. Debug APK 13.7 MB; contains all 22 config files, 68 patches and `newgui/Bundle.properties` at their package paths.
- Spike screen (`MainActivity`): pick ROM (SAF, streamed into `noBackupFilesDir/work`, free-space check 4x), optional `.rnqs`, seed; randomize on one engine thread; shows ROM info, mascot, output/log SHA-256, check value, time, peak Java heap, PSS, native heap, temp disk; deletes the output.
- `GoldenDeviceTest`: runs reference cases through the facade on the phone (GUI mask for max profiles), compares settings/check value/output/log with `baseline.tsv`, writes `files/results/device-results.tsv`; skipped when no ROMs.
- Device scripts `tools/device/*.ps1` (install via Gradle, push ROMs/reference with adb, run with `am instrument`, pull results).
- **Android API check:** `tools/check-android-api.py` (verified with a probe: flags `String.repeat`, `List.of`, `readAllBytes` on API 26). It found `ByteBuffer.flip/position/rewind` returning `ByteBuffer` in `core.jar` (Java 17 linkage), which no Android API level declares. Fix: `:core` main compiles with `--release 8`; now `OK, nothing missing` against android-26 (422 members, 88 classes). **This changes `core.jar` bytecode, so the Phase 2 golden comparison must be re-run on this build.**
- Cloud build note: Maven Central via the proxy returned spurious 404s; a session-only Gradle init script uses Google's Maven Central mirror.

NOT VERIFIED (as of the build, kept for history; see the results below): everything on the phone; `run-core` on the Java 8 build; the `.ps1` device scripts.

**Device results (Joshua's Galaxy Z Fold8 Ultra, Android 17, 512 MB heap, 2026-11-30):**
- Script fixes needed first: `push-testroms.ps1` matched nothing (`$args` inside `Where-Object` is the block's own, empty list); `run-device-golden.ps1` failed on a skipped test; `adb shell mkdir` made `testroms/` and `golden/` owned by `shell` (mode 2770), so the app saw them empty. Fixed with `chmod 777` after `mkdir`.
- `GoldenDeviceTest`, profiles none/typical/max: **36/36 identical to the desktop reference** (Red, Crystal, Emerald, FireRed, Diamond, HeartGold, Black 2, X, Ultra Sun). Peak Java heap (sampled `totalMemory - freeMemory`, includes uncollected garbage): Gen 1-5 <= 127 MB, X <= 183 MB, **Ultra Sun 508-511 MB**. Slowest: Black 2 max 15 s, X 40-144 s, Ultra Sun 44-106 s. Temp disk: DS <= 18 MB, X 36 MB, Ultra Sun ~1.2 GB.
- PC check of Gen 7 at `-Xmx384M` with `:core` (`manifests/core-mem-384.tsv`, none + max): Sun and Moon OK and identical (peak ~375 MB); **Ultra Sun and Ultra Moon OutOfMemoryError after ~7 s while loading**, with the sampled heap at 35 MB, i.e. one large allocation. So US/UM need between 384 and 512 MB: they pass on this phone with a thin margin. Phase 7 must find and split that allocation. Possibly invalid: this check may have run alongside the overnight `run-core` in the same work folder.
- **`run-core` re-run on the Java 8 build (2026-11-30, Joshua's PC, Windows 11, Temurin 21.0.7, started 20:11, finished 23:31, after the 384 MB check had ended): 364/364 identical to `baseline.tsv`** (358 OK, 6 N/A; all deterministic and same-process stable; engine `src-3f0a503-core-c79a6d6`). The run was started in Joshua's own window, so the console RESULT line was not captured; the figures come from comparing the finished `manifests/core.tsv` with `baseline.tsv` using the runner's compared fields.
- Not run on the phone yet: Y, Omega Ruby, Alpha Sapphire, Sun, Moon, Ultra Moon; Gen 1-5 games other than the 7 above.

## Phase 2 — status (2026-11-28)
Joshua approved Phase 2 with memory changes M1 and M2 (2026-11-28).

Done (cloud session, no ROMs):
- Gradle 9.9.2 wrapper (SHA-256 pinned), `:core` built from `../src` (UTF-8, Java 17 bytecode, GUI and launcher excluded); JAR has every `config/` and `patches/` file and `newgui/Bundle.properties` at their package paths.
- Engine changes 4.1+4.2, 4.3 (`PixelImage`), 4.2a (`BLZCoder`), M1, M2: see `docs/ENGINE_CHANGES.md`. No class in `core.jar` references `java/awt` or `javax/swing`. Line endings of every changed engine file preserved.
- Facade `uprzx.core.Engine` / `LoadedRom` (initialize, load with desktop checks and typed errors, info, mascot, game update, tweakForRom, randomize, close with temp cleanup, .rnqs read/write).
- `./gradlew :core:test`: 13 tests, 0 failures (PixelImage vs java.awt, BLZ exit fix, disk-backed GARC vs in-memory, resources, load errors, sweep, settings round trip).
- Harness: `run-baseline` now builds the untouched engine from a `baseline-engine` worktree; new `run-core` builds `:core` and compares every case with `baseline.tsv`; `--mascot` hashes the seeded mascot.

Results from Joshua's PC (2026-11-29):
- `run-core --only none`: 28/28 identical to the baseline (all generations, incl. Gen 6 via M1 and Gen 7 via M2).
- Mascot: `run-baseline --mascot` reference (`manifests/mascot.tsv`) vs `run-core --mascot`: 28/28 identical pixels and outputs.
- 3DS at -Xmx512M with M1/M2: all 8 games complete `none` and `max` (peaks ~430–500 MB). `none` identical; **`max` differs on all 8** (output and log; same settings, check value and size), and also at 4.6 GB.
- **Cause found: identity-hash iteration order in the upstream engine.** `Effectiveness.against` returns a `HashMap<Type, …>`; `Gen4/5/6/7RomHandler.getSensibleHeldItemsFor` iterates it to build the berry list for trainer held items ("sensible items only"), then picks at random. `Type` is an enum, so its hash is the JVM identity hash: the order is stable for one build and setup but changes with the classpath (JAR vs class folders), and Android's runtime generates identity hashes differently. Also: `AbstractRomHandler.createSetsOfMoves` (used by `randomizeMovesLearnt` and `randomizeEggMoves`) sums per-type averages in `HashMap<Type, …>` order (floating-point order, rarely changes a result). Audit of all hash collections keyed by enums or classes without `hashCode()` found no other iterated ones; existing `hashCode()` methods (Pokemon, Trainer, Evolution, EvolutionPair) use numbers/ordinals.
- **Fix approved and made (2026-11-29, commit 97dfe15, ENGINE_CHANGES change 6):** iterate in type order (`Effectiveness.against` → `LinkedHashMap` in the generation's type-list order; `validTypeMoves` maps → `TreeMap`), apply the same patch to the baseline engine in the harness, and re-record the baseline. Joshua also agreed: app work for 3DS waits for Phase 7 (engine 3DS support stays); the full comparison is split into Gen 1–5 and Gen 6–7. The old baseline is archived in `tools/golden/manifests/archive/`.

**Phase 2 exit (2026-11-30, Joshua's PC, Temurin 21.0.7):** reference = upstream + determinism overlay (`manifests/baseline.tsv`, 364 cases: 358 OK, 6 N/A, all deterministic and same-process stable); `:core` (`manifests/core.tsv`): **364/364 identical**. The fix changed exactly 34 reference cases (`max`/`max-everylevel` on all 17 DS and 3DS games). Mascot 28/28 identical. 3DS peak heap with `:core` at 4.6 GB (sampled): ≤ 1014 MB; at -Xmx512M all 3DS games completed `none` and `max` (before the determinism fix).

Remaining NOT VERIFIED after Phase 2 (older list below kept for history):
- 3DS `max` at 512 MB after the determinism fix (only `none`/`max` before it; the fix changes item order, not memory).
- The facade (`uprzx.core.Engine`/`LoadedRom`) end to end: exercised in Phase 3.
- Output when the engine's text resources have LF line endings (cloud/CI checkout) instead of CRLF (Joshua's checkout): Phase 3 builds the APK on Joshua's PC first; check before any CI build is trusted.
- 3DS LayeredFS output and game updates (Phase 7).

NOT VERIFIED (needs Joshua's PC) — as of 2026-11-28:
- `:core` reproduces all 364 baseline cases (`run-core.ps1`).
- 3DS memory with M1/M2 at a 512 MB heap.
- Mascot pixels equal to desktop (`--mascot` runs).
- `run-core.ps1` and the worktree change in `run-baseline.ps1` have only run as their bash equivalents here.
- The facade itself is not used by the golden harness (the harness repeats the GUI sequence); it is exercised end to end in Phase 3.

## Phase 1 — status (2026-11-25)
Joshua approved starting Phase 1 (phone details can follow before Phase 3). ROM upload to the cloud session was too big, so the harness runs on his PC (manual route): Claude builds and pushes, Joshua runs one command and sends back the manifest.

Done:
- Tag `baseline-engine` = `7f00eb8` (upstream v4.6.1; `src/` identical to HEAD at tagging). The cloud session could not push the tag (the push is cut off; it may only push its branch), so `tools/golden/BASELINE_COMMIT` pins the hash and the scripts create the tag locally if it is missing.
- The randomized Black 2 file is skipped through `tools/golden/exclude.txt` and recorded as NOT VERIFIED. The PowerShell script picks the first working JDK (JAVA_HOME, `javac` on PATH, `Android Studio1\jbr`, `Android Studio\jbr`).
- Harness in `tools/golden/` (see its README): shim outside `src/`, UTF-8 compile, GUI-style call sequence, 11 profiles / 12 cases per ROM, each case twice in fresh JVMs plus all cases consecutively in one JVM, manifest `tools/golden/manifests/baseline.tsv`.
- Verified here (no ROM): compiles; profiles generate and round trip; no ROMs → `SKIPPED`, exit 2; a junk `.nds`/`.gba` file → rejected as unsupported, `NOTHING VERIFIED`, exit 2; `ROOT_PATH` check passes in the child JVM.

NOT VERIFIED:
- `run-baseline.ps1` has never run (no PowerShell here). Joshua runs it first with `--only none,typical`.
- Any randomization of a real ROM. Determinism, timings, memory and temp-disk use are unknown until Joshua's run.

Results so far (Joshua's PC, 2026-11-26): smoke test PASS (12/12); first full run PASS, 48/48 deterministic, 0 differ in the same process, but `max` crashed the engine on all 4 ROMs (see Known issues). Cases took 1–11 s; peak heap up to 362 MB for normal profiles (HeartGold modes-1).

**Final baseline (commit 47afd71, Joshua's PC, Windows 11, Temurin 21.0.7, 2026-11-26):** `tools/golden/manifests/baseline.tsv`, 52 cases (Diamond, Platinum, HeartGold, Black × 12 profiles + 2nd typical seed), 52 OK, 52 deterministic in fresh JVMs, 52 identical when run consecutively in one JVM, 52 distinct output ROMs. Peak Java heap 502–750 MB (max profile), cases ≤ 8.5 s, temp extraction on disk ≤ 17 MB. **Phase 1 exit met for NDS.** NOT VERIFIED (no clean ROM supplied): Black 2, Gen 1–3, Gen 6–7.

**New ROMs (2026-11-27):** Joshua added 24 more (28 total): Red, Blue, Yellow, Gold, Silver, Crystal, Ruby, Sapphire, Emerald, FireRed, LeafGreen, Pearl, SoulSilver, White, Black 2 (clean dump; the randomized file is gone), White 2, X, Y, Omega Ruby, Alpha Sapphire, Sun, Moon, Ultra Sun, Ultra Moon (3DS as European `.cci`). Smoke test of Gen 1–3 and 6–7 with `none,typical`: 57/57 OK and deterministic. 3DS cases take 27–69 s. **Peak Java heap at -Xmx4608M: Gen 6 ≈ 1.2–1.4 GB, Gen 7 ≈ 3.8–4.6 GB** (upper bound only: with a large -Xmx the JVM collects lazily; Red/Blue/Yellow also show 608 MB). The minimum heap each game needs is still to be measured (planned with `--xmx`), and is the key input for Phase 3. Not covered yet: 3DS LayeredFS output and game updates (NOT VERIFIED; harness support to be added).

**Full run, all 28 ROMs (commit 8a1d554, 2026-11-27):** 364 cases, **364/364 deterministic**, 0 differ in the same process. 16 errors, all `max`/`max-everylevel` on Gen 1–3 (Red/Blue/Yellow "out of space" saving movesets; Crystal index error in the same code; Gold/Silver index error in double battle mode; Ruby/Sapphire NPE in static music fix): options the desktop GUI hides for those games. Fix: `tools/golden/java/uprzx/golden/GuiVisibility.java` applies the GUI's `romLoaded` visibility rules to the max profiles only; their rows are re-run with `--merge`. Timings: 3DS cases 22–43 s; peak heap at -Xmx4608M Gen 6 ≈ 1.2–1.7 GB, Gen 7 ≈ 3.7–5.0 GB (upper bound; minimum still to measure).
- After the GUI mask, `max` profiles pass on all 28 ROMs except `max-everylevel` on Crystal: `Gen2RomHandler.writeEvosAndMovesLearnt` overflows its table (index 6233 of 6233; Gen 1 has an "out of space" check, Gen 2 does not). The GUI does not offer Every Level for Gen 1–2, so the harness now records `max-everylevel` on Gen 1–2 as `N/A` with the reason. **Desktop engine bug, not fixed** (only reachable from the GUI by loading a settings file with Every Level onto a Gen 2 ROM); the Android option model must hide Every Level for Gen 1–2 as desktop does.
- **Memory test at -Xmx1024M (commit 41b87b5, `tools/golden/manifests/mem-1024.tsv`, profiles none + max):** all Gen 1–5 games and X/Y complete, and their outputs are byte-identical to the 4.6 GB baseline (heap size does not change output). Omega Ruby / Alpha Sapphire run out of memory late (~30 s); Sun, Moon, Ultra Sun, Ultra Moon run out early (~6–8 s, probably while loading). The `peakHeapBytes` figures before 2026-11-28 summed per-pool peaks and overstate the peak (e.g. 1628 MB reported under a 1024 MB cap); they are now sampled. Next: find the minimum heap for ORAS and Gen 7 and where they run out of memory (stack traces), and get the phone's `dalvik.vm.heapsize`.
- **Joshua's phone (adb, 2026-11-28):** Galaxy Z Fold8 Ultra, Android 17, `dalvik.vm.heapgrowthlimit` = `dalvik.vm.heapsize` = **512m** (so `largeHeap` gives no extra Java heap on this device), MemTotal ≈ 10.8 GB, MemAvailable ≈ 3.4 GB at the time, SwapTotal ≈ 12 GB (zram/RAM Plus; does not raise the Java heap cap). **The yardstick for "fits on the phone" is a 512 MB Java heap**; the 2 GB desktop test was dropped in favour of a 512 MB run of all games.
- **Memory test at -Xmx512M (Joshua's PC, 2026-11-28, run before pulling the sampled-heap fix; `mem-512.tsv` to be pushed):** all 11 Gen 1–3 and all 9 Gen 4–5 games complete with `none` and `max` (heaviest ≈ 440 MB, Black 2/White 2 max, old metric). **All 8 3DS games run out of memory.**
  - Gen 6 (X, Y, OR, AS), after ~47–62 s, at `NCCH.rebuildRomfs` line 480: every unchanged romfs file is copied by reading it whole into one `byte[]`. A chunked copy would write identical bytes with a few MB of buffer.
  - Gen 7 (Sun, Moon, US, UM): while loading, in `GARCArchive.readFrames` for the `WildPokemon` encounter GARC (`Gen7RomHandler.getAreaData`); with `max`, also in `GARCArchive.getBytes` (ByteArrayOutputStream growth) when saving it. The whole archive, every sub-file and a re-encoded copy are held in the Java heap for the run.
  - Proposed engine changes are listed in `docs/ENGINE_CHANGES.md` (not approved, not started).
- Known risk for Phase 2: Joshua's git converts line endings (`core.autocrlf`), so on his PC the engine's text resources (`config/*.ini`, `.tbl`, `Bundle.properties`) are CRLF, while a cloud/CI build gets LF. The baseline was made from CRLF files. Phase 2 must check whether resource line endings change output (golden test from an LF checkout) and pin them with `.gitattributes` if needed.

Phase 1 exit: deterministic manifests for every ROM supplied (NDS first), unavailable ones listed as NOT VERIFIED.

## Phase 0 — what passed
- Spec checked against the code. Corrections and additions written into `BUILD_SPEC.md` (each marked with a date). Summary below.
- Engine without `newgui/` and `src/launcher/` compiles on JDK 21 with exactly 2 errors, both in `Utils.java` (`NewRandomizerGUI`). Same with `--release 17`.
- `.gitignore` updated with case-insensitive ROM, update, save, key and keystore patterns plus Gradle/Android output. Checked with `git check-ignore`; no engine resource (`.ips` patches) is newly ignored.
- Created `CLAUDE.md`, `docs/PROGRESS.md`, `docs/ENGINE_CHANGES.md`, `docs/PARITY.md`, `docs/SETUP.md`.
- Toolchain in the cloud session: OpenJDK 21.0.13, system Gradle 8.14.3 (the project will use a Gradle wrapper pinned to 9.6.x), 4 CPUs, 15 GB RAM, no `/dev/kvm`. Google's SDK repository and Maven are reachable.

## Spec review findings (2026-11-25)
Confirmed correct: version 4.6.1 / 322; ~77k lines (76,735 total, 70,843 excluding GUI and launcher; romhandlers 38,070); the `java.awt` file list; `ROOT_PATH` users; `writingEnabled` RAM fallback; `deleteOnExit` reliance; launcher `-Xmx4608M`/`-Xmx4096M`; form control counts; all named `NewRandomizerGUI` methods exist; `Bundle.properties` is loaded by `MiscTweak` and `CliRandomizer`, and passed into `Randomizer`.

Wrong or incomplete in the spec (now corrected there):
1. `BUILD_SPEC.md` was not in the repository; now added.
2. 4.1 and 4.2 must be done together: `SysConstants.getRootPath()` calls `Utils.getExecutionLocation()`.
3. `Randomizer.randomize` is an instance method needing `settings, romHandler, bundle, saveAsDirectory`.
4. CLI and desktop GUI differ: GUI calls `romHandler.setLog(...)` (extra log lines) and builds settings through its controls. The golden harness will follow the GUI.
5. `BLZCoder` calls `System.exit(0)` on a malformed DS binary; reachable from ROM loading. Proposed engine change 4.2a (needs approval).
6. Temp folder naming can collide and crashes on names without `.`; `NDSRom` needs `ROOT_PATH` to already exist. A `customnames.rncn` in `ROOT_PATH` changes the settings string (its checksum is embedded).
7. Mascot images use the unseeded main random source (desktop calls it before reseeding), so mascot pixel tests must seed first.
8. Tooling: AGP 9.5.x / Gradle 9.6.0 / JDK 17 / API 37 confirmed; Android 17 RAM-based memory limits confirmed (logged only for targetSdk ≤ 36). Foreground service type still to choose in Phase 4 (`dataSync` describes "local file processing").
9. Per-phase branches conflict with the cloud session's single allowed branch.

## Joshua's answers (2026-11-25)
1. App name **"UPR ZX for Android (unofficial)"**, application ID **`com.joshuamootoo.uprzx`**.
2. Wants every supported generation eventually; **start with NDS** (Gen 4 and 5). Clean ROMs: Diamond, Platinum, HeartGold, Black. The Black 2 file is already randomized (see above).
3. Phone: Samsung Galaxy Z Fold8 Ultra, 12 GB RAM, Android 17.
4. PC: Windows 11, Android Studio already installed.
5. ROMs are on his PC (`E:\Local\Documents\Roms`), not in the cloud.
6. Claude may accept the Android SDK licence for him. Done: the cloud session has cmdline-tools, `platform-tools`, `platforms;android-37.0` and `build-tools;37.0.0` in `~/android-sdk`. The container is temporary, so later sessions reinstall it.
7. `BLZCoder` `System.exit` fix: approved ("fix it if it would cause problems"). Scheduled for Phase 2, because Phase 1 must run on untouched source.
8. One session branch for all phases is fine; may push the `baseline-engine` tag; may commit.

## Proposed phase reorder (Joshua asked to start with NDS)
Phase 1 records NDS manifests first. Phase 4 (first usable app) targets **Gen 4 and 5** instead of Gen 1 to 3, and Phase 6 covers Gen 1 to 3. The flow is the same; NDS adds disk extraction and memory risk earlier, which Phase 3 measures anyway.

## NOT VERIFIED
- Anything that randomizes a ROM, or runs on a phone or an emulator (starts in Phase 1 / Phase 3).
- Black 2: no clean dump available (the file in `testroms\` is a randomizer output).
- The phone connecting over `adb` (not tried yet).

## Known issues
- **Desktop engine crash found by the baseline (2026-11-26):** Evolutions "Random Every Level" combined with "follow evolutions" options makes the engine loop on evolution cycles: `AbstractRomHandler.setIllegalEvos` StackOverflowError (HeartGold, Platinum) and `copyUpEvolutionsHelper` OutOfMemoryError at a 4.6 GB heap (Black, Diamond). Deterministic. The desktop GUI prevents the combination (`enableOrDisableSubControls`, "If Evolve Every Level is enabled"); the Android option model must enforce the same rule (Phase 5), and the app must survive OutOfMemoryError (BUILD_SPEC 6.5). The `max` profile now uses Random evolutions; new profile `max-everylevel` covers Every Level with the GUI's restrictions.
- **Second full run (2026-11-26):** 52/52 deterministic; `max` failed with an NPE in `randomizeEvolutions` (alt formes allowed in evolutions) and `max-everylevel` with a StackOverflowError (Elite Four unique + rival carries starter, which the GUI disables with Every Level) and, on Platinum, starter index 505 of 494 in `Gen4RomHandler.setStarters` (starter alt formes). The engine fails on options the GUI hides for Gen 4/5 (`createSettingsFromState` stores `isSelected() && isVisible()`, 38 such options). Both max profiles now switch off alt-forme/Mega options and follow the GUI's Every Level rules. **Lesson for Phase 5:** the option model must apply the per-ROM visibility mask and enabled rules exactly, or the engine crashes.

## Handover to a session on Joshua's PC (2026-11-25, done — kept for history)
The cloud session could not reach Joshua's PC: Remote Control lists `universal-pokemon-randomizer-zx-APK` on SpartanPC as "not available" to cloud sessions, with no reason given. From here on, work runs in a Claude Code session on the PC, in `E:\Local\Documents\universal-pokemon-randomizer-zx-APK` (Windows 11, PowerShell, Android Studio installed).

First actions for that session:
1. `git pull` on branch `claude/wizardly-wozniak-5zrlnc`.
2. Confirm `testroms\nds\` holds Joshua's NDS ROMs and `git status` shows none of them.
3. Check the toolchain: `git --version`, `java -version` (Android Studio's bundled JBR is fine), `adb version`, and API 37 in the SDK Manager (`docs/SETUP.md`).
4. Get the two missing answers: phone RAM and Android version (Galaxy Z Fold8 Ultra), and the list of ROM files.
5. Then Phase 0 is complete: report it, and start Phase 1 after Joshua approves.

## Next step
Wait for Joshua's approval before Phase 9. Not booted or tried, carried over: seven DS and 3DS games each (see phases 6 and 7), LayeredFS, a real game update (`testroms/updates/`). Not booted, carried over from Phase 6: Diamond, Pearl, Platinum, HeartGold, SoulSilver, White, Black 2, White 2. Every version bump needs a `CHANGELOG.md` section (`tools/release`). Joshua's ROMs are on the phone in `/sdcard/Roms`: for device tests copy from there with `adb shell cp`, do not push them over USB.
