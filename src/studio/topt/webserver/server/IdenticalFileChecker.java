package studio.topt.webserver.server;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.storage.StorageHelper;
import studio.topt.webserver.storage.StorageItem;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class IdenticalFileChecker {

    // Public: this is the same 10 MB cutoff ServerHandler uses to bound the
    // preflight request body it reads before calling checkIdenticalBySamples().
    public static final long SMALL_FILE_THRESHOLD = 10_485_760L;
    private static final long FIXED_SLICE_SIZE       = 1_048_576L;    // 1 MB
    private static final String HASH_ALGORITHM = "SHA-256";

    private final StorageHelper storage;
    private final String directoryPath;

    public IdenticalFileChecker(StorageHelper storage, String directoryPath) {
        this.storage = storage;
        this.directoryPath = directoryPath.endsWith("/") ? directoryPath : directoryPath + "/";
    }

    /**
     * New server‑side check using received sample bytes (or full file bytes).
     *
     * @param sampleBytes  the raw bytes received from the client
     * @param totalSize    the total file size declared by the client
     * @param isFullFile   true if sampleBytes is the entire file; false if it's a 3‑slice sample
     * @return matching filename or null
     */
    public String checkIdenticalBySamples(byte[] sampleBytes, long totalSize, boolean isFullFile) {
        if (sampleBytes == null || sampleBytes.length == 0 || totalSize <= 0) return null;
        String receivedHash = bytesToHex(hashBytes(sampleBytes));

        try {
            for (StorageItem item : storage.listDirectory(directoryPath)) {
                if (item.isDirectory) continue;
                if (item.size != totalSize) continue;
                String existingHash;
                if (isFullFile) {
                    existingHash = computeFullFileHash(item.name);
                } else {
                    existingHash = computeFixedThreeSliceHash(item.name);
                }
                if (existingHash != null && receivedHash.equals(existingHash)) {
                    return item.name;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String computeFullFileHash(String fileName) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] buf = new byte[Math.max(GlobalVars.bufferSizeKB * 1024, 4096)];
            try (InputStream is = storage.openInputStream(directoryPath + fileName)) {
                int n;
                while ((n = is.read(buf)) != -1) {
                    digest.update(buf, 0, n);
                }
            }
            return bytesToHex(digest.digest());
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Computes a SHA‑256 hash from three fixed 1 MB slices of the file.
     * Used when the client sent a 3‑slice sample (files > 10 MB).
     */
    private String computeFixedThreeSliceHash(String fileName) {
        long fileSize = storage.length(directoryPath + fileName);
        if (fileSize <= 0) return null;

        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance(HASH_ALGORITHM);
        } catch (NoSuchAlgorithmException e) {
            return null;
        }

        byte[] buf = new byte[Math.max(GlobalVars.bufferSizeKB * 1024, 4096)];

        // Three fixed offsets: head, middle, tail
        long[] offsets = new long[3];
        offsets[0] = 0;                                                          // head
        offsets[1] = Math.max(0, fileSize / 2 - FIXED_SLICE_SIZE / 2);          // middle
        offsets[2] = fileSize - FIXED_SLICE_SIZE;                               // tail

        for (long offset : offsets) {
            if (offset < 0) offset = 0;
            if (offset + FIXED_SLICE_SIZE > fileSize) {
                // read whatever remains (should only happen for very small files,
                // but this function is only called for >10MB files, so not really)
                continue;
            }
            readSliceAt(storage, directoryPath + fileName, offset, FIXED_SLICE_SIZE, digest, buf);
        }

        return bytesToHex(digest.digest());
    }

    private void readSliceAt(StorageHelper storage, String relPath, long offset, long size,
                             MessageDigest digest, byte[] buf) {
        File realFile = resolveRealFile(relPath);
        if (realFile != null && realFile.exists()) {
            try (RandomAccessFile raf = new RandomAccessFile(realFile, "r")) {
                raf.seek(offset);
                long remaining = size;
                while (remaining > 0) {
                    int chunk = (int) Math.min(buf.length, remaining);
                    int r = raf.read(buf, 0, chunk);
                    if (r == -1) break;
                    digest.update(buf, 0, r);
                    remaining -= r;
                }
            } catch (Exception ignored) {}
        } else {
            try (InputStream is = storage.openInputStream(relPath)) {
                skipFully(is, offset, buf);
                long remaining = size;
                while (remaining > 0) {
                    int r = is.read(buf, 0, (int) Math.min(buf.length, remaining));
                    if (r == -1) break;
                    digest.update(buf, 0, r);
                    remaining -= r;
                }
            } catch (Exception ignored) {}
        }
    }

    private File resolveRealFile(String relPath) {
        try {
            if (GlobalVars.legacyPath != null) {
                return StorageHelper.resolveSafely(GlobalVars.legacyPath, relPath);
            }
            String realBase = storage.getRealPath();
            if (realBase != null) {
                return StorageHelper.resolveSafely(realBase, relPath);
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static void skipFully(InputStream is, long toSkip, byte[] buffer) throws IOException {
        long remaining = toSkip;
        while (remaining > 0) {
            int toRead = (int) Math.min(buffer.length, remaining);
            int r = is.read(buffer, 0, toRead);
            if (r == -1) throw new EOFException("Unexpected end of stream while skipping");
            remaining -= r;
        }
    }

    private static byte[] hashBytes(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            digest.update(data);
            return digest.digest();
        } catch (NoSuchAlgorithmException e) {
            return new byte[0];
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}