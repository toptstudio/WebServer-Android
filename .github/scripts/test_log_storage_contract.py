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
assert 'openOutputStream(file.getUri(),"wt")' in storage
assert '"Web Server"' in storage
assert "log.txt" in storage and "cloudflare_log.txt" in storage
assert "PENDING" in storage and "flushPending" in storage
assert "removeLegacyPrivateCopies" in storage
assert "LogMerger.append(GlobalVars.appContext,FILE_NAME,text)" in app_logger
assert 'LogMerger.append(context,FILE_NAME,line+"\\n")' in cloudflare_logger
assert 'SimpleDateFormat("yyyy-MM-dd",Locale.US)' in app_logger
assert 'SimpleDateFormat("yyyy-MM-dd",Locale.US)' in cloudflare_logger
assert "yyyy-MM-dd HH:mm:ss.SSS" not in app_logger
assert "yyyy-MM-dd HH:mm:ss.SSS" not in cloudflare_logger
assert "[Source: " in app_logger and "[Source: " in cloudflare_logger
assert "CloudflareLogger.readLatest(this,500)" in setup_activity
assert "Copy Cloudflare logs" in setup_activity
assert "getInternalLogFile" not in app_logger and "getLegacyLogFile" not in app_logger
assert "resolveInternalFile" not in cloudflare_logger and "resolveExternalFile" not in cloudflare_logger
assert "REQUEST_LOG_STORAGE" in main_activity and "LogFileStorage.configure" in main_activity
assert "LogMerger.compactAll(this)" in main_activity
assert "logsCopyButton" in setup_activity and "Cloudflare logs copied." in setup_activity
assert "LogMerger" not in setup_activity
assert "Cloudflare events are also saved separately" not in setup_activity
assert "Return here and tap Verify token." not in setup_activity
assert "CloudflareApiTokenGuideActivity" in proguard
merger = read("app/src/studio/topt/webserver/util/LogMerger.java")
assert "LOG_FILES" in merger and '"log.txt"' in merger and '"cloudflare_log.txt"' in merger
assert "LogFileStorage.readLatest(context,fileName,MAX_INPUT_LINES)" in merger
assert "LogFileStorage.replaceContents(context,fileName,render(state.entries))" in merger
print("SAF storage and per-file log-compaction contract checks passed.")
