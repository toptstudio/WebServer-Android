#!/usr/bin/env python3
"""Static regression checks for the Online-Mode concurrent upload queue."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
server = (ROOT / "src/studio/topt/webserver/Server.java").read_text(encoding="utf-8")
handler = (ROOT / "src/studio/topt/webserver/ServerHandler.java").read_text(encoding="utf-8")
upload = (ROOT / "src/studio/topt/webserver/UploadHandler.java").read_text(encoding="utf-8")
web_js = (ROOT / "src/studio/topt/webserver/WebUiJs.java").read_text(encoding="utf-8")
chunks = (ROOT / "src/studio/topt/webserver/ChunkedUploadManager.java").read_text(encoding="utf-8")

assert "new ArrayBlockingQueue<Runnable>(32)" in server
assert "new ThreadPoolExecutor(" in server and "            4, 4, 0L" in server
assert "requestWorkers.execute(handler)" in server
assert "HTTP/1.1 503 Service Unavailable" in server and "Retry-After: 2" in server
assert "MAX_CONNECTIONS" not in handler and "activeConnections" not in handler
assert "TokenLockRef" in upload and "ref.references++" in upload and "ref.references--" in upload
assert "acquireTokenLock(folderName)" in upload and "releaseTokenLock(folderName, lockRef)" in upload
assert "MISSING_CHUNK_TIMEOUT_MS" not in upload
assert "rescheduleTimeout" not in upload and "cancelTimeout" not in upload
assert "UploadHandler.cancelTimeout" not in handler
assert "startUpload(overwrite,retryCount+1)" in web_js
assert "uploadFileDirect(file,overwrite,retryCount+1)" in web_js
assert "sendAttempt(retryCount+1)" in web_js
assert "finalizeUpload(retryCount+1)" in web_js
assert "CHUNK_SIZE = 10L * 1024L * 1024L" in chunks
assert "manifest.json" in chunks

# Three browsers x four parallel chunks = twelve simultaneous requests.
# Four active workers plus 32 queued requests accommodate that burst.
assert 3 * 4 <= 4 + 32
print("Online-Mode upload queue regression checks passed.")
