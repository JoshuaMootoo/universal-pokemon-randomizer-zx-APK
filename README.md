# UPR ZX for Android and Windows (unofficial)

An unofficial version of the [Universal Pokemon Randomizer ZX](https://github.com/Ajarmar/universal-pokemon-randomizer-zx) v4.6.1 for Android and Windows. It randomizes Pokemon games of generations 1 to 7 on your phone or PC, and gives the same result as the original desktop program for the same game, settings and seed.

This is not made or supported by the Universal Pokemon Randomizer ZX team. Please do not report problems with this app to them. No ROMs are included: use your own.

**Built with AI:** the Android and Windows apps were written with [Claude Code](https://claude.com/claude-code), Anthropic's AI coding tool, directed by JoshuaMootoo. The apps' code, tests and documentation, and the changes to the original engine listed in [docs/ENGINE_CHANGES.md](docs/ENGINE_CHANGES.md), were written by the AI. The randomizer engine itself is the work of the people credited [below](#credits-and-licence). What has been tested, and what has not, is in [docs/PROGRESS.md](docs/PROGRESS.md).

# Install

## Android

1. On your phone, open the [releases page](https://github.com/JoshuaMootoo/universal-pokemon-randomizer-zx-APK/releases) and download the `.apk` of the newest version.
2. Open the downloaded file. Android asks you once to allow installs from the browser or file app you used ("Install unknown apps"). Allow it, go back, and tap **Install**. Google Play Protect may say it has not seen this app before and offer to scan it: let it scan, then install.
3. Open **UPR ZX for Android (unofficial)**, choose a folder for your randomized games, and pick your ROM.

## Windows

1. Download the `.msi` of the newest version from the [releases page](https://github.com/JoshuaMootoo/universal-pokemon-randomizer-zx-APK/releases) and open it. It needs no Java and no administrator rights.
2. The installer is not signed, so Windows may say it comes from an unknown publisher. Choose **More info**, then **Run anyway**.
3. Open **UPR ZX** from the Start menu and choose your folders. To remove the app, use Windows Settings, Apps. Your games and saved settings stay.

# What you need

Android 8.0 or newer, or 64-bit Windows 10 or 11, and your own ROMs. The app copies a game before it works on it, so it needs free space:

| Games | Free space | Files |
|---|---|---|
| Game Boy, Game Boy Color, Game Boy Advance | under 150 MB | `.gb`, `.sgb`, `.gbc`, `.gba` |
| DS (Diamond to White 2) | 256 MB to 1.6 GB | `.nds` |
| 3DS (X to Ultra Moon) | 7.5 to 14 GB for a full game file, less for LayeredFS | decrypted `.3ds`, `.cci`, `.cxi`, `.cia`, `.app` |

ZIP and RAR files have to be extracted first. Encrypted 3DS games are refused: the app cannot decrypt them.

Tested on a Samsung Galaxy Z Fold (Android 17) and on emulators with Android 16, and on a PC with Windows 11. Other phones should work, but have not been tried. What has and has not been checked is listed in [docs/PROGRESS.md](docs/PROGRESS.md).

# Update

Download the newer `.apk` or `.msi` and open it. It installs over the old version and keeps your saved settings. The app never goes online, so it cannot tell you about updates: check the [releases page](https://github.com/JoshuaMootoo/universal-pokemon-randomizer-zx-APK/releases).

Going back to an older version means uninstalling first, which deletes the settings saved in the app. Export the ones you want to keep.

[**What changed in each version: CHANGELOG**](CHANGELOG.md)

# Credits and licence

The randomizer is the work of Ajarmar, with significant contributions from darkeye and cleartonic, and is based on the Universal Pokemon Randomizer by Dabomstew. Thanks to all of its contributors.

This app is free software under the [GPLv3](LICENSE.txt), like the original. Changes made to the original code are listed in [docs/ENGINE_CHANGES.md](docs/ENGINE_CHANGES.md). The licences of everything in the app are shown in it, under App settings, About. The source code of each release is the commit with its tag.

Pokemon is a trademark of Nintendo, Creatures Inc. and GAME FREAK inc. This project is not affiliated with them.

---

# Original README (desktop program)

Everything below is from the original project and is about the desktop program.

Universal Pokemon Randomizer ZX by Ajarmar

With significant contributions from darkeye, cleartonic

Based on the Universal Pokemon Randomizer by Dabomstew

# Info

This fork was originally made to make some minor tweaks and fixes, but became a bit more ambitious since 2020. There are several new features and supported games (including 3DS games) compared to the original Universal Pokemon Randomizer.

Have a look at the [release page](https://github.com/Ajarmar/universal-pokemon-randomizer-zx/releases) for changelogs and downloads.

# Contributing

If you want to contribute something to the codebase, we'd recommend creating an issue for it first (using the`Contribution Idea` template). This way, we can discuss whether or not it's a good fit for the randomizer before you put in the work to implement it. This is just to save you time in the event that we don't think it's something we want to accept.

See [the Wiki Page](https://github.com/Ajarmar/universal-pokemon-randomizer-zx/wiki/Building-Universal-Pokemon-Randomizer-ZX) for setting up to build/test locally.

### What is a good fit for the randomizer?

In general, we try to make settings as universal as possible. This means that it preferably should work in as many games as possible, and also that it's something that many people will find useful. If the setting is very niche, it will mostly just bloat the GUI.

If your idea is a change to an existing setting rather than a new setting, it needs to be well motivated.

# Feature requests

We do not take feature requests.

# Bug reports

If you encounter something that seems to be a bug, submit an issue using the `Bug Report` issue template.

# Other problems

If you have problems using the randomizer, it could be because of some problem with Java or your operating system. **If you have problems with starting the randomizer specifically, [read this page first before creating an issue.](https://github.com/Ajarmar/universal-pokemon-randomizer-zx/wiki/About-Java)** If that page does not solve your problem, submit an issue using the `Need Help` issue template.
