# Releases

Downloads are on the [releases page](https://github.com/JoshuaMootoo/universal-pokemon-randomizer-zx-APK/releases). They are built and signed on Joshua's PC, so the signing key never leaves it.

## Once
`new-key.ps1` creates the signing key in `%USERPROFILE%\.uprzx-release`. Back up `uprzx-release.jks` and the password. Android only updates an app when the new APK is signed with the same key, so with a lost key everyone has to uninstall first and loses their saved settings.

## Every version
1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`. The Windows version takes its number from there.
2. Add a section to `CHANGELOG.md`, newest first: `## 0.5.0 (2026-12-02)`.
3. Commit and push to `master`.
4. `powershell -ExecutionPolicy Bypass -File tools\release\release.ps1 -Version 0.5.0 -Draft`
5. Install the APK and the Windows installer (`.msi`, not signed) it built and check them. Publish with Joshua's OK: `gh release edit v0.5.0 --draft=false`. This creates the tag.

`release.ps1` builds from a clean copy of the commit, runs the tests that need no ROMs, and stops if the version, changelog, certificate or permissions are wrong. Use `-Commit <sha>` for a version that is not the current commit.

A download and a debug build (Android Studio, `installDebug`) have different signatures. One cannot be installed over the other: export saved settings, then uninstall first.
