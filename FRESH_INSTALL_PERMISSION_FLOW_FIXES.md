# Fresh-install Legacy Picker Permission Flow

- A fresh install no longer auto-selects `/storage/emulated/0/` as the serving root. The home screen remains at `No folder selected` until the user explicitly chooses SAF or Legacy.
- The first Legacy File Picker open starts at `/` when neither `legacy_picker_last_path` nor `storage_path` exists.
- The existing `legacy_picker_last_path` JSON key continues to persist navigation and restores the last browsed directory on subsequent opens.
- The storage-access prompt is deferred until the user chooses Legacy in the picker-choice dialog. Android 11+ uses the app's all-files-access settings page; Android 6–10 uses the legacy runtime write-storage permission.
- SAF remains independent and uses its persisted document-tree URI grant; it does not ask for the Legacy all-files-access permission.
- Starting the web server with no selected folder displays a folder-selection message instead of triggering a permission prompt.
- The Secure Mode credentials/keystore dialog no longer asks for shared-storage access because it uses app-private data.
- Root directory listing catches access-denied cases so an inaccessible filesystem path cannot crash the picker UI.
