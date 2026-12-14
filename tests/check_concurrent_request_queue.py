#!/usr/bin/env python3
"""Regression checks for bounded HTTP admission and safe per-upload serialization."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
SERVER = (ROOT / "src/studio/topt/webserver/server/Server.java").read_text()
HANDLER = (ROOT / "src/studio/topt/webserver/server/ServerHandler.java").read_text()
UPLOAD = (ROOT / "src/studio/topt/webserver/server/UploadHandler.java").read_text()
UPLOAD_JS = (ROOT / "res/raw/web_ui_script.js").read_text()


class ConcurrentRequestQueueTests(unittest.TestCase):
    def test_server_uses_bounded_worker_pool_and_fifo_pending_queue(self):
        self.assertIn("private static final int REQUEST_WORKERS = 12;", SERVER)
        self.assertIn("private static final int PENDING_REQUESTS = 24;", SERVER)
        self.assertIn("new ArrayBlockingQueue<Runnable>(PENDING_REQUESTS)", SERVER)
        self.assertIn("requestWorkers.execute(handler)", SERVER)

    def test_full_queue_returns_retryable_http_503(self):
        self.assertIn("catch (RejectedExecutionException full)", SERVER)
        self.assertIn("HTTP/1.1 503 Service Unavailable", SERVER)
        self.assertIn("Retry-After: 3", SERVER)
        self.assertIn("unfinished chunk uploads remain resumable", SERVER)

    def test_server_shutdown_closes_queued_and_active_sockets(self):
        stop = SERVER[SERVER.index("public void stopServer()") : SERVER.index("public void removeClient(")]
        self.assertIn("requestWorkers.shutdownNow()", stop)
        self.assertIn("for (Socket s : clientList)", stop)
        self.assertIn("s.close()", stop)

    def test_upload_mutex_reference_count_keeps_waiters_on_one_lock(self):
        self.assertIn("class TokenLockRef", UPLOAD)
        self.assertIn("final ReentrantLock lock = new ReentrantLock(true);", UPLOAD)
        self.assertIn("int users;", UPLOAD)
        self.assertIn("ref.users++", UPLOAD)
        self.assertIn("if (ref.users == 0) tokenLocks.remove(token)", UPLOAD)
        self.assertNotIn("tokenLocks.remove(token, lock)", UPLOAD)
        self.assertNotIn("tokenLocks.remove(folderName, lock)", UPLOAD)

    def test_browser_does_not_add_an_upload_retry_overlay_or_attempt_counter(self):
        for phrase in ["Retrying automatically", "Attempts remaining", "Pause upload", "attempt counter"]:
            self.assertNotIn(phrase.lower(), UPLOAD_JS.lower())
        self.assertNotIn("MAX_UPLOAD_RETRIES", UPLOAD_JS)
        self.assertNotIn("scheduleUploadRetry", UPLOAD_JS)
        self.assertIn("xhr.timeout = 15 * 60 * 1000", UPLOAD_JS)

    def test_chunk_uploads_still_have_no_expiry(self):
        for forbidden in ["INACTIVE_UPLOAD_TIMEOUT_MS", "scheduleIdleCleanup", "scheduleCleanup("]:
            self.assertNotIn(forbidden, UPLOAD)


if __name__ == "__main__":
    unittest.main(verbosity=2)
