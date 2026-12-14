package studio.topt.webserver.server;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.storage.StorageHelper;
import studio.topt.webserver.util.AppLogger;

import android.os.Environment;
import android.net.Uri;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class UploadHandler {

    private static final String TAG = "UploadHandler";
    private static final String TEMP_LOCATION_FILE = "chunk_temp_location.json";
    private static final Map<String, File> activeTempFolders = new HashMap<>();
    private static final Object tempLock = new Object();
    private static final ConcurrentHashMap<String, TokenLockRef> tokenLocks = new ConcurrentHashMap<>();
    private static final Map<String, NormalUploadLockRef> normalUploadLocks = new HashMap<>();

    // Normal uploads use deterministic staging names. Serialize requests for the
    // same destination name so two requests can never write the same .part file.
    private static final class NormalUploadLockRef {
        final ReentrantLock lock = new ReentrantLock(true);
        int users;
    }

    private static NormalUploadLockRef acquireNormalUploadLock(String key) {
        synchronized (normalUploadLocks) {
            NormalUploadLockRef ref = normalUploadLocks.get(key);
            if (ref == null) {
                ref = new NormalUploadLockRef();
                normalUploadLocks.put(key, ref);
            }
            ref.users++;
            return ref;
        }
    }

    private static void releaseNormalUploadLock(String key, NormalUploadLockRef ref) {
        ref.lock.unlock();
        synchronized (normalUploadLocks) {
            if (normalUploadLocks.get(key) == ref) {
                ref.users--;
                if (ref.users == 0) normalUploadLocks.remove(key);
            }
        }
    }

    // Keep a per-token mutex in the map while any request is holding it OR waiting
    // for it. Removing a ReentrantLock immediately after unlock lets a third request
    // create a second mutex while another request is still queued on the first one.
    private static final class TokenLockRef {
        final ReentrantLock lock = new ReentrantLock(true);
        int users;
    }

    private static TokenLockRef acquireTokenLock(String token) {
        synchronized (tokenLocks) {
            TokenLockRef ref = tokenLocks.get(token);
            if (ref == null) {
                ref = new TokenLockRef();
                tokenLocks.put(token, ref);
            }
            ref.users++;
            return ref;
        }
    }

    private static void releaseTokenLock(String token, TokenLockRef ref) {
        ref.lock.unlock();
        synchronized (tokenLocks) {
            if (tokenLocks.get(token) == ref) {
                ref.users--;
                if (ref.users == 0) tokenLocks.remove(token);
            }
        }
    }

    public static String handlePost(String urlPath, long contentLength, String contentType,
                                    InputStream input, String token) throws IOException {
        return handlePost(urlPath, contentLength, contentType, input, token, false);
    }

    public static String handlePost(String urlPath, long contentLength, String contentType,
                                    InputStream input, String token, boolean overwriteFromQuery) throws IOException {
        String decodedPath = Uri.decode(urlPath);
        decodedPath = sanitizePath(decodedPath);
        int qIdx = decodedPath.indexOf('?');
        if (qIdx != -1) decodedPath = decodedPath.substring(0, qIdx);

        StorageHelper storage = new StorageHelper(GlobalVars.appContext);
        String relativePath = decodedPath;
        if (relativePath.startsWith("/")) relativePath = relativePath.substring(1);
        if (!relativePath.isEmpty() && !relativePath.endsWith("/")) relativePath += "/";

        String boundary = extractBoundary(contentType);
        if (boundary == null) throw new IOException("Missing boundary");

        if (token != null && !token.isEmpty()) {
            TokenLockRef lockRef = acquireTokenLock(token);
            lockRef.lock.lock();
            try {
                return processChunksUpload(input, contentLength, boundary, storage, relativePath, token);
            } finally {
                releaseTokenLock(token, lockRef);
            }
        } else {
            return processNormalUpload(input, contentLength, boundary, storage, relativePath, overwriteFromQuery);
        }
    }

    private static String processNormalUpload(InputStream input, long contentLength,
                                              String boundary, StorageHelper storage,
                                              String basePath, boolean initialOverwrite) throws IOException {
        byte[] boundaryDelim = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        int bufferSize = Math.max(GlobalVars.bufferSizeKB * 1024, 4096);
        byte[] buffer = new byte[bufferSize];

        long totalRead = 0;
        boolean finalBoundarySeen = false;
        boolean inPart = false, inHeaders = true, inFileData = false, inFieldData = false;
        String finalName = null;
        String stagingPath = null;
        String normalUploadLockKey = null;
        NormalUploadLockRef normalUploadLockRef = null;
        boolean overwrite = initialOverwrite;
        boolean committed = false;

        OutputStream fileOut = null;
        BufferedOutputStream bufferedOut = null;
        ByteArrayOutputStream headerBuffer = new ByteArrayOutputStream();
        ByteArrayOutputStream fieldValueBuffer = new ByteArrayOutputStream();
        byte[] overlap = null;
        String fieldName = null;

        try {
            while (totalRead < contentLength && !finalBoundarySeen) {
                int toRead = (int) Math.min(buffer.length, contentLength - totalRead);
                int bytesRead = input.read(buffer, 0, toRead);
                if (bytesRead < 0) break;
                if (bytesRead == 0) continue;
                totalRead += bytesRead;

                byte[] chunk = buffer;
                int chunkLen = bytesRead;
                if (overlap != null) {
                    chunk = new byte[overlap.length + bytesRead];
                    System.arraycopy(overlap, 0, chunk, 0, overlap.length);
                    System.arraycopy(buffer, 0, chunk, overlap.length, bytesRead);
                    chunkLen = chunk.length;
                    overlap = null;
                }

                int pos = 0;
                while (pos < chunkLen && !finalBoundarySeen) {
                    if (!inPart) {
                        int idx = indexOfBoundary(chunk, pos, chunkLen, boundaryDelim);
                        if (idx != -1) {
                            pos = idx + boundaryDelim.length;
                            if (pos + 1 < chunkLen && chunk[pos] == '-' && chunk[pos + 1] == '-') {
                                finalBoundarySeen = true;
                                break;
                            }
                            if (pos < chunkLen && chunk[pos] == '\r') pos++;
                            if (pos < chunkLen && chunk[pos] == '\n') pos++;
                            inPart = true; inHeaders = true; inFileData = false; inFieldData = false;
                            headerBuffer.reset(); fieldValueBuffer.reset();
                        } else {
                            int keep = Math.min(boundaryDelim.length + 4, chunkLen - pos);
                            if (keep > 0) {
                                overlap = new byte[keep];
                                System.arraycopy(chunk, chunkLen - keep, overlap, 0, keep);
                            }
                            pos = chunkLen;
                        }
                    } else if (inHeaders) {
                        while (pos < chunkLen) {
                            byte b = chunk[pos++];
                            headerBuffer.write(b);
                            if (headerBuffer.size() > 65536) throw new IOException("Part header too large");
                            byte[] hb = headerBuffer.toByteArray();
                            int len = hb.length;
                            if (len >= 4 && hb[len-4]=='\r' && hb[len-3]=='\n' && hb[len-2]=='\r' && hb[len-1]=='\n') {
                                String headers = new String(hb, 0, len-4, StandardCharsets.ISO_8859_1);
                                String disposition = getHeaderValue(headers, "Content-Disposition");
                                if (disposition != null) {
                                    fieldName = getDispParam(disposition, "name");
                                    String dispFilename = getDispParam(disposition, "filename");
                                    if (dispFilename != null) {
                                        String safeName = sanitizeFilename(dispFilename);
                                        normalUploadLockKey = basePath + "|" + safeName;
                                        normalUploadLockRef = acquireNormalUploadLock(normalUploadLockKey);
                                        normalUploadLockRef.lock.lock();
                                        // Resolve the final name only after acquiring the name lock;
                                        // another upload may have completed while this request waited.
                                        finalName = resolveFileName(storage, basePath, safeName, overwrite);
                                        stagingPath = basePath + ".webserver-upload-" + safeName + ".part";
                                        // A previous process may have left this deterministic staging
                                        // file behind. It is never a resumable normal-upload payload.
                                        storage.deleteForced(stagingPath);
                                        fileOut = storage.openOutputStream(stagingPath, "application/octet-stream");
                                        bufferedOut = new BufferedOutputStream(fileOut, bufferSize);
                                        inFileData = true; inHeaders = false; inFieldData = false;
                                        break;
                                    } else if (fieldName != null) {
                                        inFieldData = true; inFileData = false; inHeaders = false;
                                        fieldValueBuffer.reset();
                                        break;
                                    }
                                }
                                inPart = false;
                                break;
                            }
                        }
                    } else if (inFieldData) {
                        int boundaryIdx = indexOfBoundary(chunk, pos, chunkLen, boundaryDelim);
                        if (boundaryIdx != -1) {
                            int endIdx = boundaryIdx;
                            if (endIdx > pos && chunk[endIdx-1] == '\n') {
                                endIdx--;
                                if (endIdx > pos && chunk[endIdx-1] == '\r') endIdx--;
                            }
                            fieldValueBuffer.write(chunk, pos, endIdx - pos);
                            String value = new String(fieldValueBuffer.toByteArray(), StandardCharsets.UTF_8);
                            if ("overwrite".equals(fieldName)) overwrite = "true".equals(value);
                            pos = boundaryIdx + boundaryDelim.length;
                            if (pos + 1 < chunkLen && chunk[pos] == '-' && chunk[pos + 1] == '-') {
                                finalBoundarySeen = true;
                                break;
                            }
                            if (pos < chunkLen && chunk[pos] == '\r') pos++;
                            if (pos < chunkLen && chunk[pos] == '\n') pos++;
                            inPart = false;
                        } else {
                            int safeLen = chunkLen - pos;
                            int keep = boundaryDelim.length + 4;
                            if (safeLen > keep) {
                                fieldValueBuffer.write(chunk, pos, safeLen - keep);
                                overlap = new byte[keep];
                                System.arraycopy(chunk, chunkLen - keep, overlap, 0, keep);
                            } else {
                                overlap = new byte[safeLen];
                                System.arraycopy(chunk, pos, overlap, 0, safeLen);
                            }
                            pos = chunkLen;
                        }
                    } else if (inFileData) {
                        int boundaryIdx = indexOfBoundary(chunk, pos, chunkLen, boundaryDelim);
                        if (boundaryIdx != -1) {
                            int endIdx = boundaryIdx;
                            if (endIdx > pos && chunk[endIdx-1] == '\n') {
                                endIdx--;
                                if (endIdx > pos && chunk[endIdx-1] == '\r') endIdx--;
                            }
                            bufferedOut.write(chunk, pos, endIdx - pos);
                            bufferedOut.flush();
                            bufferedOut.close();
                            bufferedOut = null;
                            fileOut = null;
                            pos = boundaryIdx + boundaryDelim.length;
                            if (pos + 1 < chunkLen && chunk[pos] == '-' && chunk[pos + 1] == '-') {
                                finalBoundarySeen = true;
                                break;
                            }
                            if (pos < chunkLen && chunk[pos] == '\r') pos++;
                            if (pos < chunkLen && chunk[pos] == '\n') pos++;
                            inPart = false;
                            inFileData = false;
                        } else {
                            int safeLen = chunkLen - pos;
                            // Keep enough trailing bytes to recognize a delimiter and its
                            // closing marker even when either is split across socket reads.
                            int keep = boundaryDelim.length + 4;
                            if (safeLen > keep) {
                                bufferedOut.write(chunk, pos, safeLen - keep);
                                overlap = new byte[keep];
                                System.arraycopy(chunk, chunkLen - keep, overlap, 0, keep);
                            } else {
                                overlap = new byte[safeLen];
                                System.arraycopy(chunk, pos, overlap, 0, safeLen);
                            }
                            pos = chunkLen;
                        }
                    }
                }
            }

            if (!finalBoundarySeen) {
                throw new EOFException("Upload ended before the multipart closing boundary was received");
            }
            totalRead = drainRemainingBody(input, totalRead, contentLength);
            if (totalRead != contentLength) throw new EOFException("Upload body length did not match Content-Length");
            if (finalName == null || stagingPath == null) throw new IOException("No file part found in upload");
            if (bufferedOut != null) {
                bufferedOut.flush();
                bufferedOut.close();
                bufferedOut = null;
                fileOut = null;
            }
            if (!storage.rename(stagingPath, finalName, overwrite)) {
                throw new IOException("Could not commit the completed upload file");
            }
            committed = true;
            return finalName;
        } finally {
            if (bufferedOut != null) try { bufferedOut.close(); } catch (IOException ignored) {}
            if (fileOut != null) try { fileOut.close(); } catch (IOException ignored) {}
            if (!committed && stagingPath != null) {
                try { storage.delete(stagingPath); } catch (Exception ignored) {}
            }
            if (normalUploadLockRef != null) {
                releaseNormalUploadLock(normalUploadLockKey, normalUploadLockRef);
            }
        }
    }

    private static String processChunksUpload(InputStream input, long contentLength,
                                              String boundary, StorageHelper storage,
                                              String basePath, String folderName) throws IOException {
        String folderPath = basePath + folderName;
        if (!storage.exists(folderPath)) throw new IOException("Upload session not found");
        ChunkedUploadManager.TempUploadFolder folder = new ChunkedUploadManager.TempUploadFolder(storage, folderPath);
        if (GlobalVars.rootUri != null) ensureTempLocation(folder.getFolderRelPath(), folder.getTotalSize());

        byte[] boundaryDelim = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        int bufferSize = Math.max(GlobalVars.bufferSizeKB * 1024, 4096);
        byte[] buffer = new byte[bufferSize];
        long totalRead = 0;
        boolean finalBoundarySeen = false;
        boolean inPart = false, inHeaders = true, inFileData = false;
        String currentChunkFile = null;
        byte[] completedChunkData = null;
        ByteArrayOutputStream chunkDataBuffer = null;
        ByteArrayOutputStream headerBuffer = new ByteArrayOutputStream();
        byte[] overlap = null;

        while (totalRead < contentLength && !finalBoundarySeen) {
            int toRead = (int) Math.min(buffer.length, contentLength - totalRead);
            int bytesRead = input.read(buffer, 0, toRead);
            if (bytesRead < 0) break;
            if (bytesRead == 0) continue;
            totalRead += bytesRead;

            byte[] chunk = buffer;
            int chunkLen = bytesRead;
            if (overlap != null) {
                chunk = new byte[overlap.length + bytesRead];
                System.arraycopy(overlap, 0, chunk, 0, overlap.length);
                System.arraycopy(buffer, 0, chunk, overlap.length, bytesRead);
                chunkLen = chunk.length;
                overlap = null;
            }

            int pos = 0;
            while (pos < chunkLen && !finalBoundarySeen) {
                if (!inPart) {
                    int idx = indexOfBoundary(chunk, pos, chunkLen, boundaryDelim);
                    if (idx != -1) {
                        pos = idx + boundaryDelim.length;
                        if (pos + 1 < chunkLen && chunk[pos] == '-' && chunk[pos + 1] == '-') {
                            finalBoundarySeen = true;
                            break;
                        }
                        if (pos < chunkLen && chunk[pos] == '\r') pos++;
                        if (pos < chunkLen && chunk[pos] == '\n') pos++;
                        inPart = true;
                        inHeaders = true;
                        inFileData = false;
                        headerBuffer.reset();
                    } else {
                        int keep = Math.min(boundaryDelim.length + 4, chunkLen - pos);
                        if (keep > 0) {
                            overlap = new byte[keep];
                            System.arraycopy(chunk, chunkLen - keep, overlap, 0, keep);
                        }
                        pos = chunkLen;
                    }
                } else if (inHeaders) {
                    while (pos < chunkLen) {
                        headerBuffer.write(chunk[pos++]);
                        if (headerBuffer.size() > 65536) throw new IOException("Part header too large");
                        byte[] hb = headerBuffer.toByteArray();
                        int len = hb.length;
                        if (len >= 4 && hb[len-4]=='\r' && hb[len-3]=='\n' && hb[len-2]=='\r' && hb[len-1]=='\n') {
                            String headers = new String(hb, 0, len - 4, StandardCharsets.ISO_8859_1);
                            String disposition = getHeaderValue(headers, "Content-Disposition");
                            String dispFilename = disposition == null ? null : getDispParam(disposition, "filename");
                            if (dispFilename == null || !dispFilename.matches("chunk_[0-9]{5}\\.dat")) {
                                throw new IOException("Invalid chunk multipart filename");
                            }
                            if (completedChunkData != null || chunkDataBuffer != null) {
                                throw new IOException("Only one chunk is allowed per request");
                            }
                            currentChunkFile = dispFilename;
                            chunkDataBuffer = new ByteArrayOutputStream((int) Math.min(ChunkedUploadManager.CHUNK_SIZE, 1024 * 1024));
                            inFileData = true;
                            inHeaders = false;
                            break;
                        }
                    }
                } else if (inFileData) {
                    int boundaryIdx = indexOfBoundary(chunk, pos, chunkLen, boundaryDelim);
                    if (boundaryIdx != -1) {
                        int endIdx = boundaryIdx;
                        if (endIdx > pos && chunk[endIdx - 1] == '\n') {
                            endIdx--;
                            if (endIdx > pos && chunk[endIdx - 1] == '\r') endIdx--;
                        }
                        chunkDataBuffer.write(chunk, pos, endIdx - pos);
                        completedChunkData = chunkDataBuffer.toByteArray();
                        chunkDataBuffer = null;
                        pos = boundaryIdx + boundaryDelim.length;
                        if (pos + 1 < chunkLen && chunk[pos] == '-' && chunk[pos + 1] == '-') {
                            finalBoundarySeen = true;
                            break;
                        }
                        if (pos < chunkLen && chunk[pos] == '\r') pos++;
                        if (pos < chunkLen && chunk[pos] == '\n') pos++;
                        inPart = false;
                        inFileData = false;
                    } else {
                        int safeLen = chunkLen - pos;
                        int keep = boundaryDelim.length + 4;
                        if (safeLen > keep) {
                            chunkDataBuffer.write(chunk, pos, safeLen - keep);
                            overlap = new byte[keep];
                            System.arraycopy(chunk, chunkLen - keep, overlap, 0, keep);
                        } else {
                            overlap = new byte[safeLen];
                            System.arraycopy(chunk, pos, overlap, 0, safeLen);
                        }
                        pos = chunkLen;
                    }
                }
            }
        }

        if (!finalBoundarySeen) throw new EOFException("Chunk request ended before the multipart closing boundary was received");
        totalRead = drainRemainingBody(input, totalRead, contentLength);
        if (totalRead != contentLength) throw new EOFException("Chunk request body length did not match Content-Length");
        if (currentChunkFile == null || completedChunkData == null) throw new IOException("No complete chunk part was received");

        int index = chunkIndexFromName(currentChunkFile);
        int totalChunks = folder.getTotalChunks();
        if (index < 0 || index >= totalChunks) throw new IOException("Chunk index is outside this upload session");
        long expectedSize = index < totalChunks - 1
                ? ChunkedUploadManager.CHUNK_SIZE
                : folder.getTotalSize() - (long) (totalChunks - 1) * ChunkedUploadManager.CHUNK_SIZE;
        if (expectedSize <= 0 || completedChunkData.length != expectedSize) {
            throw new IOException("Chunk " + index + " has an invalid size: expected " + expectedSize
                    + " bytes, received " + completedChunkData.length);
        }

        writeChunkAtomically(currentChunkFile, folder, completedChunkData, storage);
        return "__INCOMPLETE__";
    }

    private static long drainRemainingBody(InputStream input, long alreadyRead, long contentLength) throws IOException {
        long total = alreadyRead;
        byte[] drain = new byte[8192];
        while (total < contentLength) {
            int count = input.read(drain, 0, (int) Math.min(drain.length, contentLength - total));
            if (count < 0) throw new EOFException("Request body ended before Content-Length bytes arrived");
            if (count == 0) continue;
            total += count;
        }
        return total;
    }

    private static void writeChunkAtomically(String chunkFileName,
                                             ChunkedUploadManager.TempUploadFolder folder,
                                             byte[] data, StorageHelper storage) throws IOException {
        int index = chunkIndexFromName(chunkFileName);
        if (index < 0 || index >= folder.getTotalChunks()) throw new IOException("Invalid chunk filename");
        String cleanName = String.format(Locale.US, "chunk_%05d.dat", index);
        // Chunk requests for one content folder are serialized by the stable
        // content-key lock in handlePost(), so a deterministic .part name is safe.
        String partName = cleanName + ".part";
        String folderRelPath = folder.getFolderRelPath();

        if (GlobalVars.rootUri != null) {
            File tempRoot = getTempChunkRootForFolder(folderRelPath);
            if (tempRoot == null) throw new IOException("No temporary storage location available for chunks");
            File chunkDir = StorageHelper.resolveSafely(tempRoot.getAbsolutePath(), folderRelPath);
            if (!chunkDir.exists() && !chunkDir.mkdirs() && !chunkDir.isDirectory()) {
                throw new IOException("Cannot create temporary chunk directory");
            }
            File partFile = new File(chunkDir, partName);
            File finalFile = new File(chunkDir, cleanName);
            try {
                if (partFile.exists() && !partFile.delete()) {
                    throw new IOException("Cannot remove previous incomplete chunk staging file");
                }
                try (FileOutputStream out = new FileOutputStream(partFile, false)) {
                    out.write(data);
                    out.flush();
                    out.getFD().sync();
                }
                if (!partFile.renameTo(finalFile)) {
                    if (finalFile.exists() && !finalFile.delete()) throw new IOException("Cannot replace previous chunk");
                    if (!partFile.renameTo(finalFile)) throw new IOException("Could not commit completed chunk");
                }
            } finally {
                if (partFile.exists()) partFile.delete();
            }
        } else {
            String partPath = folderRelPath + "/" + partName;
            try {
                storage.deleteForced(partPath);
                try (OutputStream out = storage.openOutputStream(partPath, "application/octet-stream")) {
                    out.write(data);
                    out.flush();
                    if (out instanceof FileOutputStream) ((FileOutputStream) out).getFD().sync();
                }
                if (!storage.rename(partPath, cleanName, true)) throw new IOException("Could not commit completed chunk");
            } finally {
                try { storage.delete(partPath); } catch (Exception ignored) {}
            }
        }
    }

    public static String sha256Hex(byte[] data) {
        if (data == null) return "";
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) hex.append(String.format(Locale.US, "%02x", value & 0xff));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            return "";
        }
    }

    public static String handleFinalize(String basePath, String folderName, StorageHelper storage, boolean overwrite) throws IOException {
        String folderPath = basePath + folderName;
        if (!storage.exists(folderPath)) {
            throw new IOException("Upload folder not found");
        }

        TokenLockRef lockRef = acquireTokenLock(folderName);
        lockRef.lock.lock();
        try {
            ChunkedUploadManager.TempUploadFolder folder = new ChunkedUploadManager.TempUploadFolder(storage, folderPath);

            if (!folder.allChunksOnDisk()) {
                List<Integer> missing = getMissingChunks(folder);
                StringBuilder needed = new StringBuilder();
                for (int i = 0; i < missing.size(); i++) {
                    if (i > 0) needed.append(",");
                    needed.append(missing.get(i));
                }
                // Do not schedule deletion. The manifest and completed chunks remain
                // available for a later retry, including after long pauses or reboots.
                throw new IOException("MISSING:" + needed.toString());
            }

            String safeName = folder.getOriginalName();
            String finalName = resolveFileName(storage, basePath, safeName, overwrite);
            ChunkedUploadManager mgr = new ChunkedUploadManager(storage, basePath);
            mgr.reassemble(folder, finalName, overwrite);
            return "COMPLETE";
        } finally {
            releaseTokenLock(folderName, lockRef);
        }
    }

    private static List<Integer> getMissingChunks(ChunkedUploadManager.TempUploadFolder folder) {
        List<Integer> missing = new ArrayList<>();
        int total = folder.getTotalChunks();
        long totalSize = folder.getTotalSize();
        File chunkDir;
        try {
            if (GlobalVars.rootUri != null) {
                File tempRoot = getTempChunkRootForFolder(folder.getFolderRelPath());
                if (tempRoot == null) {
                    for (int i = 0; i < total; i++) missing.add(i);
                    return missing;
                }
                chunkDir = StorageHelper.resolveSafely(tempRoot.getAbsolutePath(), folder.getFolderRelPath());
            } else {
                chunkDir = StorageHelper.resolveSafely(GlobalVars.legacyPath, folder.getFolderRelPath());
            }
        } catch (IOException e) {
            for (int i = 0; i < total; i++) missing.add(i);
            return missing;
        }
        if (!chunkDir.exists()) {
            for (int i = 0; i < total; i++) missing.add(i);
            return missing;
        }
        for (int i = 0; i < total; i++) {
            long expected = (i < total - 1) ? ChunkedUploadManager.CHUNK_SIZE : (totalSize - (long)(total - 1) * ChunkedUploadManager.CHUNK_SIZE);
            String chunkFile = String.format("chunk_%05d.dat", i);
            File f = new File(chunkDir, chunkFile);
            if (!f.exists() || f.length() != expected) {
                missing.add(i);
            }
        }
        return missing;
    }

    // No automatic upload expiry is used. Partial manifests/chunks are retained until
    // successful reassembly or explicit user/storage removal.

    public static void ensureTempLocationForFolder(String folderRelPath, long totalFileSize) throws IOException {
        ensureTempLocation(folderRelPath, totalFileSize);
    }

    private static void ensureTempLocation(String folderRelPath, long totalFileSize) throws IOException {
        synchronized (activeTempFolders) {
            if (activeTempFolders.containsKey(folderRelPath)) return;
            File tempRoot = loadOrSelectTempRoot(folderRelPath, totalFileSize);
            if (tempRoot == null) throw new IOException("No suitable storage with enough free space");
            activeTempFolders.put(folderRelPath, tempRoot);
            saveTempLocationMapping(folderRelPath, tempRoot.getAbsolutePath(), totalFileSize);
        }
    }

    public static File getTempChunkRootForFolder(String folderRelPath) {
        synchronized (activeTempFolders) {
            File cached = activeTempFolders.get(folderRelPath);
            if (cached != null) return cached;
        }
        File persistent = loadTempLocationMapping(folderRelPath);
        if (persistent != null) {
            synchronized (activeTempFolders) {
                activeTempFolders.put(folderRelPath, persistent);
            }
        }
        return persistent;
    }

    /**
     * Moves a SAF-backed chunk directory and its chunk_temp_location.json key
     * when a legacy random-named upload folder is migrated to its stable
     * content-derived folder name. The directory is renamed on the same temp
     * volume; it is never copied or re-created, so completed chunks are retained.
     * Legacy filesystem storage needs no separate mapping because its chunks
     * move together with the manifest directory through StorageHelper.rename().
     */
    public static boolean migrateTempLocationMapping(String oldFolderRelPath,
                                                     String newFolderRelPath,
                                                     long totalFileSize) {
        if (oldFolderRelPath == null || newFolderRelPath == null) return false;
        if (oldFolderRelPath.equals(newFolderRelPath)) return true;
        if (GlobalVars.rootUri == null) return true;

        File tempRoot = getTempChunkRootForFolder(oldFolderRelPath);
        if (tempRoot == null) {
            // No prior SAF mapping means there is no known separate chunk root.
            // The caller can still migrate the manifest folder safely.
            return true;
        }

        File oldChunkDir;
        File newChunkDir;
        try {
            oldChunkDir = StorageHelper.resolveSafely(tempRoot.getAbsolutePath(), oldFolderRelPath);
            newChunkDir = StorageHelper.resolveSafely(tempRoot.getAbsolutePath(), newFolderRelPath);
        } catch (IOException e) {
            AppLogger.log(TAG, "Could not resolve chunk folder paths during content-key migration", e);
            return false;
        }

        boolean movedChunkDirectory = false;
        if (oldChunkDir.exists()) {
            if (newChunkDir.exists()) {
                // Do not merge two distinct content roots or overwrite any chunks.
                // Keep the old path intact rather than risk losing resumable data.
                AppLogger.log(TAG, "Stable chunk directory already exists; refusing unsafe migration");
                return false;
            }
            File parent = newChunkDir.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
                return false;
            }
            if (!oldChunkDir.renameTo(newChunkDir)) {
                AppLogger.log(TAG, "Could not rename SAF chunk directory; preserving legacy folder");
                return false;
            }
            movedChunkDirectory = true;
        }

        boolean mappingWritten = false;
        synchronized (tempLock) {
            try {
                File jsonFile = getTempLocationFile();
                JSONObject root;
                if (jsonFile.exists()) {
                    String content;
                    try (FileInputStream fis = new FileInputStream(jsonFile)) {
                        content = new String(readAll(fis), StandardCharsets.UTF_8);
                    }
                    root = new JSONObject(content);
                } else {
                    root = new JSONObject();
                }

                JSONObject entry = root.optJSONObject(oldFolderRelPath);
                if (root.has(newFolderRelPath) && entry != null) {
                    throw new IOException("A temp-location mapping already exists for the stable content folder");
                }
                if (entry == null) {
                    entry = new JSONObject();
                    entry.put("path", tempRoot.getAbsolutePath());
                    entry.put("totalSize", totalFileSize);
                }
                root.put(newFolderRelPath, entry);
                root.remove(oldFolderRelPath);
                mappingWritten = writeTempLocationMappingAtomically(jsonFile, root);
            } catch (Exception e) {
                AppLogger.log(TAG, "Failed to migrate chunk_temp_location.json entry", e);
                mappingWritten = false;
            }
        }

        if (!mappingWritten) {
            if (movedChunkDirectory) newChunkDir.renameTo(oldChunkDir);
            return false;
        }

        synchronized (activeTempFolders) {
            activeTempFolders.remove(oldFolderRelPath);
            activeTempFolders.put(newFolderRelPath, tempRoot);
        }
        return true;
    }

    private static boolean writeTempLocationMappingAtomically(File destination, JSONObject root) {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) return false;
        File temporary = new File(parent, destination.getName() + ".tmp");
        File backup = new File(parent, destination.getName() + ".bak");
        try {
            try (FileOutputStream fos = new FileOutputStream(temporary, false)) {
                fos.write(root.toString().getBytes(StandardCharsets.UTF_8));
                fos.flush();
                fos.getFD().sync();
            }
            if (backup.exists() && !backup.delete()) return false;
            boolean hadOriginal = destination.exists();
            if (hadOriginal && !destination.renameTo(backup)) return false;
            if (!temporary.renameTo(destination)) {
                if (hadOriginal) backup.renameTo(destination);
                return false;
            }
            if (backup.exists()) backup.delete();
            return true;
        } catch (IOException e) {
            AppLogger.log(TAG, "Atomic temp-location mapping write failed", e);
            if (backup.exists() && !destination.exists()) backup.renameTo(destination);
            return false;
        } finally {
            if (temporary.exists()) temporary.delete();
        }
    }

    private static File loadOrSelectTempRoot(String folderRelPath, long totalFileSize) {
        File existing = loadTempLocationMapping(folderRelPath);
        if (existing != null && existing.exists() && existing.canWrite()) {
            return existing;
        }
        return StorageHelper.selectBestTempStorage(totalFileSize * 2);
    }

    private static File getTempLocationFile() {
        File dir = new File(Environment.getExternalStorageDirectory(), "Web Server");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, TEMP_LOCATION_FILE);
    }

    private static void saveTempLocationMapping(String folderRelPath, String tempRootPath, long totalSize) {
        synchronized (tempLock) {
            try {
                File jsonFile = getTempLocationFile();
                JSONObject root;
                if (jsonFile.exists()) {
                    String content;
                    try (FileInputStream fis = new FileInputStream(jsonFile)) {
                        content = new String(readAll(fis), StandardCharsets.UTF_8);
                    }
                    root = new JSONObject(content);
                } else {
                    root = new JSONObject();
                }
                JSONObject entry = new JSONObject();
                entry.put("path", tempRootPath);
                entry.put("totalSize", totalSize);
                root.put(folderRelPath, entry);
                try (FileOutputStream fos = new FileOutputStream(jsonFile)) {
                    fos.write(root.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                AppLogger.log("UploadHandler", "Failed to save temp location mapping", e);
            }
        }
    }

    private static File loadTempLocationMapping(String folderRelPath) {
        synchronized (tempLock) {
            try {
                File jsonFile = getTempLocationFile();
                if (!jsonFile.exists()) return null;
                String content;
                try (FileInputStream fis = new FileInputStream(jsonFile)) {
                    content = new String(readAll(fis), StandardCharsets.UTF_8);
                }
                JSONObject root = new JSONObject(content);
                if (!root.has(folderRelPath)) return null;
                JSONObject entry = root.getJSONObject(folderRelPath);
                String path = entry.getString("path");
                File dir = new File(path);
                if (dir.exists() && dir.canWrite()) {
                    return dir;
                }
            } catch (Exception e) {
                AppLogger.log("UploadHandler", "Failed to load temp location mapping", e);
            }
        }
        return null;
    }

    public static void removeTempLocationMapping(String folderRelPath) {
        synchronized (activeTempFolders) {
            activeTempFolders.remove(folderRelPath);
        }
        synchronized (tempLock) {
            try {
                File jsonFile = getTempLocationFile();
                if (!jsonFile.exists()) return;
                String content;
                try (FileInputStream fis = new FileInputStream(jsonFile)) {
                    content = new String(readAll(fis), StandardCharsets.UTF_8);
                }
                JSONObject root = new JSONObject(content);
                root.remove(folderRelPath);
                try (FileOutputStream fos = new FileOutputStream(jsonFile)) {
                    fos.write(root.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                AppLogger.log("UploadHandler", "Failed to remove temp location mapping", e);
            }
        }
    }

    private static byte[] readAll(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
        return baos.toByteArray();
    }

    private static int chunkIndexFromName(String name) {
        if (name == null || !name.startsWith("chunk_") || !name.endsWith(".dat")) return -1;
        try { return Integer.parseInt(name.substring(6, 11)); } catch (Exception e) { return -1; }
    }

    public static String resolveFileName(StorageHelper storage, String basePath, String desiredName, boolean overwrite) throws IOException {
        String fullPath = basePath + desiredName;
        if (!storage.exists(fullPath)) return desiredName;
        if (overwrite) {
            return desiredName;
        }
        int dot = desiredName.lastIndexOf('.');
        String base = dot > 0 ? desiredName.substring(0, dot) : desiredName;
        String ext = dot > 0 ? desiredName.substring(dot) : "";
        int num = 1;
        String newName;
        do {
            newName = base + " " + num + ext;
            if (!storage.exists(basePath + newName)) return newName;
            num++;
        } while (num <= 10);
        throw new IOException("Cannot find a non-existing filename for " + desiredName + " after 10 attempts");
    }

    private static String extractBoundary(String contentType) {
        if (contentType == null) return null;
        for (String part : contentType.split(";")) {
            String t = part.trim();
            if (t.toLowerCase().startsWith("boundary=")) {
                String b = t.substring(9);
                if (b.startsWith("\"") && b.endsWith("\"")) b = b.substring(1, b.length()-1);
                return b;
            }
        }
        return null;
    }

    private static String getHeaderValue(String headers, String headerName) {
        for (String line : headers.split("\r\n")) {
            if (line.toLowerCase().startsWith(headerName.toLowerCase() + ":"))
                return line.substring(headerName.length()+1).trim();
        }
        return null;
    }

    private static String getDispParam(String disposition, String param) {
        for (String part : disposition.split(";")) {
            String t = part.trim();
            if (t.startsWith(param + "=")) {
                String val = t.substring(param.length()+1);
                if (val.startsWith("\"") && val.endsWith("\"")) val = val.substring(1, val.length()-1);
                return val;
            }
        }
        return null;
    }

    private static String sanitizeFilename(String name) {
        StringBuilder sb = new StringBuilder();
        for (char c : name.toCharArray())
            sb.append((c < 32 || c == 127 || c == '\\' || c == '/' || c == ':' || c == '*' ||
                       c == '?' || c == '"' || c == '<' || c == '>' || c == '|') ? '_' : c);
        String s = sb.toString();
        if (s.length() > 200) s = s.substring(0, 200);
        return s.isEmpty() ? "uploaded_file" : s;
    }

    private static int indexOfBoundary(byte[] buf, int off, int len, byte[] boundary) {
        // Do not accept a delimiter until its two-byte suffix is also available.
        // For a closing part this is "--"; for another part it is CRLF. Without
        // this check a socket read ending immediately after the boundary token can
        // make the parser leave file-data state before the suffix arrives.
        for (int i = off; i <= len - boundary.length - 2; i++) {
            boolean match = true;
            for (int j = 0; j < boundary.length; j++) {
                if (buf[i + j] != boundary[j]) { match = false; break; }
            }
            if (match) {
                boolean lineStart = (i == 0) || (i >= 1 && buf[i-1] == '\n') || (i >= 2 && buf[i-2] == '\r' && buf[i-1] == '\n');
                int suffix = i + boundary.length;
                boolean validSuffix = (buf[suffix] == '-' && buf[suffix + 1] == '-')
                        || (buf[suffix] == '\r' && buf[suffix + 1] == '\n');
                if (lineStart && validSuffix) return i;
            }
        }
        return -1;
    }

    private static int indexOf(byte[] buf, int off, int len, byte[] pat) {
        if (pat.length == 0) return off;
        int end = len - pat.length;
        for (int i = off; i <= end; i++) {
            boolean match = true;
            for (int j = 0; j < pat.length; j++)
                if (buf[i + j] != pat[j]) { match = false; break; }
            if (match) return i;
        }
        return -1;
    }

    private static String sanitizePath(String path) {
        if (path == null) return "";
        String[] parts = path.split("/");
        List<String> clean = new ArrayList<>();
        for (String p : parts) {
            if (p.equals("..")) { if (!clean.isEmpty()) clean.remove(clean.size()-1); }
            else if (!p.equals(".") && !p.isEmpty()) clean.add(p);
        }
        return String.join("/", clean);
    }
}