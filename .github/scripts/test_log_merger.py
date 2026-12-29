#!/usr/bin/env python3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def read(path):
    return (ROOT / path).read_text(encoding="utf-8")

merger = read("app/src/studio/topt/webserver/util/LogMerger.java")
app_logger = read("app/src/studio/topt/webserver/util/AppLogger.java")
cloudflare_logger = read("app/src/studio/topt/webserver/cloudflare/CloudflareLogger.java")
setup = read("app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java")

assert 'Pattern.compile(' in merger
assert 'canonicalMessage(entry.message)' in merger
assert "Exception|Error" in merger
assert 'existing != null && !existing.fileName.equals(entry.fileName)' in merger
assert 'Collections.sort(merged, (left, right) -> left.date.compareTo(right.date))' in merger
assert 'MAX_INPUT_LINES' in merger and 'MAX_ENTRY_CHARS' in merger and 'MAX_OUTPUT_CHARS' in merger
assert 'LogFileStorage.readLatest(context, "log.txt", lineLimit)' in merger
assert 'LogFileStorage.readLatest(context, "cloudflare_log.txt", lineLimit)' in merger
assert 'CloudflareLogger.readLatest(context, lineLimit)' in merger
assert 'SimpleDateFormat("yyyy-MM-dd", Locale.US)' in app_logger
assert 'SimpleDateFormat("yyyy-MM-dd", Locale.US)' in cloudflare_logger
assert '" [Source: "' in app_logger and '" [Source: "' in cloudflare_logger
assert 'findSource(' in app_logger and 'findSource(context)' in cloudflare_logger
assert 'LogMerger.readLatest(this,500)' in setup
assert 'Copy merged app and Cloudflare logs' in setup
assert 'Merged logs copied.' in setup
assert 'CloudflareLogger.readLatest(this,500)' not in setup
assert 'String cloudflareLogTail=' not in setup
print("Merged diagnostic-log tests passed.")
