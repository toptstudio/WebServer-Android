#!/usr/bin/env python3
"""Regression checks for stable normal and multipart chunk uploads."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
HANDLER = (ROOT / "src/studio/topt/webserver/server/ServerHandler.java").read_text()
UPLOAD = (ROOT / "src/studio/topt/webserver/server/UploadHandler.java").read_text()
CHUNKS = (ROOT / "src/studio/topt/webserver/server/ChunkedUploadManager.java").read_text()
JS = (ROOT / "res/raw/web_ui_script.js").read_text()


class UploadRecoveryTests(unittest.TestCase):
    def test_upload_folder_name_is_permanent_content_identity(self):
        self.assertIn('return fingerprint.toLowerCase(Locale.US) + "_" + totalSize;', HANDLER)
        self.assertIn('String contentFolderName = buildContentFolderName(fingerprint, totalSize);', HANDLER)
        self.assertIn('manager.createTempFolder(contentFolderName, fileName, totalSize, totalChunks,', HANDLER)
        self.assertIn('manifest.put("sampleFingerprint", sampleFingerprint)', CHUNKS)
        self.assertNotIn('token = UUID.randomUUID().toString().replace("-", "");', HANDLER)

    def test_content_matching_ignores_filename_and_modification_time(self):
        start = HANDLER.index('private static boolean matchesUploadIdentity(')
        end = HANDLER.index('private static ChunkedUploadManager.TempUploadFolder findResumableUpload(', start)
        matcher = HANDLER[start:end]
        self.assertIn('folder.getTotalSize() != totalSize', matcher)
        self.assertIn('folder.getTotalChunks() != totalChunks', matcher)
        self.assertIn('savedFingerprint.equalsIgnoreCase(fingerprint)', matcher)
        self.assertNotIn('fileName', matcher)
        self.assertNotIn('lastModified', matcher)

    def test_upload_locks_are_keyed_by_content_not_filename(self):
        self.assertIn('String lockKey = relPath + contentFolderName;', HANDLER)
        self.assertIn('String activeToken = activeUploadLocks.get(lockKey)', HANDLER)
        self.assertIn('activeUploadLocks.putIfAbsent(lockKey, token)', HANDLER)
        self.assertNotIn('String lockKey = relPath + fileName;', HANDLER)

    def test_upload_pipeline_generates_no_random_uuid_identifiers_or_temp_names(self):
        for source in (HANDLER, UPLOAD, CHUNKS):
            self.assertNotIn('UUID.randomUUID()', source)
        self.assertIn('return fingerprint.toLowerCase(Locale.US) + "_" + totalSize;', HANDLER)
        self.assertIn('String partName = cleanName + ".part";', UPLOAD)
        self.assertIn('String stageName = ".webserver-assemble-" + stableFolderName + ".part";', CHUNKS)

    def test_normal_upload_deterministic_part_name_is_guarded_by_destination_lock(self):
        start = UPLOAD.index('private static String processNormalUpload(')
        end = UPLOAD.index('private static String processChunksUpload(', start)
        method = UPLOAD[start:end]
        self.assertIn('acquireNormalUploadLock(normalUploadLockKey)', method)
        self.assertIn('normalUploadLockRef.lock.lock()', method)
        self.assertIn('".webserver-upload-" + safeName + ".part"', method)
        self.assertIn('releaseNormalUploadLock(normalUploadLockKey, normalUploadLockRef)', method)

    def test_chunk_and_assembly_deterministic_staging_are_serialized(self):
        self.assertIn('private static void writeChunkAtomically(', UPLOAD)
        start = UPLOAD.index('private static void writeChunkAtomically(')
        end = UPLOAD.index('public static String sha256Hex(', start)
        chunk_writer = UPLOAD[start:end]
        self.assertIn('String partName = cleanName + ".part";', chunk_writer)
        self.assertIn('Chunk requests for one content folder are serialized', chunk_writer)
        self.assertIn('ReassemblyLockRef acquireReassemblyLock(', CHUNKS)
        self.assertIn('reassembleLocked(folder, finalName, overwrite)', CHUNKS)

    def test_legacy_uuid_uploads_are_migrated_without_losing_saf_chunks(self):
        self.assertIn('migrateLegacyUploadFolder(', HANDLER)
        self.assertIn('storage.rename(oldPath, contentFolderName, false)', HANDLER)
        self.assertIn('UploadHandler.migrateTempLocationMapping(', HANDLER)
        self.assertIn('public static boolean migrateTempLocationMapping(', UPLOAD)

    def test_resumed_session_is_checked_before_new_upload_space_reservation(self):
        self.assertIn("totalSize * 2.2d", HANDLER)
        self.assertIn("totalSize * 1.05d", HANDLER)
        self.assertIn("Resume an existing content folder before applying the new-upload", HANDLER)

    def test_normal_and_chunked_uploads_keep_the_existing_multipart_contract(self):
        direct_start = JS.index("function uploadFileDirect(")
        direct_end = JS.index("function uploadSingleChunk(", direct_start)
        direct = JS[direct_start:direct_end]
        self.assertIn("d.append('filename', file, file.name)", direct)
        self.assertIn("x.send(d)", direct)
        chunk_start = JS.index("function uploadSingleChunk(")
        chunk_end = JS.index("function uploadChunksInParallel(", chunk_start)
        chunk = JS[chunk_start:chunk_end]
        self.assertIn("form.append(chunkName, blob, chunkName)", chunk)
        self.assertIn("xhr.send(form)", chunk)
        self.assertIn("UploadHandler.handlePost(requestedPath, contentLength, contentType, rawIn, token", HANDLER)
        self.assertNotIn("UploadHandler.handleRawChunk", HANDLER)
        self.assertNotIn("handleRawChunk(", UPLOAD)
        self.assertNotIn("&action=chunk&index=", JS)

    def test_both_upload_modes_require_a_complete_multipart_body(self):
        self.assertIn("Upload ended before the multipart closing boundary", UPLOAD)
        self.assertIn("Chunk request ended before the multipart closing boundary", UPLOAD)
        self.assertIn("drainRemainingBody(input, totalRead, contentLength)", UPLOAD)
        self.assertIn("body length did not match Content-Length", UPLOAD)

    def test_multipart_boundary_overlap_is_retained_in_file_data(self):
        self.assertIn("int keep = boundaryDelim.length + 4", UPLOAD)
        self.assertIn("bufferedOut.write(chunk, pos, safeLen - keep)", UPLOAD)
        self.assertIn("chunkDataBuffer.write(chunk, pos, safeLen - keep)", UPLOAD)

    def test_normal_upload_is_committed_only_after_complete_body(self):
        self.assertIn(".webserver-upload-", UPLOAD)
        self.assertIn("storage.rename(stagingPath, finalName, overwrite)", UPLOAD)
        self.assertIn("if (!committed && stagingPath != null)", UPLOAD)

    def test_chunk_is_size_checked_and_atomically_committed(self):
        self.assertIn("completedChunkData.length != expectedSize", UPLOAD)
        self.assertIn("writeChunkAtomically(currentChunkFile, folder, completedChunkData, storage)", UPLOAD)
        self.assertIn("partFile.renameTo(finalFile)", UPLOAD)
        self.assertNotIn("writeChunkWithRetry", UPLOAD)

    def test_reassembly_preserves_existing_file_until_staged_file_is_complete(self):
        self.assertIn(".webserver-assemble-", CHUNKS)
        self.assertIn("assembled != totalSize", CHUNKS)
        self.assertIn("storage.rename(stageRelPath, finalName, overwrite)", CHUNKS)

    def test_browser_worker_waits_for_all_inflight_chunks_to_settle(self):
        start = JS.index("function uploadChunksInParallel(")
        end = JS.index("function finishChunkedUpload(", start)
        pool = JS[start:end]
        self.assertIn("return Promise.all(workers).then(function()", pool)
        self.assertIn("if(firstError) throw firstError", pool)

    def test_no_unrequested_retry_controls_or_attempt_counter(self):
        combined = JS + HANDLER + UPLOAD
        for phrase in ("Retrying automatically", "Attempts remaining", "Pause upload", "attempt counter"):
            self.assertNotIn(phrase.lower(), combined.lower())
        self.assertNotIn("MAX_UPLOAD_RETRIES", JS)
        self.assertNotIn("scheduleUploadRetry", JS)

    def test_finalize_missing_chunk_recovery_remains_available(self):
        finalize_start = JS.index("function finalizeUpload(")
        finalize_end = JS.index("window.addEventListener('beforeunload'", finalize_start)
        finalize = JS[finalize_start:finalize_end]
        self.assertIn("uploadChunksInParallel(rowIndex, currentUploadFile, missing, overwriteFlag)", finalize)
        self.assertIn("finalizeUpload(rowIndex, recoveryCount + 1)", finalize)

    def test_upload_sessions_do_not_auto_expire(self):
        self.assertNotIn("INACTIVE_UPLOAD_TIMEOUT_MS", UPLOAD)
        self.assertNotIn("scheduleIdleCleanup", UPLOAD)
        self.assertIn("loadTempLocationMapping(folderRelPath)", UPLOAD)


if __name__ == "__main__":
    unittest.main(verbosity=2)
