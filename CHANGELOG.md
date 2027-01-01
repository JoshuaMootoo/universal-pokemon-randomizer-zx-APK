# Changelog

Every version of UPR ZX for Android and for Windows (unofficial), newest first. Windows starts at 1.7.0. Downloads are on the [releases page](https://github.com/JoshuaMootoo/universal-pokemon-randomizer-zx-APK/releases).

All versions so far use the Universal Pokemon Randomizer ZX 4.6.1 engine. Its own changes are in [changelogs](changelogs).

## 1.7.0 (2027-01-01)

- NEW: A Windows version, with the same menus, options, saved settings, patches and results as the Android app. It needs no Java.
- On a PC the sections of a page are next to each other, buttons are smaller than on a phone, and the option categories are always in sight.
- On a PC, "Show in folder" opens File Explorer at the finished game. Saved settings and preset files can be exported on one device and imported on the other.
- The Android app looks and works as before. It now shares its code with the Windows version, so new features can come to both.

## 1.6.0 (2026-12-29)

- NEW: "Play in Pokemulator", shown after saving when [Pokemulator](https://github.com/JoshuaMootoo/pokemulator) is on the phone, opens the randomized game in it straight away. Pokemulator keeps its own copy. Not for 3DS games or after a batch.

## 1.5.0 (2026-12-27)

- NEW: A patches folder. Choose a folder in App settings or on a game's Patches page, and the app makes an empty folder in it for each game in your ROMs folder. Put patch files in a game's folder with your phone's file explorer and they show up in the app.
- NEW: Patch groups are folders. Make a folder inside a game's folder to make a group, or make the group in the app and the folder appears. Moving, renaming and deleting work both ways.
- NEW: Patches and groups already in the app move into the folder when you choose it. They then stay on your phone if you uninstall the app. Without a patches folder, patches work as before.
- NEW: Default folders. Instead of choosing locations, let the app make a UPRZX folder in Documents, with Roms, Output and Patches in it. Android asks once if the app may use it. Each folder can still be changed in App settings, and folders you chose before stay as they are.
- The app never changes your ROMs folder, so the patches folder must be a different one.

## 1.4.0 (2026-12-26)

- NEW: Menu styles. The app now looks like the menus of the console the open game is for: Game Boy text boxes for generations 1 and 2, striped Game Boy Advance menus for generation 3, and DS and 3DS touch screen menus for later games. Colours still follow the game.
- NEW: "Menu style" in App settings keeps one style for every game.
- NEW: A little cartridge in the game's colour next to each game in the list.
- NEW: Squarer buttons with rounded corners on the screens before a game is open.
- CHANGE: "Back to my games" returns to the same place in the list. If the list looks different by then, for example because the phone was turned, it goes to that game's generation.
- CHANGE: After saving, the page moves up to the "Saved" box.
- CHANGE: Patching and randomizing is one flow. Tick the patches and go back: there is no "Apply" any more. The app patches a copy, checks it, and "Randomize and save" makes the one finished game.
- NEW: The game's page says what can and cannot be randomized as soon as patches are chosen.
- NEW: A patch imported on its own is ticked straight away.
- CHANGE: "Save the patched game" is now "Save without randomizing", on the game's page.
- FIX: Renegade Platinum is recognised itself. Before, any hack of US Platinum that the randomizer cannot read got Renegade Platinum's method, which could break the game. Such a hack can now only be saved patched.

## 1.3.0 (2026-12-08)

- CHANGE: Each game has its own patches and groups, like saved settings: a patch imported on Platinum only shows on Platinum. Patches from 1.2.0 move to the game they were last used with. Ones never used ask, on the Patches page, which game they are for.
- NEW: Patch groups. Sort the patches in the app into groups, such as one for Renegade Platinum's patches and one for other Platinum hacks. Groups open and close like the option categories, one at a time, and can be renamed or deleted (deleting a group keeps its patches).
- NEW: Import several patch files at once, straight into a group.
- NEW: Hold a patch and drag it (or drag its ≡ handle) to sort a group, for example in the order the hack's readme applies them. The order is kept.
- NEW: "Patches to apply": tick the patches you want and they go in, in their group's order. Drag them to change the order, then tap Apply. "Tick all" adds a whole group.
- CHANGE: For a hack randomized with its guide's method (Renegade Platinum), the options pages only show the options that are copied into the patched game.

## 1.2.0 (2026-12-08)

- NEW: ROM patches. Import IPS, UPS, BPS and xdelta patches into the app once, then pick one on a game's screen under Patches: the game is patched in the app, then randomized as usual. Your ROM file is not changed.
- NEW: Patches can be stacked in order, for hacks with add-on patches.
- NEW: "Save the patched game" saves the patched game without randomizing it.
- NEW: Randomizing Renegade Platinum. The randomizer cannot read it directly, so the app follows the hack's own guide: your options are applied to plain Platinum, then the randomized base stats, types, abilities, evolutions, starters, trades, moves, movesets and wild Pokemon are copied into the patched game. No PC tool needed. Trainers, gift and static Pokemon, TMs, field items and text are not carried over.
- UPS, BPS and xdelta check that the patch fits your ROM and say so if it does not, or if the ROM is already patched. IPS cannot check this.
- The randomizer was made for the original games, so a ROM hack may fail to randomize or come out broken in places.

## 1.1.0 (2026-12-02)

- NEW: A ROMs folder. Choose the folder with your games, at the first start or in App settings, and the main screen lists them by name: tap one to open it.
- NEW: The list is grouped by generation, in release order.
- NEW: Next to each game, the number of settings saved for it. Pick one from its drop-down to open the game with those settings.
- CHANGE: Every game is shown by its proper name, such as "Pokemon FireRed", with the region and version underneath.
- The app only reads the ROMs folder. "Back to my games" returns to the list. Games stored elsewhere can still be opened with "Open a file from somewhere else", at the top of the list.
- CHANGE: Buttons that were only text, such as Back, Save and Refresh, now look like buttons.

## 1.0.0 (2026-12-02)

The first release. Randomizes every game the PC version supports, generations 1 to 7, on your phone.

- Game Boy, Game Boy Color, Game Boy Advance, DS and decrypted 3DS games, with the same result as the PC version for the same game, settings and seed.
- Every option of the PC version, with search, and settings files (`.rnqs`) that work in both.
- Saved settings for each game, premade seeds and preset files (`.rndp`), custom names, race mode and batch randomizing.
- 3DS games as a full game file or LayeredFS, and game updates.
- Share a randomized game, a preset or settings. Colour themes, light and dark.
- No ads, no accounts, no internet permission. Free software under the GPLv3.

New since 0.8.0: Settings, Options and Seed are tabs, shown once a game is open, and the option categories open as drop-downs in the Options tab, scrolled to the top. A switch to save games without the log file. The output folder is chosen the first time you start the app, and changed in App settings, and App settings, About has the whole licence and the credits for other people's work.

## 0.8.0 (2026-12-01)

- NEW: Share the randomized game after saving it, for example to another of your devices (not for a LayeredFS folder or after a batch).

## 0.7.0 (2026-12-01)

- NEW: Premade seeds. Use a preset file (`.rndp`), or a seed and settings string, to make exactly the same game as someone else, on a phone or on the PC version. After saving, share or save a preset file of your own.
- NEW: Custom names editor, in App settings, with import and export of `customnames.rncn`.
- NEW: Batch randomizing, in App settings: several games in one go, with a button to stop between two games.
- NEW: Copy the options as a settings string, or paste one, on the Saved settings page. Strings from older versions work too.
- NEW: A preference to close the game and its options after saving, and an About page.
- CHANGE: The Back button is at the top right of every page, where the cog is on the main screen.
- CHANGE: Race mode shows how to use the check value, and can copy it. Error reports include the ROM diagnostics the PC version writes.
- CHANGE: Screen readers announce headings, progress and what the + and - buttons change.
- FIX: Copying a large game no longer fills the phone's memory.

## 0.6.0 (2026-12-01)

- NEW: 3DS games: X, Y, Omega Ruby, Alpha Sapphire, Sun, Moon, Ultra Sun and Ultra Moon. Decrypted files only (`.3ds`, `.cci`, `.cxi`, `.cia`, `.app`); encrypted files are refused.
- NEW: Save a 3DS game as a full game file (`.cxi`), a LayeredFS folder or a LayeredFS ZIP.
- NEW: Load a decrypted game update. It stays with that game until you unload it. With an update, only LayeredFS is possible, as on desktop.
- NOTE: 3DS games need a lot of free space. A 4 GB game needs about 5.5 GB to open and another 9.5 GB to save as a full game.

## 0.5.1 (2026-12-01)

- CHANGE: App settings is now a cog at the top right of the main screen, always in view, instead of a button at the bottom.

## 0.5.0 (2026-12-01)

- NEW: Colour themes, in App settings. Choose one of 29, or "Match the game" (the default) to change colour with the game you open.
- NEW: Choose light, dark or automatic brightness. Automatic follows the phone, except that Black themes are dark and White themes are light.
- CHANGE: Games need less free space: three times the ROM plus 64 MB, instead of four times the ROM.
- FIX: A clear message when the phone runs out of storage while randomizing or saving.

## 0.4.0 (2026-12-01)

- NEW: Saved settings. Keep your settings inside the app, in a separate list for each game. Save, load, rename and delete them.
- NEW: Import a settings file (`.rnqs`) into the list, export one to a file, or share one with another app.
- NOTE: Uninstalling the app deletes the saved settings. Export the ones you want to keep.

## 0.3.1 (2026-12-01)

- CHANGE: Selector buttons are filled in, so it is clear they can be tapped.
- CHANGE: The three Additional Pokemon counters are sliders.

## 0.3.0 (2026-12-01)

- NEW: Options screens. Every option of the desktop program for these games can be set in the app, with the same rules about which options are available for which game.
- NEW: Search for an option, read its explanation ("?"), and reset everything.
- NEW: Limit Pokemon.
- NEW: Save the current settings as a settings file (`.rnqs`).
- DIFFERENCE FROM DESKTOP: In Yellow, the desktop program stops part-way when it loads a settings file whose third starter is set. The app ignores the third starter and loads the rest.

## 0.2.0 (2026-12-01)

First version that randomizes a game and saves it.

- NEW: Generations 1 to 5 (Game Boy, Game Boy Color, Game Boy Advance and DS).
- NEW: Pick a ROM, a settings file (`.rnqs`) made with the desktop program, and a seed. The randomized ROM and its log are saved to a folder you choose, and existing files are never overwritten.
- NEW: The saved ROM is read back and checked. If something goes wrong, no half-written file is left behind.
- NEW: Randomizing goes on when you leave the app.
- NOT SUPPORTED: 3DS games (generations 6 and 7).
