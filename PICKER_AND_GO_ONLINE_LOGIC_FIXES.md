# Picker and Go Online logic fixes

This update makes the following targeted changes without altering the existing UI design or unrelated server behavior.

## Settings action targets

- Host HTML, HTTPS, and High Speed Mode are toggled only by their visible ON/OFF badges.
- The surrounding preference rows, icons, labels, and descriptions remain informational.

## Legacy File Picker last location

- Stores the last directory shown by the picker in `legacy_picker_last_path` inside the existing `webserver_settings.json`.
- Restores that directory each time the Legacy File Picker opens.
- Persists navigation, the internal-storage shortcut, and the directory selected with Use This Folder.
- Does not reject a remembered absolute path solely because `File.isDirectory()` is restricted by Android scoped-storage visibility.
- Keeps the active serving root in the existing `storage_path` key; the last picker location is separate.
- MainActivity merges into the latest JSON snapshot before saving, preserving the picker path and other settings written by other screens.

## Go Online paired service lifecycle

- Connect ensures both the LAN-facing IP listener and the loopback backend exist before beginning the SSH connection.
- Existing live listeners are reused; they are not rebound or restarted just because Go Online is opened.
- If an individual listener has died, the next Go Online reconciliation starts only the missing listener.
- Disconnect/Stop stops the SSH tunnel, LAN listener, and loopback backend, then persists `server_running=false` and the stopped SSH state.
- Listener shutdown checks actual thread liveness before calling `stopServer()`, making repeated stop operations safe.
- Starting Go Online while an SSH tunnel is already connected reconciles local listener health and resumes health monitoring without creating a second SSH session.

## Verification performed

- All Python regression checks in `tests/check_*.py` pass (41 checks).
- All 82 Android resource XML files parse successfully.
- Java compilation, D8 dexing, APK packaging, and signing succeed.
- APK signature and application ID match the previous signed app build.
- No physical Android device/emulator test was available in this environment.
