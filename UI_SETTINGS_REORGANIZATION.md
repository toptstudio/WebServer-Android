# Settings screen reorganization

## What changed

- Replaced the main dashboard's inline preferences block with one compact `Settings & preferences` entry card.
- Added `SettingsActivity` as a separate, non-exported Android activity.
- Organized settings into dedicated sections: Web Hosting (Host HTML and HTTPS), Performance (High Speed Mode), and Advanced Hosting (Custom Domains).
- Moved the Custom Domains manager entry point from the home screen into Advanced Hosting.
- Preserved existing preference keys in `webserver_settings.json`; no preference migration is required.
- Kept Host HTML, HTTPS and High Speed Mode unavailable while the server is running, as in the previous home-screen behavior.
- Added system-bar and display-cutout inset handling to the new settings screen.

## Verification

- AAPT2 resource compilation and linking completed.
- Java compilation completed.
- R8/D8 dex generation completed.
- APK signing and verification completed.
- The resulting package name, version code and signing certificate match the previous UI Dialogs APK.

Device/emulator interaction testing has not been run in this environment.
