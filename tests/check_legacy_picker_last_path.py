#!/usr/bin/env python3
"""The legacy picker restores the last path and defaults to / on a fresh install."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PICKER = (ROOT / "src/studio/topt/webserver/ui/LegacyFolderPicker.java").read_text(encoding="utf-8")
SETTINGS = (ROOT / "src/studio/topt/webserver/SettingsManager.java").read_text(encoding="utf-8")
MAIN = (ROOT / "src/studio/topt/webserver/ui/MainActivity.java").read_text(encoding="utf-8")

assert '"legacy_picker_last_path"' in SETTINGS, "The existing settings JSON needs a last-picker-path key"
assert "updateSetting(Context context, String key, Object value)" in SETTINGS, "Expected atomic JSON setting update helper"
assert "currentPath = loadInitialPath();" in PICKER, "Each picker open must restore its last path"
assert 'settings.optString(LAST_PATH_KEY, "")' in PICKER, "Restore must read the last visited path"
assert "SettingsManager.updateSetting(activity, LAST_PATH_KEY, normalizeDirectory(currentPath))" in PICKER
assert "persistCurrentPath();" in PICKER, "Path navigation, storage shortcut and selection must persist"
assert "isUsableRememberedPath(lastVisited)" in PICKER, "The saved absolute path must be restored"
assert "isUsableRememberedPath(selected)" in PICKER, "Selected storage path should be a fallback"
assert 'return path != null && !path.isEmpty() && path.startsWith("/") && path.length() <= 4096;' in PICKER, "Remembered absolute paths must not be rejected by File.isDirectory() visibility checks"
assert 'return path != null && !path.isEmpty() && path.startsWith("/")' in PICKER, "Remembered paths must be absolute"

initial_path = PICKER.split("private String loadInitialPath()", 1)[1].split("private String normalizeDirectory", 1)[0]
assert 'return "/";' in initial_path, "A fresh picker with no saved path must start at filesystem root"
assert "Environment.getExternalStorageDirectory()" not in initial_path, "Fresh picker must not silently jump to Internal Storage"

on_create = MAIN.split("public void onCreate(Bundle bundle)", 1)[1].split("private void showLegacyPicker()", 1)[0]
assert "requestStoragePermission()" not in on_create, "App startup must not prompt for legacy storage access"
assert "GlobalVars.legacyPath = (savedLegacyPath != null && !savedLegacyPath.isEmpty())" in on_create, "Do not auto-select a folder on first launch"

save_method = MAIN.split("private void saveSettings()", 1)[1].split("private void updateServerIndicator", 1)[0]
assert "settingsJson = SettingsManager.loadSettings(this);" in save_method, "MainActivity saves must merge from the latest JSON to preserve the last picker path"
print("PASS: legacy picker persists its last path and defaults to / only when no location has been saved")
