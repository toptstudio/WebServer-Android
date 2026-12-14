#!/usr/bin/env python3
"""Only an explicit Legacy picker choice may request broad storage permission."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = (ROOT / "src/studio/topt/webserver/ui/MainActivity.java").read_text(encoding="utf-8")

show_legacy = MAIN.split("private void showLegacyPicker()", 1)[1].split("private void openLegacyPickerNow()", 1)[0]
assert "hasLegacyStoragePermission()" in show_legacy
assert "hasStoragePermission()" not in show_legacy, "An SAF grant must not bypass Legacy's all-files access requirement"
assert "pendingLegacyPickerAfterStoragePermission = true" in show_legacy
assert "requestStoragePermission();" in show_legacy
assert "openLegacyPickerNow();" in show_legacy

request_permission = MAIN.split("private void requestStoragePermission()", 1)[1].split("private void requestNotificationPermission()", 1)[0]
assert "ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION" in request_permission
assert "startActivityForResult(intent, REQUEST_MANAGE_ALL_FILES_ACCESS)" in request_permission
assert 'new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}' in request_permission

activity_result = MAIN.split("protected void onActivityResult", 1)[1].split("private void loadSettings()", 1)[0]
assert "REQUEST_MANAGE_ALL_FILES_ACCESS" in activity_result
assert "hasLegacyStoragePermission()" in activity_result
assert "openLegacyPickerNow();" in activity_result

permission_result = MAIN.split("public void onRequestPermissionsResult", 1)[1].split("public void onStartServerClick()", 1)[0]
assert "pendingLegacyPickerAfterStoragePermission" in permission_result
assert "openLegacyPickerNow();" in permission_result

change_click = MAIN.split("public void onChangePathClick(View view)", 1)[1].split("public void onStartStopClick", 1)[0]
assert "showPickerChoiceDialog();" in change_click
assert "hasStoragePermission()" not in change_click
assert "requestStoragePermission()" not in change_click
assert "requestMediaPermissions()" not in change_click

picker_choice = MAIN.split("private void showPickerChoiceDialog()", 1)[1].split("private String[] getLegacyDisplayInfo", 1)[0]
assert "openSafPicker()" in picker_choice, "SAF selection must remain independent of legacy storage permission"
assert "showLegacyPicker()" in picker_choice, "Legacy selection should go through its permission gate"

secure_click = MAIN.split("public void onSecureClick(View view)", 1)[1].split("private void showPickerChoiceDialog()", 1)[0]
assert "requestStoragePermission()" not in secure_click, "Credentials/HTTPS settings must not trigger storage permission"

start_click = MAIN.split("public void onStartServerClick()", 1)[1].split("private void performServerStart()", 1)[0]
assert "Please choose a folder first." in start_click
assert "requestStoragePermission()" not in start_click, "Storage access is requested only from Legacy picker selection"
assert start_click.index("Please choose a folder first.") < start_click.index("if (!hasStoragePermission())"), "Do not request access before a folder has been selected"

assert "private boolean hasLegacyStoragePermission()" in MAIN
assert "if (GlobalVars.rootUri != null) return true;" in MAIN, "SAF should use its own persisted URI grant"
assert "private boolean pendingLegacyPickerAfterStoragePermission = false;" in MAIN
print("PASS: storage permission is requested only after Legacy is selected; SAF remains permission-free")
