#!/usr/bin/env python3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def read(path):
    return (ROOT / path).read_text(encoding="utf-8")

storage = read("app/src/studio/topt/webserver/storage/LogFileStorage.java")
app_logger = read("app/src/studio/topt/webserver/util/AppLogger.java")
cloudflare_logger = read("app/src/studio/topt/webserver/cloudflare/CloudflareLogger.java")
main_activity = read("app/src/studio/topt/webserver/ui/MainActivity.java")
setup_activity = read("app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java")
proguard = read("app/proguard-rules.pro")

assert "takePersistableUriPermission" in storage
assert "DocumentFile.fromTreeUri" in storage
assert 'openOutputStream(file.getUri(),"wa")' in storage
assert '"Web Server"' in storage
assert "log.txt" in storage and "cloudflare_log.txt" in storage
assert "PENDING" in storage and "flushPending" in storage
assert "removeLegacyPrivateCopies" in storage
assert "LogFileStorage.append(GlobalVars.appContext, FILE_NAME, text)" in app_logger
assert "LogFileStorage.append(context, FILE_NAME, line +" in cloudflare_logger
assert 'SimpleDateFormat("yyyy-MM-dd", Locale.US)' in app_logger
assert 'SimpleDateFormat("yyyy-MM-dd", Locale.US)' in cloudflare_logger
assert "yyyy-MM-dd HH:mm:ss.SSS" not in app_logger
assert "yyyy-MM-dd HH:mm:ss.SSS" not in cloudflare_logger
assert "[Source: " in app_logger and "[Source: " in cloudflare_logger
assert "LogMerger.readLatest(this,500)" in setup_activity
assert "Copy merged app and Cloudflare logs" in setup_activity
assert "getInternalLogFile" not in app_logger and "getLegacyLogFile" not in app_logger
assert "resolveInternalFile" not in cloudflare_logger and "resolveExternalFile" not in cloudflare_logger
assert "REQUEST_LOG_STORAGE" in main_activity and "LogFileStorage.configure" in main_activity
assert "logsCopyButton" in setup_activity and "Merged logs copied." in setup_activity
assert "Cloudflare events are also saved separately" not in setup_activity
assert "Return here and tap Verify token." not in setup_activity
assert "CloudflareApiTokenGuideActivity" in proguard
merger = read("app/src/studio/topt/webserver/util/LogMerger.java")
assert 'LogFileStorage.readLatest(context, "log.txt", lineLimit)' in merger
assert 'LogFileStorage.readLatest(context, "cloudflare_log.txt", lineLimit)' in merger
assert "canonicalMessage(entry.message)" in merger
assert "!existing.fileName.equals(entry.fileName)" in merger
assert "MAX_OUTPUT_CHARS" in merger
print("SAF log-storage and merged diagnostic-log contract checks passed.")
