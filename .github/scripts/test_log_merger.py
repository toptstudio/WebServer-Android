#!/usr/bin/env python3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def read(path):
    return (ROOT / path).read_text(encoding="utf-8")

merger = read("app/src/studio/topt/webserver/util/LogMerger.java")
app_logger = read("app/src/studio/topt/webserver/util/AppLogger.java")
cloudflare_logger = read("app/src/studio/topt/webserver/cloudflare/CloudflareLogger.java")
setup = read("app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java")
storage = read("app/src/studio/topt/webserver/storage/LogFileStorage.java")

assert "LOG_FILES" in merger and '"log.txt"' in merger and '"cloudflare_log.txt"' in merger
assert "public static synchronized boolean append(Context context,String fileName,String value)" in merger
assert "public static synchronized void compactAll(Context context)" in merger
assert "public static synchronized void compactFile(Context context,String fileName)" in merger
assert "LogFileStorage.readLatest(context,fileName,MAX_INPUT_LINES)" in merger
assert "LogFileStorage.replaceContents(context,fileName,render(state.entries))" in merger
assert "canonicalKey(entry)" in merger
assert "entries.remove(key);" in merger and "entries.put(key,entry);" in merger
assert "LOG_FILES" in merger and "for(String fileName:LOG_FILES)" in merger
assert "merge(appLog, cloudflareLog" not in merger
assert "LogFileStorage.append(context,fileName,incoming.raw" in merger
assert "replaceContents(Context context,String fileName,String value)" in storage
assert 'openOutputStream(file.getUri(),"wt")' in storage
assert 'LogMerger.append(GlobalVars.appContext,FILE_NAME,text)' in app_logger
assert r'LogMerger.append(context,FILE_NAME,line+"\n")' in cloudflare_logger
assert 'SimpleDateFormat("yyyy-MM-dd",Locale.US)' in app_logger
assert 'SimpleDateFormat("yyyy-MM-dd",Locale.US)' in cloudflare_logger
assert "yyyy-MM-dd HH:mm:ss.SSS" not in app_logger
assert "yyyy-MM-dd HH:mm:ss.SSS" not in cloudflare_logger
assert "[Source: " in app_logger and "[Source: " in cloudflare_logger
assert "CloudflareLogger.readLatest(this,500)" in setup
assert 'button("Copy",1)' in setup
assert "Copy Cloudflare logs" in setup
assert "LogMerger" not in setup
assert "Copy merged" not in setup
assert "Merged application and Cloudflare logs" not in setup
assert "String cloudflareLogTail=" in setup

assert "java.util.regex" not in merger
assert "Pattern.compile" not in merger
assert "Matcher" not in merger
assert "replaceAll(" not in merger
assert "parseEntryStart(String line)" in merger
assert "timestampEnd(String value,int start)" in merger
assert "parseExceptionSummary(String value)" in merger
assert "MAX_INPUT_LINES=12000" in merger
print("Per-file duplicate log compaction tests passed.")
