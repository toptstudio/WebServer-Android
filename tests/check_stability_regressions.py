#!/usr/bin/env python3
"""Static regression checks for storage, networking, uploads and lifecycle."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
STORAGE = (ROOT / "src/studio/topt/webserver/storage/StorageHelper.java").read_text()
NETWORK = (ROOT / "src/studio/topt/webserver/server/NetworkMonitor.java").read_text()
SERVICE = (ROOT / "src/studio/topt/webserver/server/ServerService.java").read_text()
DNS = (ROOT / "src/studio/topt/webserver/server/LocalDnsServer.java").read_text()
UPLOAD = (ROOT / "src/studio/topt/webserver/server/UploadHandler.java").read_text()
CHUNKS = (ROOT / "src/studio/topt/webserver/server/ChunkedUploadManager.java").read_text()
HANDLER = (ROOT / "src/studio/topt/webserver/server/ServerHandler.java").read_text()
MAIN = (ROOT / "src/studio/topt/webserver/ui/MainActivity.java").read_text()


class StabilityRegressionTests(unittest.TestCase):
    def test_saf_navigation_rejects_parent_traversal(self):
        start = STORAGE.index("private DocumentFile navigateToSaf(")
        end = STORAGE.index("private boolean isSafRootValid(", start)
        method = STORAGE[start:end]
        self.assertIn('if (part.equals("..")) return null;', method)
        self.assertNotIn("getParentFile()", method)

    def test_saf_directory_creation_rejects_parent_traversal(self):
        start = STORAGE.index("public boolean mkdir(")
        end = STORAGE.index("private DocumentFile getSafRoot(", start)
        method = STORAGE[start:end]
        self.assertIn('if (part.equals("..")) return false;', method)

    def test_only_external_storage_provider_is_mapped_to_real_paths(self):
        self.assertIn('"com.android.externalstorage.documents".equals(treeUri.getAuthority())', STORAGE)
        self.assertNotIn("findFolderWithRoot", STORAGE)
        self.assertIn('"com.android.externalstorage.documents".equals(uri.getAuthority())', STORAGE)
        self.assertIn('"com.android.externalstorage.documents".equals(treeUri.getAuthority())', MAIN)

    def test_saf_operations_do_not_attempt_to_manufacture_read_write_grants(self):
        self.assertNotIn("takePersistableUriPermission", STORAGE)

    def test_network_tracker_records_network_before_debounce(self):
        callback = NETWORK[NETWORK.index("public void onAvailable(Network network)"):NETWORK.index("public void onLost(Network network)")]
        self.assertLess(callback.index("availableNetworks.add(network)"), callback.index("lastAvailableTime"))

    def test_network_monitor_never_publishes_synthetic_loopback(self):
        start = NETWORK.index("private void checkIpChange()")
        end = NETWORK.index("private String determineBestIp()", start)
        method = NETWORK[start:end]
        self.assertIn('"127.0.0.1".equals(candidate.ip)', method)
        self.assertNotIn('currentIp = "127.0.0.1"', method)

    def test_network_monitor_keeps_preferred_ip_while_still_assigned(self):
        start = NETWORK.index("private void checkIpChange()")
        end = NETWORK.index("private String determineBestIp()", start)
        method = NETWORK[start:end]
        self.assertIn("isAddressAssigned(lastKnownIp)", method)
        self.assertIn("candidate.priority >= lastKnownPriority", method)
        self.assertIn("Ignoring lower-priority IP candidate", method)
        self.assertIn("handler.postDelayed(this::checkIpChange", method)
        self.assertIn("private boolean isAddressAssigned(String address)", NETWORK)

    def test_server_restart_does_not_cancel_ssh_health_checks(self):
        self.assertIn("private final Handler sshHandler", SERVICE)
        self.assertIn("sshHandler.postDelayed(sshTunnelHealthCheckRunnable", SERVICE)
        restart_start = SERVICE.index("private void restartServer(")
        restart_end = SERVICE.index("private class NsdRegistrationListener", restart_start)
        restart = SERVICE[restart_start:restart_end]
        self.assertIn("retryHandler.removeCallbacksAndMessages(null)", restart)
        self.assertNotIn("sshHandler.removeCallbacksAndMessages(null)", restart)

    def test_local_dns_worker_pool_is_bounded(self):
        self.assertIn("new ArrayBlockingQueue<>(64)", DNS)
        self.assertIn("new ThreadPoolExecutor(", DNS)
        self.assertNotIn('new Thread(() -> handlePacket', DNS)

    def test_chunk_size_remains_ten_megabytes(self):
        self.assertIn("CHUNK_SIZE = 10L * 1024L * 1024L", CHUNKS)

    def test_every_upload_manifest_keeps_original_file_and_chunk_metadata(self):
        create = CHUNKS[CHUNKS.index("createTempFolder("):CHUNKS.index("public void reassemble(")]
        self.assertIn('manifest.put("originalName", originalName)', create)
        self.assertIn('manifest.put("totalChunks", totalChunks)', create)
        self.assertIn('manifest.put("totalSize", totalSize)', create)
        self.assertIn('folderRelPath + "/manifest.json"', create)

    def test_completed_chunks_are_recovered_from_persistent_temp_storage(self):
        self.assertIn("getTempChunkRootForFolder(folderRelPath)", CHUNKS)
        self.assertIn('startsWith("chunk_")', CHUNKS)
        self.assertIn('f.length() == expected', CHUNKS)
        self.assertIn("loadTempLocationMapping(folderRelPath)", UPLOAD)
        self.assertIn("saveTempLocationMapping(folderRelPath", UPLOAD)

    def test_partial_chunks_have_no_automatic_inactivity_expiry(self):
        for forbidden in [
            "INACTIVE_UPLOAD_TIMEOUT_MS",
            "scheduleIdleCleanup",
            "scheduleCleanup(",
            "pendingFinalizeTimers",
            "CLEANUP_RETRY_TIMEOUT_MS",
        ]:
            self.assertNotIn(forbidden, UPLOAD)
        self.assertNotIn("scheduleIdleCleanup", HANDLER)

    def test_incomplete_finalize_reports_missing_chunks_without_deleting_data(self):
        start = UPLOAD.index("public static String handleFinalize(")
        end = UPLOAD.index("private static List<Integer> getMissingChunks(", start)
        method = UPLOAD[start:end]
        self.assertIn('throw new IOException("MISSING:" + needed.toString())', method)
        self.assertNotIn("storage.delete(", method)
        self.assertNotIn("rescheduleTimeout", method)

    def test_content_identity_lock_preserves_original_wsm_lifecycle(self):
        self.assertIn("activeUploadLocks.get(lockKey)", HANDLER)
        self.assertIn("activeUploadLocks.putIfAbsent(lockKey, token)", HANDLER)
        self.assertIn("synchronized (activeUploadLocks)", HANDLER)
        self.assertIn("String lockKey = relPath + contentFolderName;", HANDLER)
        self.assertIn("removeUploadLockByToken(folderName)", HANDLER)
        self.assertNotIn("reservedChunkLockToken", HANDLER)

    def test_per_token_mutex_is_shared_by_chunk_requests_and_finalization(self):
        self.assertIn("ConcurrentHashMap<String, TokenLockRef> tokenLocks", UPLOAD)
        self.assertIn("TokenLockRef acquireTokenLock(String token)", UPLOAD)
        self.assertIn("releaseTokenLock(token, lockRef)", UPLOAD)
        self.assertIn("TokenLockRef lockRef = acquireTokenLock(folderName)", UPLOAD)
        self.assertIn("int users;", UPLOAD)
        self.assertNotIn("tokenLocks.remove(token, lock)", UPLOAD)

    def test_interrupted_chunk_request_is_not_committed_as_a_complete_chunk(self):
        start = UPLOAD.index("private static String processChunksUpload(")
        end = UPLOAD.index("private static long drainRemainingBody(", start)
        method = UPLOAD[start:end]
        self.assertIn("if (!finalBoundarySeen) throw new EOFException", method)
        self.assertNotIn("writeChunkWithRetry", method)
        self.assertIn("writeChunkAtomically(currentChunkFile, folder, completedChunkData, storage)", method)
        self.assertLess(method.index("if (!finalBoundarySeen)"), method.index("writeChunkAtomically("))

    def test_completed_reassembly_commits_only_after_full_staged_file_is_verified(self):
        start = CHUNKS.index("public void reassemble(")
        end = CHUNKS.index("private static class DeleteRetryRunnable", start)
        method = CHUNKS[start:end]
        self.assertIn("if (!missing.isEmpty())", method)
        self.assertIn("openOutputStream(stageRelPath", method)
        self.assertIn("assembled != totalSize", method)
        self.assertLess(method.index("assembled != totalSize"), method.index("storage.rename(stageRelPath, finalName, overwrite)"))
        self.assertIn("removeTempLocationMapping(folder.getFolderRelPath())", method)
        self.assertIn("deleteUploadFolder(folder)", method)


if __name__ == "__main__":
    unittest.main(verbosity=2)
