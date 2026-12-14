package studio.topt.webserver.server;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.R;
import studio.topt.webserver.storage.StorageHelper;
import studio.topt.webserver.storage.StorageItem;
import studio.topt.webserver.util.AppLogger;
import studio.topt.webserver.util.UrlUtils;
import studio.topt.webserver.web.WebUiHtml;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class ServerHandler implements Runnable {
    private OutputStream rawOut;
    private Socket toClient;
    private final Server owner;

    private boolean requestAuthenticated = false;
    private long requestAuthRemainingSeconds = 0L;
    private boolean lastExtractTruncated = false;

    private static final int MAX_JSON_ITEMS = 1000;

    // Upload lock: serializes transfers for the same stable content identity
    private static final ConcurrentHashMap<String, String> activeUploadLocks = new ConcurrentHashMap<>();
    private static final Object ARCHIVE_PDF_CACHE_LOCK = new Object();

    public ServerHandler(Socket socket, Server owner) {
        this.toClient = socket;
        this.owner = owner;
        try { this.toClient.setSoTimeout(900000); } catch (Exception ignored) {}
    }

    @Override
    public void run() {
        try {
            this.rawOut = this.toClient.getOutputStream();
            try { handleRequest(); } catch (SocketException e) {
            } catch (Exception e) {
                AppLogger.log("WebServer", "Unhandled exception", e);
                try { sendJsonError("Internal error: " + e.getMessage()); } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            AppLogger.log("WebServer", "Fatal error", e);
        } finally {
            owner.removeClient(this.toClient);
            try { this.toClient.close(); } catch (IOException ignored) {}
        }
    }

    private static String cleanPath(String fullPath) {
        if (fullPath == null) return "";
        int qIdx = fullPath.indexOf('?');
        String pathOnly = (qIdx == -1) ? fullPath : fullPath.substring(0, qIdx);
        pathOnly = Uri.decode(pathOnly);
        pathOnly = pathOnly.replaceAll("/+", "/");
        if (pathOnly.startsWith("/")) pathOnly = pathOnly.substring(1);
        if (pathOnly.endsWith("/") && pathOnly.length() > 1) pathOnly = pathOnly.substring(0, pathOnly.length() - 1);
        return pathOnly;
    }

    private static String cleanPathKeepTrailing(String fullPath) {
        if (fullPath == null) return "";
        int qIdx = fullPath.indexOf('?');
        String pathOnly = (qIdx == -1) ? fullPath : fullPath.substring(0, qIdx);
        pathOnly = Uri.decode(pathOnly);
        boolean hadTrailing = pathOnly.endsWith("/");
        pathOnly = pathOnly.replaceAll("/+", "/");
        if (pathOnly.startsWith("/")) pathOnly = pathOnly.substring(1);
        if (hadTrailing && !pathOnly.endsWith("/")) pathOnly += "/";
        if (pathOnly.equals("/")) pathOnly = "";
        return pathOnly;
    }

    private static String getParentRelativePath(String relPath) {
        if (relPath == null || relPath.isEmpty() || relPath.equals("/")) return "";
        if (relPath.endsWith("/")) relPath = relPath.substring(0, relPath.length() - 1);
        int lastSlash = relPath.lastIndexOf('/');
        return lastSlash <= 0 ? "" : relPath.substring(0, lastSlash);
    }

    private static boolean isRootPath(String relPath) {
        return relPath == null || relPath.isEmpty() || relPath.equals("/");
    }

    private String extractBasePath(String fullPath) {
        if (fullPath == null) return "";
        String pathOnly = fullPath.contains("?") ? fullPath.substring(0, fullPath.indexOf("?")) : fullPath;
        pathOnly = Uri.decode(pathOnly);
        if (pathOnly.startsWith("/")) pathOnly = pathOnly.substring(1);
        if (!pathOnly.isEmpty() && !pathOnly.endsWith("/")) pathOnly += "/";
        return pathOnly;
    }

    private void handleRequest() throws IOException {
        InputStream rawIn = new BufferedInputStream(this.toClient.getInputStream());
        ByteArrayOutputStream headerBuf = new ByteArrayOutputStream();
        int totalHeaderBytes = 0;
        while (totalHeaderBytes < 65536) {
            int b = rawIn.read();
            if (b == -1) break;
            headerBuf.write(b);
            totalHeaderBytes++;
            byte[] arr = headerBuf.toByteArray();
            int len = arr.length;
            if (len >= 4 && arr[len-4]=='\r' && arr[len-3]=='\n' && arr[len-2]=='\r' && arr[len-1]=='\n') break;
            if (len >= 2 && arr[len-2]=='\n' && arr[len-1]=='\n') break;
        }
        if (totalHeaderBytes >= 65536) throw new IOException("Header too large");

        byte[] headerBytes = headerBuf.toByteArray();
        String headerStr = new String(headerBytes, "ISO-8859-1");
        String[] lines = headerStr.split("\\r?\\n");
        String method = "GET";
        String requestedPath = "";
        long contentLength = 0;
        String contentType = "";
        String authHeader = null;
        String cookieHeader = null;
        String rangeHeader = null;
        String hostHeader = null;

        if (lines.length > 0) {
            String[] parts = lines[0].split(" ");
            if (parts.length >= 2) {
                method = parts[0];
                requestedPath = parts[1].replaceAll("[/]+", "/");
            }
        }
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            String lower = line.toLowerCase();
            if (lower.startsWith("content-length:")) {
                try { contentLength = Long.parseLong(line.substring(15).trim()); } catch (NumberFormatException ignored) {}
            } else if (lower.startsWith("content-type:")) {
                contentType = line.substring(13).trim();
            } else if (lower.startsWith("authorization:")) {
                authHeader = line.substring(14).trim();
            } else if (lower.startsWith("cookie:")) {
                cookieHeader = line.substring(7).trim();
            } else if (lower.startsWith("range:")) {
                rangeHeader = line.substring(6).trim();
            } else if (lower.startsWith("host:")) {
                hostHeader = line.substring(5).trim();
            }
        }

        boolean authRequired = AuthManager.isAuthRequired();
        String browserSessionToken = getCookieValue(cookieHeader, WebAuthSessionManager.COOKIE_NAME);
        boolean sessionAuthenticated = WebAuthSessionManager.isValid(browserSessionToken);
        requestAuthRemainingSeconds = sessionAuthenticated
                ? (WebAuthSessionManager.remainingMillis(browserSessionToken) + 999L) / 1000L : 0L;
        boolean basicAuthenticated = AuthManager.checkAuthorization(authHeader);
        boolean authOk = !authRequired || sessionAuthenticated || basicAuthenticated;
        requestAuthenticated = authRequired && authOk;

        // The favicon is decorative chrome the browser fetches automatically; serve it
        // straight from the app's own launcher icon (res/mipmap) with no auth prompt and
        // regardless of Host HTML mode, same as any other static site asset would be.
        if (method.equals("GET") && (requestedPath.equals("/favicon.ico") || requestedPath.startsWith("/favicon.ico?"))) {
            serveFavicon();
            return;
        }

        Map<String,String> query = parseQueryParams(requestedPath);

        // Browser unlock uses an HttpOnly, one-hour same-origin cookie. It is handled
        // before Host HTML/static routing so the custom sign-in modal never triggers
        // the browser's native HTTP Basic-auth popup.
        if ("POST".equals(method) && "auth-unlock".equals(query.get("action"))) {
            handleBrowserUnlock(rawIn, contentLength, contentType, authRequired);
            return;
        }
        if ("POST".equals(method) && "auth-lock".equals(query.get("action"))) {
            WebAuthSessionManager.revoke(browserSessionToken);
            sendAuthJsonResponse("{\"status\":\"ok\",\"authenticated\":false}",
                    WebAuthSessionManager.COOKIE_NAME + "=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict");
            return;
        }

        // Custom domains remain isolated static-site roots. Their file-manager API
        // is intentionally not redirected into the app's global storage directory.
        if (hostHeader != null) {
            CustomDomainManager.DomainEntry domainEntry = CustomDomainManager.match(GlobalVars.appContext, hostHeader);
            if (domainEntry != null) {
                StorageHelper domainStorage = new StorageHelper(GlobalVars.appContext, domainEntry.path);
                serveStaticSite(domainStorage, requestedPath, method, rangeHeader, authRequired, authOk);
                return;
            }
        }

        // Intentional product behavior: direct file/ZIP links are public once their
        // URL is known. Do not add a Basic-auth challenge on this fast path; the
        // owner explicitly relies on this sharing behavior. Keep it ahead of Host HTML
        // downloads continue to work when static website hosting is enabled.
        String downloadType = query.get("download");
        String itemName = query.get("path");
        if ("GET".equals(method) && itemName != null
                && ("file".equals(downloadType) || "zip".equals(downloadType))) {
            String dirPath = cleanPath(requestedPath);
            if (!dirPath.isEmpty() && !dirPath.endsWith("/")) dirPath += "/";
            String fullPath = dirPath + itemName;
            if ("file".equals(downloadType)) {
                serveFileDirectly(fullPath);
                return;
            }
            serveFolderAsZip(fullPath);
            return;
        }

        if (GlobalVars.hostHtmlEnabled) {
            if (isHostHtmlFileManagerApiRequest(method, query, contentType)) {
                // File-manager reads remain public. Only mutating methods require the
                // Secure Mode password and a valid one-hour browser session.
                boolean hostApiWrite = !"GET".equals(method) && !"HEAD".equals(method);
                if (hostApiWrite && !authRequired) {
                    sendJsonHttpError(403, "Forbidden",
                            "Set a username and password in Secure Mode to modify stored files.", null);
                    return;
                }
                if (hostApiWrite && !authOk) {
                    send401Json("Unlock Secure Mode to modify stored files");
                    return;
                }
                // Read-only metadata/list/archive calls and authenticated mutations
                // fall through to the shared API handlers.
            } else {
                serveStaticSite(new StorageHelper(GlobalVars.appContext), requestedPath, method, rangeHeader, authRequired, authOk);
                return;
            }
        }

        if (!authRequired && !method.equals("GET") && !method.equals("HEAD")) {
            sendJsonHttpError(403, "Forbidden",
                    "Write operations are disabled. Set a password to enable uploads.", null);
            return;
        }

        // ==============================================================
        //  SERVER-SIDE HASH PREFLIGHT (works on HTTP and HTTPS)
        // ==============================================================
        if (method.equals("POST") && contentLength > 0
                && !"chunk".equals(query.get("action"))
                && contentType != null
                && contentType.toLowerCase(Locale.US).startsWith("application/octet-stream")) {

            if (authRequired && !authOk) { send401Json("Authentication required"); return; }
            if (contentLength > IdenticalFileChecker.SMALL_FILE_THRESHOLD) {
                sendJsonError("Request body too large (max 10 MB)");
                return;
            }

            String fileName = query.get("name");
            long totalSize;
            long fileLastModified = 0L;
            try {
                totalSize = query.containsKey("size") ? Long.parseLong(query.get("size")) : 0L;
                fileLastModified = query.containsKey("modified") ? Long.parseLong(query.get("modified")) : 0L;
            } catch (NumberFormatException e) {
                sendJsonError("Invalid upload size or modification time");
                return;
            }
            String mode = query.get("mode");
            boolean overwrite = "true".equals(query.get("overwrite"));
            if (fileName == null || fileName.isEmpty() || totalSize <= 0) {
                sendJsonError("Missing file name or size");
                return;
            }

            byte[] bodyBytes;
            try {
                ByteArrayOutputStream bodyBuf = new ByteArrayOutputStream((int) Math.min(contentLength, 1024 * 1024));
                byte[] tmp = new byte[8192];
                long remaining = contentLength;
                while (remaining > 0) {
                    int r = rawIn.read(tmp, 0, (int) Math.min(tmp.length, remaining));
                    if (r == -1) break;
                    bodyBuf.write(tmp, 0, r);
                    remaining -= r;
                }
                bodyBytes = bodyBuf.toByteArray();
                if (remaining != 0) {
                    sendJsonError("Preflight request ended early; retry the upload");
                    return;
                }
            } catch (IOException e) {
                sendJsonError("Failed to read upload preflight: " + e.getMessage());
                return;
            }

            String relPath = extractBasePath(requestedPath);
            StorageHelper storage = new StorageHelper(GlobalVars.appContext);
            boolean isFullFile = bodyBytes.length == totalSize;
            IdenticalFileChecker checker = new IdenticalFileChecker(storage, relPath);
            String identicalName = checker.checkIdenticalBySamples(bodyBytes, totalSize, isFullFile);
            if (identicalName != null) {
                sendJsonStatus("identical", null);
                return;
            }

            // Do not delete an existing destination during preflight. Normal uploads
            // are staged and committed only after the complete multipart body arrives;
            // chunked uploads replace the destination only after successful finalization.
            if (DuplicateDetector.nameExists(storage, relPath, fileName) && !overwrite) {
                sendJsonDuplicate(fileName);
                return;
            }

            if (!"chunks".equals(mode)) {
                String json = "{\"token\":\"\",\"needed\":\"\",\"completed\":0,\"status\":\"ok\"}";
                writeJsonResponse(json);
                return;
            }

            int totalChunks = (int) ((totalSize + ChunkedUploadManager.CHUNK_SIZE - 1L) / ChunkedUploadManager.CHUNK_SIZE);
            // bodyBytes is the original custom sample: for large files it is the
            // concatenation of the first, middle and last 1 MiB slices; for small
            // files it is the complete file. Keep this exact SHA-256 as the stable
            // content identity used by identical-file detection and the chunk folder.
            String fingerprint = UploadHandler.sha256Hex(bodyBytes);
            if (fingerprint.length() != 64) {
                sendJsonError("Could not calculate the upload content fingerprint");
                return;
            }
            String contentFolderName = buildContentFolderName(fingerprint, totalSize);
            // Lock by content identity, not filename: identical content selected
            // from another device or under another name addresses the same folder.
            String lockKey = relPath + contentFolderName;
            String token = null;
            ChunkedUploadManager.TempUploadFolder folder = null;
            boolean lockedByDifferentUpload = false;
            boolean identityFolderConflict = false;

            // The folder name itself is deterministic: <sample SHA-256>_<file size>.
            // The existing token query parameter is retained as a transport contract,
            // but its value is this permanent content key, never a random session UUID.
            synchronized (activeUploadLocks) {
                String activeToken = activeUploadLocks.get(lockKey);
                if (activeToken != null) {
                    folder = loadMatchingUploadFolder(storage, relPath + activeToken,
                            totalSize, totalChunks, fingerprint);
                    if (folder != null) {
                        token = activeToken;
                    } else if (storage.exists(relPath + activeToken)) {
                        lockedByDifferentUpload = true;
                    } else {
                        activeUploadLocks.remove(lockKey, activeToken);
                    }
                }

                if (!lockedByDifferentUpload && folder == null) {
                    String stableFolderPath = relPath + contentFolderName;
                    folder = loadMatchingUploadFolder(storage, stableFolderPath,
                            totalSize, totalChunks, fingerprint);
                    if (folder != null) {
                        token = contentFolderName;
                    } else if (storage.exists(stableFolderPath)) {
                        // Never overwrite a folder if its manifest contradicts the
                        // content-derived name. Preserve it for manual recovery.
                        identityFolderConflict = true;
                    }
                }

                if (!lockedByDifferentUpload && !identityFolderConflict && folder == null) {
                    // Compatibility path: locate old UUID-named folders created by
                    // previous builds. Match using only size, chunk count and the
                    // same sample SHA-256; filename and lastModified are metadata only.
                    ChunkedUploadManager.TempUploadFolder legacy = findResumableUpload(
                            storage, relPath, totalSize, totalChunks, fingerprint);
                    if (legacy != null) {
                        ChunkedUploadManager.TempUploadFolder migrated = migrateLegacyUploadFolder(
                                storage, relPath, legacy, contentFolderName);
                        folder = migrated != null ? migrated : legacy;
                        token = uploadTokenFromFolder(folder.getFolderRelPath());
                    }
                }

                // Resume an existing content folder before applying the new-upload
                // free-space reservation; completed chunks already occupy storage.
                if (!lockedByDifferentUpload && !identityFolderConflict && folder == null) {
                    long freeSpace = getAvailableSpace(storage, relPath);
                    if (freeSpace >= 0 && freeSpace < (double) totalSize * 2.2d) {
                        sendJsonError("Not enough storage for a new chunked upload. Existing partial uploads, if any, are preserved.");
                        return;
                    }
                    token = contentFolderName;
                    ChunkedUploadManager manager = new ChunkedUploadManager(storage, relPath);
                    folder = manager.createTempFolder(contentFolderName, fileName, totalSize, totalChunks,
                            fileLastModified, fingerprint);
                    AppLogger.log("UploadHandler", "Created content folder " + contentFolderName
                            + " for " + fileName + " (" + totalSize + " bytes, " + totalChunks + " chunks)");
                }

                if (!lockedByDifferentUpload && !identityFolderConflict && folder != null && token != null) {
                    // The selected name is mutable metadata. Content identity remains
                    // unchanged when an identical file is selected under a new name.
                    folder.setOriginalName(fileName);
                    folder.setSampleFingerprint(fingerprint);
                    if (fileLastModified > 0) folder.setLastModified(fileLastModified);
                    String prior = activeUploadLocks.putIfAbsent(lockKey, token);
                    if (prior != null && !prior.equals(token)) lockedByDifferentUpload = true;
                }
            }

            if (identityFolderConflict) {
                sendJsonError("The content-identity folder exists but its manifest does not match. Existing upload data was preserved.");
                return;
            }
            if (lockedByDifferentUpload || folder == null || token == null) {
                sendJsonStatus("locked", "This content is already being uploaded. Retry the same file after the active transfer completes.");
                return;
            }

            if (GlobalVars.rootUri != null) {
                try {
                    UploadHandler.ensureTempLocationForFolder(folder.getFolderRelPath(), totalSize);
                } catch (IOException e) {
                    sendJsonError("Cannot restore temporary chunk storage: " + e.getMessage());
                    return;
                }
            }

            // Existing sessions already consumed their temporary-storage allocation.
            // Only ensure that the destination can hold the final reassembled file.
            long freeForFinalize = getAvailableSpace(storage, relPath);
            if (freeForFinalize >= 0 && freeForFinalize < (double) totalSize * 1.05d) {
                sendJsonError("Not enough free space to assemble the completed file yet. Saved chunks are preserved; free space and retry.");
                return;
            }

            if (folder.allChunksOnDisk()) {
                try {
                    String finalName = UploadHandler.resolveFileName(storage, relPath, folder.getOriginalName(), overwrite);
                    new ChunkedUploadManager(storage, relPath).reassemble(folder, finalName, overwrite);
                    activeUploadLocks.remove(lockKey, token);
                    sendJsonStatus("complete", null);
                    return;
                } catch (IOException e) {
                    AppLogger.log("UploadHandler", "Automatic recovery finalization failed for " + token, e);
                    sendJsonError("All chunks are present, but finalization failed: " + e.getMessage());
                    return;
                }
            }

            List<Integer> completedIndexes = folder.getCompletedChunks();
            Set<Integer> completedSet = new HashSet<>(completedIndexes);
            StringBuilder needed = new StringBuilder();
            for (int i = 0; i < folder.getTotalChunks(); i++) {
                if (!completedSet.contains(i)) {
                    if (needed.length() > 0) needed.append(',');
                    needed.append(i);
                }
            }
            String json = "{\"token\":\"" + token + "\",\"needed\":\"" + needed
                    + "\",\"completed\":" + completedIndexes.size() + ",\"status\":\"ok\"}";
            AppLogger.log("UploadHandler", "Resuming content folder " + token + " for " + fileName
                    + ": " + completedIndexes.size() + "/" + folder.getTotalChunks() + " chunks already complete");
            writeJsonResponse(json);
            return;
        }

        // ---------- Finalize ----------
        if (method.equals("POST") && "finalize".equals(query.get("action")) && query.get("token") != null) {
            if (authRequired && !authOk) { send401Json("Authentication required"); return; }
            String token = query.get("token");
            String basePath = cleanPath(requestedPath);
            if (!basePath.isEmpty() && !basePath.endsWith("/")) basePath += "/";
            boolean overwriteFinal = "true".equals(query.get("overwrite"));
            handleFinalize(token, basePath, overwriteFinal);
            return;
        }

        // ---------- Multipart / form actions ----------
        if (method.equals("POST") && contentLength > 0) {
            String ctLower = (contentType != null) ? contentType.toLowerCase() : "";

            if (ctLower.startsWith("multipart/form-data")) {
                if (authRequired && !authOk) { send401Json("Authentication required"); return; }

                String token = query.get("token");
                String newname = query.get("newname");
                String overwriteStr = query.get("overwrite");

                if (token != null && !token.isEmpty() && newname != null && !newname.isEmpty()) {
                    try {
                        StorageHelper st = new StorageHelper(GlobalVars.appContext);
                        String basePath = cleanPath(requestedPath);
                        if (!basePath.isEmpty() && !basePath.endsWith("/")) basePath += "/";
                        String folderPath = basePath + token;
                        if (st.exists(folderPath)) {
                            ChunkedUploadManager.TempUploadFolder folder =
                                new ChunkedUploadManager.TempUploadFolder(st, folderPath);
                            folder.setOriginalName(newname);
                        }
                    } catch (Exception ignored) {}
                }

                try {
                    String result = UploadHandler.handlePost(requestedPath, contentLength, contentType, rawIn, token,
                        "true".equals(overwriteStr));
                    if (token == null || token.isEmpty()) {
                        sendJsonStatus("ok", null);
                    } else {
                        if ("__INCOMPLETE__".equals(result)) {
                            sendJsonStatus("ok", null);
                        } else {
                            sendJsonStatus("complete", null);
                        }
                    }
                } catch (IOException e) {
                    sendJsonError("Upload error: " + e.getMessage());
                }
                return;
            }

            if (authRequired && !authOk) { send401Json("Authentication required"); return; }
            if (contentLength > 1_048_576) { sendJsonError("Request body too large"); return; }

            byte[] formBuf = new byte[(int)contentLength];
            long formTotal = 0;
            while (formTotal < contentLength) {
                int r = rawIn.read(formBuf, (int)formTotal, (int)(contentLength - formTotal));
                if (r == -1) break;
                formTotal += r;
            }
            String body = new String(formBuf, 0, (int)formTotal, StandardCharsets.UTF_8);
            Map<String, String> params;
            if (ctLower.startsWith("application/json")) {
                try {
                    JSONObject jsonBody = new JSONObject(body);
                    params = new HashMap<>();
                    java.util.Iterator<String> keys = jsonBody.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        Object value = jsonBody.opt(key);
                        params.put(key, value == null || value == JSONObject.NULL
                                ? null : String.valueOf(value));
                    }
                } catch (JSONException e) {
                    sendJsonHttpError(400, "Bad Request", "Invalid JSON action body", null);
                    return;
                }
            } else {
                params = parseFormData(body);
            }
            String act   = params.get("action");
            String name  = params.get("name");
            String newName = params.get("newname");
            boolean overwrite = "true".equals(params.get("overwrite"));

            StorageHelper storage2 = new StorageHelper(GlobalVars.appContext);
            String decodedFolder = cleanPath(requestedPath);
            if (!decodedFolder.isEmpty() && !decodedFolder.endsWith("/")) decodedFolder += "/";

            boolean success = false;
            String errorMsg = "";
            String archiveName = params.get("archive");
            String archivePath = (archiveName != null && !archiveName.isEmpty()) ? (decodedFolder + archiveName) : null;
            try {
                if (archivePath != null && name != null && "savearchivefile".equals(act)) {
                    String content = params.get("content");
                    if (content == null) {
                        errorMsg = "Missing content";
                    } else {
                        success = rewriteArchiveEntry(storage2, archivePath, name, content.getBytes(StandardCharsets.UTF_8), "save");
                        if (!success) errorMsg = "Archive save failed";
                    }
                } else if (archivePath != null && name != null && "deletearchiveentry".equals(act)) {
                    success = rewriteArchiveEntry(storage2, archivePath, name, null, "delete");
                    if (!success) errorMsg = "Archive delete failed";
                } else if (archivePath != null && name != null && newName != null && "renamearchiveentry".equals(act)) {
                    String cleanNewName = normalizeArchiveEntryName(newName);
                    if (cleanNewName.isEmpty() || cleanNewName.contains("..")) {
                        errorMsg = "Invalid name";
                    } else {
                        success = rewriteArchiveRename(storage2, archivePath, name, cleanNewName);
                        if (!success) errorMsg = "Archive rename failed";
                    }
                } else if (archivePath != null && name != null && "mkdirarchiveentry".equals(act)) {
                    String cleanName = normalizeArchiveEntryName(name);
                    if (cleanName.isEmpty() || cleanName.contains("..")) {
                        errorMsg = "Invalid folder name";
                    } else {
                        success = rewriteArchiveMkdir(storage2, archivePath, cleanName);
                        if (!success) errorMsg = "Archive folder create failed";
                    }
                } else if (archivePath != null && "extractarchive".equals(act)) {
                    String targetFolder = decodedFolder + baseNameNoExt(archiveName);
                    if (!overwrite && storage2.exists(targetFolder)) {
                        errorMsg = "A folder named \"" + baseNameNoExt(archiveName) + "\" already exists here";
                    } else {
                        try {
                            int count = extractArchiveToFolder(storage2, archivePath, targetFolder);
                            if (count == 0) {
                                errorMsg = "Nothing to extract";
                            } else if (lastExtractTruncated) {
                                // success is deliberately left false here so the generic ok/error
                                // dispatch below can't swallow this message - sendJsonStatus("ok", ...)
                                // is called directly so the truncation warning actually reaches the
                                // client instead of being silently replaced with a bare {"status":"ok"}.
                                sendJsonStatus("ok", "Extracted the first " + count + " files \u2014 this archive is larger than the " +
                                        count + "-file safety limit, so the rest were left in the zip");
                                return;
                            } else {
                                success = true;
                            }
                        } catch (Exception e) {
                            errorMsg = "Extract failed: " + e.getMessage();
                        }
                    }
                } else if ("delete".equals(act) && name != null) {
                    storage2.deleteForced(decodedFolder + name);
                    success = true;
                } else if ("rename".equals(act) && name != null && newName != null) {
                    String cleanNewName = UrlUtils.sanitizeFolderName(newName);
                    if (cleanNewName.isEmpty()) {
                        errorMsg = "Invalid folder name";
                    } else {
                        if (!overwrite && storage2.exists(decodedFolder + cleanNewName)) {
                            errorMsg = "EXISTS";
                        } else {
                            success = storage2.rename(decodedFolder + name, cleanNewName, overwrite);
                            if (!success) errorMsg = "Rename failed";
                        }
                    }
                } else if ("mkdir".equals(act) && name != null) {
                    String cleanName = UrlUtils.sanitizeFolderName(name);
                    if (cleanName.isEmpty()) {
                        errorMsg = "Invalid folder name";
                    } else {
                        success = storage2.mkdir(decodedFolder + cleanName);
                        if (!success) errorMsg = "Create folder failed";
                    }
                } else if ("mkfile".equals(act) && name != null) {
                    String cleanName = UrlUtils.sanitizeFolderName(name);
                    if (cleanName.isEmpty()) {
                        errorMsg = "Invalid file name";
                    } else {
                        String filePath = decodedFolder + cleanName;
                        if (storage2.exists(filePath)) {
                            errorMsg = "EXISTS";
                        } else {
                            try {
                                OutputStream out = storage2.openOutputStream(filePath, "text/plain");
                                out.close();
                                success = true;
                            } catch (IOException e) {
                                errorMsg = "Create file failed: " + e.getMessage();
                            }
                        }
                    }
                } else if ("savefile".equals(act) && name != null) {
                    String cleanName = UrlUtils.sanitizeFolderName(name);
                    String content = params.get("content");
                    if (cleanName.isEmpty()) {
                        errorMsg = "Invalid file name";
                    } else if (content == null) {
                        errorMsg = "Missing content";
                    } else {
                        String filePath = decodedFolder + cleanName;
                        try (OutputStream out = storage2.openOutputStream(filePath, "text/plain")) {
                            out.write(content.getBytes(StandardCharsets.UTF_8));
                            success = true;
                        } catch (IOException e) {
                            errorMsg = "Save failed: " + e.getMessage();
                        }
                    }
                }
            } catch (Exception e) { errorMsg = e.getMessage(); }

            if (errorMsg.equals("EXISTS")) { sendJsonDuplicate(newName != null ? newName : name); }
            else if (success) { sendJsonStatus("ok", null); }
            else { sendJsonError(errorMsg); }
            return;
        }

        // ---------- GET/HEAD requests: browsing and reading stay public ----------
        StorageHelper storage = new StorageHelper(GlobalVars.appContext);
        String relativePath = cleanPath(requestedPath);

        if ("1".equals(query.get("info"))) {
            if (!storage.exists(relativePath)) { serveError(); return; }
            sendJsonItemInfo(storage, relativePath);
            return;
        }

        if ("1".equals(query.get("json"))) {
            if (!storage.exists(relativePath)) { serveError(); return; }
            sendJsonDirectory(storage, relativePath, query);
            return;
        }

        if ("1".equals(query.get("archive"))) {
            if (!storage.exists(relativePath) || storage.isDirectory(relativePath)) { serveError(); return; }
            String entry = query.get("entry");
            if (entry != null && !entry.isEmpty()) {
                sendJsonArchiveEntry(storage, relativePath, entry, "1".equals(query.get("download")), rangeHeader, "HEAD".equals(method));
            } else {
                sendJsonArchive(storage, relativePath);
            }
            return;
        }

        String cleanPathForDir = cleanPathKeepTrailing(requestedPath);
        if (cleanPathForDir.isEmpty()) cleanPathForDir = "/";

        if (!storage.exists(relativePath)) { serveError(); return; }

        if (storage.isDirectory(relativePath)) {
            if (GlobalVars.hostHtmlEnabled && storage.exists(relativePath + "/index.html")) {
                serveFileStream(storage, relativePath + "/index.html", rangeHeader, false, "HEAD".equals(method));
            } else {
                boolean showActions = authRequired;
                String encodedPath = cleanPathForDir;
                if (encodedPath.isEmpty()) encodedPath = "/";
                else if (!encodedPath.startsWith("/")) encodedPath = "/" + encodedPath;
                serveDirectory(storage, relativePath, encodedPath, showActions, authRequired, authOk);
            }
        } else {
            serveFileStream(storage, relativePath, rangeHeader, false, "HEAD".equals(method));
        }
    }

    private void handleFinalize(String folderName, String basePath, boolean overwrite) throws IOException {
        StorageHelper storage = new StorageHelper(GlobalVars.appContext);
        try {
            UploadHandler.handleFinalize(basePath, folderName, storage, overwrite);
            removeUploadLockByToken(folderName);
            sendJsonStatus("ok", null);
        } catch (IOException e) {
            String msg = e.getMessage();
            if (msg != null && msg.startsWith("MISSING:")) {
                String missingList = msg.substring(8);
                String json = "{\"status\":\"incomplete\",\"needed\":\"" + missingList + "\"}";
                byte[] jsonBytes = json.getBytes(StandardCharsets.UTF_8);
                String hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\nContent-Length: " +
                             jsonBytes.length + "\r\nConnection: close\r\n\r\n";
                rawOut.write(hdr.getBytes(StandardCharsets.UTF_8));
                rawOut.write(jsonBytes);
                rawOut.flush();
            } else {
                sendJsonError("Reassembly failed: " + e.getMessage());
            }
        }
    }

    static void removeUploadLockByToken(String token) {
        // Snapshot the entries before searching: activeUploadLocks is a ConcurrentHashMap,
        // shared with the upload handlers that put()/remove() from other threads while this
        // runs. Copying first means the lookup below can never be affected by a concurrent
        // structural change to the live map, regardless of map implementation.
        for (Map.Entry<String, String> entry : new HashMap<>(activeUploadLocks).entrySet()) {
            if (entry.getValue().equals(token)) {
                activeUploadLocks.remove(entry.getKey(), token);
                break;
            }
        }
    }

    private void sendJsonDirectory(StorageHelper storage, String relPath, Map<String, String> query) throws IOException {
        List<StorageItem> items;
        try {
            items = storage.listDirectory(relPath);
        } catch (Exception e) {
            sendJsonError("Cannot list directory");
            return;
        }

        int offset = 0;
        int limit = MAX_JSON_ITEMS;
        try { if (query.containsKey("offset")) offset = Integer.parseInt(query.get("offset")); } catch (Exception ignored) {}
        try { if (query.containsKey("limit")) limit = Integer.parseInt(query.get("limit")); } catch (Exception ignored) {}
        if (offset < 0) offset = 0;
        if (limit <= 0 || limit > MAX_JSON_ITEMS) limit = MAX_JSON_ITEMS;

        int totalItems = items.size();
        int end = Math.min(offset + limit, totalItems);
        List<StorageItem> page = (offset < totalItems) ? items.subList(offset, end) : new ArrayList<>();

        JSONArray arr = new JSONArray();
        for (StorageItem item : page) {
            JSONObject obj = new JSONObject();
            try {
                obj.put("name", item.name);
                obj.put("isDirectory", item.isDirectory);
                obj.put("size", item.size);
                obj.put("lastModified", item.lastModified);
                arr.put(obj);
            } catch (JSONException ignored) {}
        }

        boolean parentExists = false;
        if (!isRootPath(relPath)) {
            String parentRelPath = getParentRelativePath(relPath);
            parentExists = storage.exists(parentRelPath);
        }

        JSONObject response = new JSONObject();
        try {
            response.put("status", "ok");
            response.put("items", arr);
            response.put("path", relPath);
            response.put("authenticated", requestAuthenticated);
            response.put("authRequired", AuthManager.isAuthRequired());
            response.put("authExpiresInSeconds", requestAuthRemainingSeconds);
            response.put("parentExists", parentExists);
            response.put("offset", offset);
            response.put("limit", limit);
            response.put("total", totalItems);
            response.put("freeSpace", getAvailableSpace(storage, relPath));
            response.put("totalSpace", getTotalSpace(storage, relPath));
            if (end < totalItems) {
                response.put("truncated", true);
            }
        } catch (JSONException ignored) {}

        byte[] jsonBytes = response.toString().getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\nContent-Length: " +
                     jsonBytes.length + "\r\nConnection: close\r\n\r\n";
        rawOut.write(hdr.getBytes(StandardCharsets.UTF_8));
        rawOut.write(jsonBytes);
        rawOut.flush();
    }

    private void sendJsonItemInfo(StorageHelper storage, String relPath) throws IOException {
        JSONObject response = new JSONObject();
        try {
            boolean isDir = storage.isDirectory(relPath);
            long size = isDir ? storage.recursiveLength(relPath) : storage.length(relPath);
            long modified = 0L;
            if (isDir) {
                try {
                    List<StorageItem> list = storage.listDirectory(relPath);
                    for (StorageItem item : list) if (item.lastModified > modified) modified = item.lastModified;
                } catch (Exception ignored) {}
            } else {
                try {
                    String parent = relPath.contains("/") ? relPath.substring(0, relPath.lastIndexOf('/')) : "";
                    String name = relPath.substring(relPath.lastIndexOf('/') + 1);
                    for (StorageItem item : storage.listDirectory(parent)) {
                        if (name.equals(item.name)) { modified = item.lastModified; break; }
                    }
                } catch (Exception ignored) {}
            }
            response.put("status", "ok");
            response.put("path", relPath);
            response.put("name", relPath.substring(relPath.lastIndexOf('/') + 1));
            response.put("isDirectory", isDir);
            response.put("size", size);
            response.put("lastModified", modified);
            response.put("type", isDir ? "Folder" : "File");
            if (!isDir && relPath.contains(".")) response.put("extension", relPath.substring(relPath.lastIndexOf('.') + 1));
        } catch (JSONException ignored) {}
        byte[] jsonBytes = response.toString().getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\nContent-Length: " +
                     jsonBytes.length + "\r\nConnection: close\r\n\r\n";
        rawOut.write(hdr.getBytes(StandardCharsets.UTF_8));
        rawOut.write(jsonBytes);
        rawOut.flush();
    }

    private void sendJsonArchiveEntry(StorageHelper storage, String archivePath, String entryName,
                                      boolean download, String rangeHeader, boolean headOnly) throws IOException {
        if (isDebArchivePath(archivePath)) {
            sendJsonDebArchiveEntry(storage, archivePath, entryName, download, rangeHeader, headOnly);
            return;
        }
        String cleanEntry = normalizeArchiveEntryName(entryName);
        if (cleanEntry.isEmpty()) { sendJsonError("Invalid archive entry"); return; }

        File realArchiveFile = resolveArchiveFileIfReal(storage, archivePath);
        if (realArchiveFile != null && realArchiveFile.isFile()) {
            try (ZipFile zf = new ZipFile(realArchiveFile)) {
                ZipEntry entry = findZipEntry(zf, cleanEntry);
                if (entry == null) { sendJsonError("Archive entry not found"); return; }
                if (entry.isDirectory()) { sendJsonError("Archive entry is a folder"); return; }
                String nm = normalizeArchiveEntryName(entry.getName());
                String mime = getMimeType(nm);
                if ("application/pdf".equals(mime)) {
                    File cachedPdf = materializeArchivePdfEntry(storage, archivePath, cleanEntry, realArchiveFile);
                    sendArchivePreviewFile(cachedPdf, nm, download, rangeHeader, headOnly);
                    return;
                }
                if (mime.startsWith("text/") || mime.equals("application/json") || mime.equals("application/xml") || mime.equals("application/javascript")) mime += "; charset=UTF-8";
                long size = entry.getSize();
                StringBuilder hdr = new StringBuilder();
                hdr.append("HTTP/1.1 200 OK\r\n");
                hdr.append("Server: WebServer/4.0\r\n");
                hdr.append("Accept-Ranges: bytes\r\n");
                hdr.append("Connection: close\r\n");
                if (size >= 0) hdr.append("Content-Length: ").append(size).append("\r\n");
                if (download) hdr.append("Content-Disposition: attachment; filename=\"").append(sanitizeForHeader(nm.substring(nm.lastIndexOf('/') + 1))).append("\"\r\n");
                hdr.append("Content-Type: ").append(mime).append("\r\n\r\n");
                rawOut.write(hdr.toString().getBytes(StandardCharsets.ISO_8859_1));
                if (!headOnly) {
                    byte[] buffer = new byte[Math.max(GlobalVars.bufferSizeKB * 1024, 4096)];
                    try (InputStream es = zf.getInputStream(entry)) {
                        int r;
                        while ((r = es.read(buffer)) != -1) rawOut.write(buffer, 0, r);
                    }
                }
                rawOut.flush();
                return;
            } catch (Exception e) {
                AppLogger.log("WebServer", "Archive entry fetch failed", e);
                sendJsonError("Archive entry fetch failed: " + e.getMessage());
                return;
            }
        }

        String requestedMime = getMimeType(cleanEntry);
        if ("application/pdf".equals(requestedMime)) {
            try {
                File cachedPdf = materializeArchivePdfEntry(storage, archivePath, cleanEntry, null);
                sendArchivePreviewFile(cachedPdf, cleanEntry, download, rangeHeader, headOnly);
            } catch (Exception e) {
                AppLogger.log("WebServer", "Could not prepare SAF PDF preview", e);
                sendJsonError("PDF preview could not be prepared: " + e.getMessage());
            }
            return;
        }

        // Existing streaming fallback for non-PDF SAF archive entries.
        try (InputStream in = storage.openInputStream(archivePath);
             ZipInputStream zis = new ZipInputStream(new BufferedInputStream(in))) {
            ZipEntry entry;
            byte[] buffer = new byte[Math.max(GlobalVars.bufferSizeKB * 1024, 4096)];
            while ((entry = zis.getNextEntry()) != null) {
                String nm = normalizeArchiveEntryName(entry.getName());
                if (!nm.equals(cleanEntry)) { zis.closeEntry(); continue; }
                if (entry.isDirectory()) { sendJsonError("Archive entry is a folder"); return; }
                String mime = getMimeType(nm);
                if (mime.startsWith("text/") || mime.equals("application/json") || mime.equals("application/xml") || mime.equals("application/javascript")) mime += "; charset=UTF-8";
                StringBuilder hdr = new StringBuilder();
                hdr.append("HTTP/1.1 200 OK\r\n");
                hdr.append("Server: WebServer/4.0\r\n");
                hdr.append("Accept-Ranges: bytes\r\n");
                hdr.append("Connection: close\r\n");
                if (download) hdr.append("Content-Disposition: attachment; filename=\"").append(sanitizeForHeader(nm.substring(nm.lastIndexOf('/') + 1))).append("\"\r\n");
                hdr.append("Content-Type: ").append(mime).append("\r\n\r\n");
                rawOut.write(hdr.toString().getBytes(StandardCharsets.ISO_8859_1));
                if (!headOnly) {
                    int r;
                    while ((r = zis.read(buffer)) != -1) rawOut.write(buffer, 0, r);
                }
                rawOut.flush();
                return;
            }
        } catch (Exception e) {
            sendJsonError("Archive entry fetch failed: " + e.getMessage());
            return;
        }
        sendJsonError("Archive entry not found");
    }

    private ZipEntry findZipEntry(ZipFile zipFile, String wanted) {
        ZipEntry entry = zipFile.getEntry(wanted);
        if (entry != null) return entry;
        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        while (entries.hasMoreElements()) {
            ZipEntry candidate = entries.nextElement();
            if (normalizeArchiveEntryName(candidate.getName()).equals(wanted)) return candidate;
        }
        return null;
    }

    private File materializeArchivePdfEntry(StorageHelper storage, String archivePath, String entryName,
                                            File realArchiveFile) throws IOException {
        long archiveSize = storage.length(archivePath);
        long archiveModified = storage.lastModified(archivePath);
        String cacheIdentity = archivePath + "\n" + entryName + "\n" + archiveSize + "\n" + archiveModified;
        String key;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(cacheIdentity.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            key = hex.toString();
        } catch (Exception e) {
            throw new IOException("Could not create PDF cache key", e);
        }

        File cacheDir = new File(GlobalVars.appContext.getCacheDir(), "archive-pdf-preview");
        if (!cacheDir.exists() && !cacheDir.mkdirs()) throw new IOException("Could not create PDF preview cache");
        File cached = new File(cacheDir, key + ".pdf");
        synchronized (ARCHIVE_PDF_CACHE_LOCK) {
            if (cached.isFile()) return cached;
            File part = new File(cacheDir, key + ".part");
            if (part.exists() && !part.delete()) throw new IOException("Could not clear incomplete PDF cache");
            try {
                if (realArchiveFile != null && realArchiveFile.isFile()) {
                    try (ZipFile zf = new ZipFile(realArchiveFile)) {
                        ZipEntry entry = findZipEntry(zf, entryName);
                        if (entry == null || entry.isDirectory()) throw new IOException("PDF entry not found in archive");
                        try (InputStream input = zf.getInputStream(entry); OutputStream output = new BufferedOutputStream(new FileOutputStream(part))) {
                            copyStream(input, output);
                        }
                    }
                } else {
                    boolean found = false;
                    try (InputStream input = storage.openInputStream(archivePath);
                         ZipInputStream zis = new ZipInputStream(new BufferedInputStream(input))) {
                        ZipEntry entry;
                        while ((entry = zis.getNextEntry()) != null) {
                            if (!normalizeArchiveEntryName(entry.getName()).equals(entryName)) { zis.closeEntry(); continue; }
                            if (entry.isDirectory()) throw new IOException("PDF entry is a folder");
                            try (OutputStream output = new BufferedOutputStream(new FileOutputStream(part))) {
                                copyStream(zis, output);
                            }
                            found = true;
                            break;
                        }
                    }
                    if (!found) throw new IOException("PDF entry not found in archive");
                }
                if (!part.isFile() || part.length() == 0) throw new IOException("Extracted PDF is empty");
                if (!part.renameTo(cached)) {
                    try (InputStream input = new FileInputStream(part); OutputStream output = new FileOutputStream(cached)) {
                        copyStream(input, output);
                    }
                    if (!part.delete()) part.deleteOnExit();
                }
                File[] cacheFiles = cacheDir.listFiles();
                if (cacheFiles != null) {
                    long cutoff = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L;
                    for (File f : cacheFiles) if (!f.equals(cached) && f.lastModified() < cutoff) f.delete();
                }
                return cached;
            } catch (IOException e) {
                if (part.exists()) part.delete();
                throw e;
            }
        }
    }

    private void copyStream(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[Math.max(GlobalVars.bufferSizeKB * 1024, 4096)];
        int read;
        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        output.flush();
    }

    private void sendArchivePreviewFile(File file, String entryName, boolean download,
                                        String rangeHeader, boolean headOnly) throws IOException {
        if (file == null || !file.isFile()) { sendJsonError("Archive preview cache is unavailable"); return; }
        long length = file.length();
        long start = 0L;
        long end = length > 0 ? length - 1L : 0L;
        boolean partial = false;
        if (rangeHeader != null && rangeHeader.toLowerCase(Locale.ROOT).startsWith("bytes=") && length > 0) {
            String value = rangeHeader.substring(6).trim();
            if (value.indexOf(',') < 0) {
                int dash = value.indexOf('-');
                if (dash > -1) {
                    try {
                        String left = value.substring(0, dash).trim();
                        String right = value.substring(dash + 1).trim();
                        if (left.isEmpty()) {
                            long suffix = Long.parseLong(right);
                            if (suffix > 0) { start = Math.max(0L, length - suffix); end = length - 1L; partial = true; }
                        } else {
                            start = Long.parseLong(left);
                            end = right.isEmpty() ? length - 1L : Math.min(length - 1L, Long.parseLong(right));
                            partial = true;
                        }
                    } catch (NumberFormatException ignored) { partial = false; start = 0L; end = length > 0 ? length - 1L : 0L; }
                }
            }
        }
        if (partial && (start < 0 || start >= length || end < start)) {
            String response = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */" + length + "\r\nAccept-Ranges: bytes\r\nConnection: close\r\n\r\n";
            rawOut.write(response.getBytes(StandardCharsets.ISO_8859_1));
            rawOut.flush();
            return;
        }
        long sendLength = length == 0 ? 0 : end - start + 1L;
        String safeName = sanitizeForHeader(entryName.substring(entryName.lastIndexOf('/') + 1));
        StringBuilder header = new StringBuilder();
        header.append(partial ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n");
        header.append("Server: WebServer/4.0\r\n");
        String responseMime = getMimeType(entryName);
        if (responseMime.startsWith("text/") || responseMime.equals("application/json") || responseMime.equals("application/xml") || responseMime.equals("application/javascript")) responseMime += "; charset=UTF-8";
        header.append("Content-Type: ").append(responseMime).append("\r\n");
        header.append("Content-Length: ").append(sendLength).append("\r\n");
        header.append("Accept-Ranges: bytes\r\n");
        header.append("X-Content-Type-Options: nosniff\r\n");
        header.append("Cache-Control: private, max-age=60\r\n");
        if (partial) header.append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(length).append("\r\n");
        header.append("Content-Disposition: ").append(download ? "attachment" : "inline").append("; filename=\"").append(safeName).append("\"\r\n");
        header.append("Connection: close\r\n\r\n");
        rawOut.write(header.toString().getBytes(StandardCharsets.ISO_8859_1));
        if (!headOnly && sendLength > 0) {
            try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                raf.seek(start);
                byte[] buffer = new byte[Math.max(GlobalVars.bufferSizeKB * 1024, 4096)];
                long remaining = sendLength;
                while (remaining > 0) {
                    int read = raf.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (read < 0) throw new EOFException("PDF preview cache ended before requested range");
                    rawOut.write(buffer, 0, read);
                    remaining -= read;
                }
            }
        }
        rawOut.flush();
    }

    private static String normalizeArchiveEntryName(String entry) {
        if (entry == null) return "";
        entry = entry.replace('\\', '/').trim();
        while (entry.startsWith("/")) entry = entry.substring(1);
        entry = entry.replaceAll("/+", "/");
        while (entry.endsWith("/") && entry.length() > 1) entry = entry.substring(0, entry.length() - 1);
        return entry;
    }

    private static boolean archiveMatchesPrefix(String entryName, String targetPrefix) {
        entryName = normalizeArchiveEntryName(entryName);
        targetPrefix = normalizeArchiveEntryName(targetPrefix);
        if (targetPrefix.isEmpty()) return true;
        return entryName.equals(targetPrefix) || entryName.startsWith(targetPrefix + "/");
    }

    private static String archiveRenameName(String entryName, String oldPrefix, String newPrefix) {
        entryName = normalizeArchiveEntryName(entryName);
        oldPrefix = normalizeArchiveEntryName(oldPrefix);
        newPrefix = normalizeArchiveEntryName(newPrefix);
        if (oldPrefix.isEmpty()) return entryName;
        if (entryName.equals(oldPrefix)) return newPrefix;
        if (entryName.startsWith(oldPrefix + "/")) return newPrefix + entryName.substring(oldPrefix.length());
        return entryName;
    }

    private boolean rewriteArchiveEntry(StorageHelper storage, String archivePath, String targetEntry, byte[] content, String mode) throws IOException {
        String cleanTarget = normalizeArchiveEntryName(targetEntry);
        String archiveFileName = archivePath.substring(archivePath.lastIndexOf('/') + 1);
        String archiveDir = archivePath.contains("/") ? archivePath.substring(0, archivePath.lastIndexOf('/')) : "";
        String tmpName = ".wsm_tmp_" + System.currentTimeMillis() + "_" + archiveFileName;
        String tmpPath = archiveDir.isEmpty() ? tmpName : archiveDir + "/" + tmpName;
        boolean matched = false;
        try (InputStream in = storage.openInputStream(archivePath);
             ZipInputStream zis = new ZipInputStream(new BufferedInputStream(in));
             OutputStream out = storage.openOutputStream(tmpPath, "application/zip");
             ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(out))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String nm = normalizeArchiveEntryName(entry.getName());
                if ("delete".equals(mode)) {
                    if (!archiveMatchesPrefix(nm, cleanTarget)) writeZipEntryCopy(zos, zis, entry, nm);
                    else matched = true;
                } else if ("save".equals(mode)) {
                    if (nm.equals(cleanTarget)) {
                        matched = true;
                        writeZipEntryBytes(zos, cleanTarget, false, content);
                    } else {
                        writeZipEntryCopy(zos, zis, entry, nm);
                    }
                }
                zis.closeEntry();
            }
            if ("save".equals(mode) && !matched) writeZipEntryBytes(zos, cleanTarget, false, content);
        } catch (Exception e) {
            try { storage.deleteForced(tmpPath); } catch (Exception ignored) {}
            throw new IOException(e.getMessage(), e);
        }
        if (!storage.rename(tmpPath, archiveFileName, true)) {
            try { storage.deleteForced(tmpPath); } catch (Exception ignored) {}
            throw new IOException("Cannot replace archive");
        }
        return true;
    }

    private boolean rewriteArchiveRename(StorageHelper storage, String archivePath, String oldName, String newName) throws IOException {
        String cleanOld = normalizeArchiveEntryName(oldName);
        String cleanNew = normalizeArchiveEntryName(newName);
        String archiveFileName = archivePath.substring(archivePath.lastIndexOf('/') + 1);
        String archiveDir = archivePath.contains("/") ? archivePath.substring(0, archivePath.lastIndexOf('/')) : "";
        String tmpName = ".wsm_tmp_" + System.currentTimeMillis() + "_" + archiveFileName;
        String tmpPath = archiveDir.isEmpty() ? tmpName : archiveDir + "/" + tmpName;
        boolean matched = false;
        try (InputStream in = storage.openInputStream(archivePath);
             ZipInputStream zis = new ZipInputStream(new BufferedInputStream(in));
             OutputStream out = storage.openOutputStream(tmpPath, "application/zip");
             ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(out))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String nm = normalizeArchiveEntryName(entry.getName());
                if (archiveMatchesPrefix(nm, cleanOld)) {
                    matched = true;
                    writeZipEntryCopy(zos, zis, entry, archiveRenameName(nm, cleanOld, cleanNew));
                } else {
                    writeZipEntryCopy(zos, zis, entry, nm);
                }
                zis.closeEntry();
            }
        } catch (Exception e) {
            try { storage.deleteForced(tmpPath); } catch (Exception ignored) {}
            throw new IOException(e.getMessage(), e);
        }
        if (!matched) {
            try { storage.deleteForced(tmpPath); } catch (Exception ignored) {}
            return false;
        }
        if (!storage.rename(tmpPath, archiveFileName, true)) {
            try { storage.deleteForced(tmpPath); } catch (Exception ignored) {}
            throw new IOException("Cannot replace archive");
        }
        return true;
    }

    private boolean rewriteArchiveMkdir(StorageHelper storage, String archivePath, String folderName) throws IOException {
        String cleanFolder = normalizeArchiveEntryName(folderName);
        if (cleanFolder.isEmpty()) return false;
        String archiveFileName = archivePath.substring(archivePath.lastIndexOf('/') + 1);
        String archiveDir = archivePath.contains("/") ? archivePath.substring(0, archivePath.lastIndexOf('/')) : "";
        String tmpName = ".wsm_tmp_" + System.currentTimeMillis() + "_" + archiveFileName;
        String tmpPath = archiveDir.isEmpty() ? tmpName : archiveDir + "/" + tmpName;
        boolean matched = false;
        try (InputStream in = storage.openInputStream(archivePath);
             ZipInputStream zis = new ZipInputStream(new BufferedInputStream(in));
             OutputStream out = storage.openOutputStream(tmpPath, "application/zip");
             ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(out))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String nm = normalizeArchiveEntryName(entry.getName());
                if (nm.equals(cleanFolder) || nm.startsWith(cleanFolder + "/")) matched = true;
                writeZipEntryCopy(zos, zis, entry, nm);
                zis.closeEntry();
            }
            if (!matched) writeZipEntryBytes(zos, cleanFolder, true, new byte[0]);
        } catch (Exception e) {
            try { storage.deleteForced(tmpPath); } catch (Exception ignored) {}
            throw new IOException(e.getMessage(), e);
        }
        if (!storage.rename(tmpPath, archiveFileName, true)) {
            try { storage.deleteForced(tmpPath); } catch (Exception ignored) {}
            throw new IOException("Cannot replace archive");
        }
        return true;
    }

    private void writeZipEntryCopy(ZipOutputStream zos, ZipInputStream zis, ZipEntry oldEntry, String newName) throws IOException {
        ZipEntry outEntry = new ZipEntry(oldEntry.isDirectory() && !newName.endsWith("/") ? newName + "/" : newName);
        outEntry.setTime(oldEntry.getTime());
        if (oldEntry.getComment() != null) outEntry.setComment(oldEntry.getComment());
        byte[] extra = oldEntry.getExtra();
        if (extra != null) outEntry.setExtra(extra);
        zos.putNextEntry(outEntry);
        if (!oldEntry.isDirectory()) {
            byte[] buffer = new byte[Math.max(GlobalVars.bufferSizeKB * 1024, 4096)];
            int r;
            while ((r = zis.read(buffer)) != -1) zos.write(buffer, 0, r);
        }
        zos.closeEntry();
    }

    private void writeZipEntryBytes(ZipOutputStream zos, String name, boolean dir, byte[] content) throws IOException {
        String cleanName = normalizeArchiveEntryName(name);
        if (cleanName.isEmpty()) return;
        ZipEntry entry = new ZipEntry(dir ? (cleanName.endsWith("/") ? cleanName : cleanName + "/") : cleanName);
        zos.putNextEntry(entry);
        if (!dir && content != null) zos.write(content);
        zos.closeEntry();
    }

    private void writeJsonResponse(String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        String headers = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\n"
                + "Cache-Control: no-store\r\nConnection: close\r\nContent-Length: " + bytes.length + "\r\n\r\n";
        rawOut.write(headers.getBytes(StandardCharsets.UTF_8));
        rawOut.write(bytes);
        rawOut.flush();
    }

    private static String uploadTokenFromFolder(String folderRelPath) {
        if (folderRelPath == null) return "";
        int slash = folderRelPath.lastIndexOf('/');
        return slash >= 0 ? folderRelPath.substring(slash + 1) : folderRelPath;
    }

    private static String buildContentFolderName(String fingerprint, long totalSize) {
        // Preserve the legacy folder convention supported by TempUploadFolder:
        // SHA-256 sample fingerprint followed by an underscore and the full size.
        return fingerprint.toLowerCase(Locale.US) + "_" + totalSize;
    }

    private static ChunkedUploadManager.TempUploadFolder loadMatchingUploadFolder(
            StorageHelper storage, String folderPath, long totalSize,
            int totalChunks, String fingerprint) {
        try {
            if (!storage.exists(folderPath) || !storage.exists(folderPath + "/manifest.json")) return null;
            ChunkedUploadManager.TempUploadFolder folder = new ChunkedUploadManager.TempUploadFolder(storage, folderPath);
            if (!matchesUploadIdentity(folder, totalSize, totalChunks, fingerprint)) return null;
            return folder;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean matchesUploadIdentity(ChunkedUploadManager.TempUploadFolder folder,
            long totalSize, int totalChunks, String fingerprint) {
        if (folder == null || folder.getTotalSize() != totalSize
                || folder.getTotalChunks() != totalChunks) return false;
        String savedFingerprint = folder.getSampleFingerprint();
        return savedFingerprint != null && !savedFingerprint.isEmpty()
                && fingerprint != null && !fingerprint.isEmpty()
                && savedFingerprint.equalsIgnoreCase(fingerprint);
    }

    private static ChunkedUploadManager.TempUploadFolder findResumableUpload(
            StorageHelper storage, String basePath, long totalSize,
            int totalChunks, String fingerprint) {
        try {
            List<StorageItem> items = storage.listDirectory(basePath);
            ChunkedUploadManager.TempUploadFolder best = null;
            long bestModified = Long.MIN_VALUE;
            int bestCompleted = -1;
            for (StorageItem item : items) {
                if (item == null || !item.isDirectory || item.name == null
                        || !item.name.matches("(?:[a-fA-F0-9]{32}|[a-fA-F0-9]{64}_[0-9]+)")) continue;
                String folderPath = basePath + item.name;
                ChunkedUploadManager.TempUploadFolder candidate = loadMatchingUploadFolder(storage,
                        folderPath, totalSize, totalChunks, fingerprint);
                if (candidate == null) continue;
                int completed = candidate.getCompletedChunks().size();
                long modified = item.lastModified;
                if (best == null || completed > bestCompleted
                        || (completed == bestCompleted && modified > bestModified)) {
                    best = candidate;
                    bestCompleted = completed;
                    bestModified = modified;
                }
            }
            return best;
        } catch (Exception e) {
            AppLogger.log("UploadHandler", "Could not scan for matching content folders", e);
            return null;
        }
    }

    /**
     * Convert a legacy UUID-named upload folder to the permanent content key.
     * For SAF, chunk bytes live in the separate physical temp root, so move that
     * directory and its JSON mapping as well as renaming the manifest directory.
     * If migration is not safe, return null and keep using the original folder.
     */
    private static ChunkedUploadManager.TempUploadFolder migrateLegacyUploadFolder(
            StorageHelper storage, String basePath,
            ChunkedUploadManager.TempUploadFolder legacy, String contentFolderName) {
        String oldPath = legacy.getFolderRelPath();
        String newPath = basePath + contentFolderName;
        if (oldPath.equals(newPath)) return legacy;
        if (storage.exists(newPath)) return null;

        boolean tempMappingMoved = false;
        if (GlobalVars.rootUri != null) {
            tempMappingMoved = UploadHandler.migrateTempLocationMapping(
                    oldPath, newPath, legacy.getTotalSize());
            if (!tempMappingMoved) return null;
        }

        if (!storage.rename(oldPath, contentFolderName, false)) {
            if (GlobalVars.rootUri != null && tempMappingMoved) {
                UploadHandler.migrateTempLocationMapping(newPath, oldPath, legacy.getTotalSize());
            }
            AppLogger.log("UploadHandler", "Could not rename legacy upload folder " + oldPath
                    + " to content identity " + newPath + "; preserving the existing folder");
            return null;
        }

        try {
            ChunkedUploadManager.TempUploadFolder migrated =
                    new ChunkedUploadManager.TempUploadFolder(storage, newPath);
            AppLogger.log("UploadHandler", "Migrated legacy upload folder to stable content identity " + contentFolderName);
            return migrated;
        } catch (Exception e) {
            // Roll back both metadata and SAF temp mapping if the new manifest cannot load.
            storage.rename(newPath, uploadTokenFromFolder(oldPath), false);
            if (GlobalVars.rootUri != null && tempMappingMoved) {
                UploadHandler.migrateTempLocationMapping(newPath, oldPath, legacy.getTotalSize());
            }
            AppLogger.log("UploadHandler", "Could not reopen migrated upload folder", e);
            return null;
        }
    }

    private void sendJsonStatus(String status, String message) throws IOException {
        String json = message != null ? "{\"status\":\"" + status + "\",\"message\":\"" + escapeJson(message) + "\"}"
                                     : "{\"status\":\"" + status + "\"}";
        byte[] jsonBytes = json.getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\nContent-Length: " +
                     jsonBytes.length + "\r\nConnection: close\r\n\r\n";
        rawOut.write(hdr.getBytes(StandardCharsets.UTF_8));
        rawOut.write(jsonBytes);
        rawOut.flush();
    }

    private void sendJsonError(String message) throws IOException { sendJsonStatus("error", message); }

    private void sendJsonDuplicate(String name) throws IOException {
        String json = "{\"status\":\"duplicate\",\"name\":\"" + escapeJson(name) + "\"}";
        byte[] jsonBytes = json.getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\nContent-Length: " +
                     jsonBytes.length + "\r\nConnection: close\r\n\r\n";
        rawOut.write(hdr.getBytes(StandardCharsets.UTF_8));
        rawOut.write(jsonBytes);
        rawOut.flush();
    }

    private static String getCookieValue(String cookieHeader, String wantedName) {
        if (cookieHeader == null || cookieHeader.isEmpty()) return null;
        for (String part : cookieHeader.split(";")) {
            String item = part.trim();
            int equals = item.indexOf('=');
            if (equals <= 0) continue;
            if (wantedName.equals(item.substring(0, equals).trim())) return item.substring(equals + 1).trim();
        }
        return null;
    }

    private void handleBrowserUnlock(InputStream input, long contentLength, String contentType,
                                     boolean authRequired) throws IOException {
        if (!authRequired) {
            sendJsonHttpError(403, "Forbidden", "Secure Mode credentials are not configured on this server", null);
            return;
        }
        if (contentLength < 0 || contentLength > 8192) {
            sendJsonHttpError(413, "Payload Too Large", "Invalid sign-in request", null);
            return;
        }
        byte[] bodyBytes = new byte[(int) contentLength];
        int total = 0;
        while (total < bodyBytes.length) {
            int read = input.read(bodyBytes, total, bodyBytes.length - total);
            if (read < 0) break;
            total += read;
        }
        if (total != bodyBytes.length) {
            sendJsonHttpError(400, "Bad Request", "Incomplete sign-in request", null);
            return;
        }
        String body = new String(bodyBytes, StandardCharsets.UTF_8);
        Map<String, String> params;
        String lowerType = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (lowerType.startsWith("application/json")) {
            try {
                JSONObject json = new JSONObject(body);
                params = new HashMap<>();
                params.put("username", json.optString("username", ""));
                params.put("password", json.optString("password", ""));
            } catch (JSONException e) {
                sendJsonHttpError(400, "Bad Request", "Invalid sign-in request", null);
                return;
            }
        } else {
            params = parseFormData(body);
        }
        if (!AuthManager.authenticate(params.get("username"), params.get("password"))) {
            sendJsonHttpError(401, "Unauthorized", "Incorrect username or password", null);
            return;
        }
        String token = WebAuthSessionManager.createSession();
        sendAuthJsonResponse("{\"status\":\"ok\",\"authenticated\":true,\"expiresInSeconds\":3600}",
                WebAuthSessionManager.COOKIE_NAME + "=" + token + "; Path=/; Max-Age=3600; HttpOnly; SameSite=Strict");
    }

    private void sendAuthJsonResponse(String json, String setCookie) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        String headers = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/json; charset=UTF-8\r\n" +
                "Cache-Control: no-store\r\n" +
                "Set-Cookie: " + setCookie + "\r\n" +
                "Content-Length: " + bytes.length + "\r\n" +
                "Connection: close\r\n\r\n";
        rawOut.write(headers.getBytes(StandardCharsets.ISO_8859_1));
        rawOut.write(bytes);
        rawOut.flush();
    }

    private void send401Json(String message) throws IOException {
        // Deliberately omit WWW-Authenticate: the web UI has its own Unlock modal and
        // must never cause a browser-native Basic-auth popup.
        sendJsonHttpError(401, "Unauthorized", message, null);
    }

    private void sendJsonHttpError(int status, String reason, String message, String extraHeaders) throws IOException {
        String json = message != null ? "{\"status\":\"error\",\"message\":\"" + escapeJson(message) + "\"}"
                                     : "{\"status\":\"error\"}";
        byte[] jsonBytes = json.getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 " + status + " " + reason + "\r\n" +
                (extraHeaders != null ? extraHeaders : "") +
                "Content-Type: application/json; charset=UTF-8\r\n" +
                "Cache-Control: no-store\r\n" +
                "Content-Length: " + jsonBytes.length + "\r\n" +
                "Connection: close\r\n\r\n";
        rawOut.write(hdr.getBytes(StandardCharsets.UTF_8));
        rawOut.write(jsonBytes);
        rawOut.flush();
    }

    private static Map<String, String> parseQueryParams(String urlOrQuery) {
        Map<String, String> map = new HashMap<>();
        String query = urlOrQuery;
        int q = urlOrQuery.indexOf('?');
        if (q != -1) query = urlOrQuery.substring(q + 1);
        if (query.isEmpty()) return map;
        String placeholder = "\u0000\u0000";
        query = query.replace("%26", placeholder);
        for (String pair : query.split("&")) {
            pair = pair.replace(placeholder, "%26");
            String[] kv = pair.split("=", 2);
            try {
                map.put(URLDecoder.decode(kv[0], "UTF-8"), kv.length > 1 ? URLDecoder.decode(kv[1], "UTF-8") : "");
            } catch (Exception ignored) {}
        }
        return map;
    }

    private static final int MAX_DIR_ITEMS = 500;

    private File resolveArchiveFileIfReal(StorageHelper storage, String archivePath) {
        try {
            String realBase = storage.getRealPath();
            if (realBase != null) return StorageHelper.resolveSafely(realBase, archivePath);
            if (GlobalVars.legacyPath != null) return StorageHelper.resolveSafely(GlobalVars.legacyPath, archivePath);
        } catch (Exception ignored) {}
        return null;
    }

    private static String baseNameNoExt(String fileName) {
        if (fileName == null) return "extracted";
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        return base.isEmpty() ? "extracted" : base;
    }

    /**
     * Extracts every entry of the zip at archivePath into targetFolder (relative to
     * the same storage root), recreating the directory structure. Reuses the same
     * real-file-fast-path / streaming-fallback split as sendJsonArchive and
     * sendJsonArchiveEntry above, and the same entry-name sanitizing used by the
     * in-place archive editors so a crafted entry name (e.g. "../../etc") can't
     * write outside targetFolder.
     *
     * Returns the number of entries written. A zip with more than MAX_EXTRACT_ENTRIES
     * is only partially extracted (a safety cap, not an error) - callers should check
     * wasTruncated() right after calling this to report that honestly rather than as
     * a plain, silent success.
     */
    private int extractArchiveToFolder(StorageHelper storage, String archivePath, String targetFolder) throws IOException {
        final int MAX_EXTRACT_ENTRIES = 5000;
        int extracted = 0;
        lastExtractTruncated = false;
        File realArchiveFile = resolveArchiveFileIfReal(storage, archivePath);
        if (realArchiveFile != null && realArchiveFile.isFile()) {
            try (ZipFile zf = new ZipFile(realArchiveFile)) {
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    if (extracted >= MAX_EXTRACT_ENTRIES) { lastExtractTruncated = true; break; }
                    ZipEntry entry = en.nextElement();
                    String nm = normalizeArchiveEntryName(entry.getName());
                    if (nm.isEmpty() || nm.contains("..")) continue;
                    String destPath = targetFolder + "/" + nm;
                    if (entry.isDirectory()) {
                        storage.mkdir(destPath);
                    } else {
                        String parent = destPath.contains("/") ? destPath.substring(0, destPath.lastIndexOf('/')) : "";
                        if (!parent.isEmpty()) storage.mkdir(parent);
                        try (InputStream es = zf.getInputStream(entry);
                             OutputStream out = storage.openOutputStream(destPath, getMimeType(nm))) {
                            byte[] buffer = new byte[8192];
                            int r;
                            while ((r = es.read(buffer)) != -1) out.write(buffer, 0, r);
                        }
                    }
                    extracted++;
                }
            }
            return extracted;
        }
        // Fallback for when no real filesystem path is resolvable (pure SAF, non-primary
        // volume, no root): sequential streaming still works, just slower.
        try (InputStream in = storage.openInputStream(archivePath);
             ZipInputStream zis = new ZipInputStream(new BufferedInputStream(in))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (extracted >= MAX_EXTRACT_ENTRIES) { lastExtractTruncated = true; break; }
                String nm = normalizeArchiveEntryName(entry.getName());
                if (!nm.isEmpty() && !nm.contains("..")) {
                    String destPath = targetFolder + "/" + nm;
                    if (entry.isDirectory()) {
                        storage.mkdir(destPath);
                    } else {
                        String parent = destPath.contains("/") ? destPath.substring(0, destPath.lastIndexOf('/')) : "";
                        if (!parent.isEmpty()) storage.mkdir(parent);
                        try (OutputStream out = storage.openOutputStream(destPath, getMimeType(nm))) {
                            byte[] buffer = new byte[8192];
                            int r;
                            while ((r = zis.read(buffer)) != -1) out.write(buffer, 0, r);
                        }
                    }
                    extracted++;
                }
                zis.closeEntry();
            }
        }
        return extracted;
    }

    private static boolean isDebArchivePath(String path) {
        return path != null && path.toLowerCase(Locale.ROOT).endsWith(".deb");
    }

    private File getDebArchiveCacheDir() throws IOException {
        File dir = new File(GlobalVars.appContext.getCacheDir(), "deb-package-viewer");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Could not create Debian package viewer cache");
        return dir;
    }

    private File materializeDebArchive(StorageHelper storage, String relPath) throws IOException {
        File real = resolveArchiveFileIfReal(storage, relPath);
        if (real != null && real.isFile()) return real;
        long size = storage.length(relPath);
        long modified = storage.lastModified(relPath);
        String identity = relPath + "\\n" + size + "\\n" + modified;
        String key;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            key = hex.toString();
        } catch (Exception e) { throw new IOException("Could not create Debian cache key", e); }
        File dir = getDebArchiveCacheDir();
        File cached = new File(dir, key + ".deb");
        synchronized (ARCHIVE_PDF_CACHE_LOCK) {
            if (cached.isFile() && cached.length() == size) return cached;
            File part = new File(dir, key + ".deb.part");
            if (part.exists()) part.delete();
            try (InputStream in = storage.openInputStream(relPath); OutputStream out = new BufferedOutputStream(new FileOutputStream(part))) {
                copyStream(in, out);
            } catch (IOException e) { part.delete(); throw e; }
            if (part.length() != size) { part.delete(); throw new IOException("Debian package copy was incomplete"); }
            if (!part.renameTo(cached)) {
                try (InputStream in = new FileInputStream(part); OutputStream out = new FileOutputStream(cached)) { copyStream(in, out); }
                part.delete();
            }
        }
        return cached;
    }

    private void sendJsonDebArchive(StorageHelper storage, String relPath) throws IOException {
        File debFile = materializeDebArchive(storage, relPath);
        List<String> notices = new ArrayList<>();
        List<DebArchiveReader.Entry> list;
        try {
            list = DebArchiveReader.list(debFile, getDebArchiveCacheDir(), notices);
        } catch (Exception e) {
            sendJsonError("Debian package preview failed: " + e.getMessage());
            return;
        }
        JSONArray entries = new JSONArray();
        int count = 0;
        for (DebArchiveReader.Entry entry : list) {
            if (count >= 20000) break;
            JSONObject item = new JSONObject();
            try {
                item.put("name", entry.name);
                item.put("isDirectory", entry.directory);
                item.put("size", entry.size);
                item.put("compressedSize", entry.compressedSize);
                item.put("lastModified", entry.lastModified);
                entries.put(item);
                count++;
            } catch (JSONException ignored) {}
        }
        JSONObject response = new JSONObject();
        try {
            response.put("status", "ok");
            response.put("path", relPath);
            response.put("count", count);
            response.put("entries", entries);
            if (!notices.isEmpty()) response.put("notices", new JSONArray(notices));
        } catch (JSONException ignored) {}
        byte[] bytes = response.toString().getBytes(StandardCharsets.UTF_8);
        String header = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\nContent-Length: " + bytes.length + "\r\nConnection: close\r\n\r\n";
        rawOut.write(header.getBytes(StandardCharsets.UTF_8));
        rawOut.write(bytes);
        rawOut.flush();
    }

    private void sendJsonDebArchiveEntry(StorageHelper storage, String archivePath, String entryName,
                                         boolean download, String rangeHeader, boolean headOnly) throws IOException {
        String clean = normalizeArchiveEntryName(entryName);
        if (clean.isEmpty()) { sendJsonError("Invalid Debian package entry"); return; }
        try {
            File debFile = materializeDebArchive(storage, archivePath);
            File entryFile = DebArchiveReader.materializeEntry(debFile, clean, getDebArchiveCacheDir());
            sendArchivePreviewFile(entryFile, clean, download, rangeHeader, headOnly);
        } catch (Exception e) {
            AppLogger.log("WebServer", "Debian package entry could not be opened", e);
            sendJsonError("Debian package entry could not be opened: " + e.getMessage());
        }
    }

    private void sendJsonArchive(StorageHelper storage, String relPath) throws IOException {
        if (isDebArchivePath(relPath)) {
            sendJsonDebArchive(storage, relPath);
            return;
        }
        JSONArray entries = new JSONArray();
        int count = 0;
        final int MAX_ARCHIVE_ENTRIES = 2000;
        File realArchiveFile = resolveArchiveFileIfReal(storage, relPath);
        if (realArchiveFile != null && realArchiveFile.isFile()) {
            try (ZipFile zf = new ZipFile(realArchiveFile)) {
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements() && count < MAX_ARCHIVE_ENTRIES) {
                    ZipEntry entry = en.nextElement();
                    JSONObject obj = new JSONObject();
                    try {
                        obj.put("name", entry.getName());
                        obj.put("isDirectory", entry.isDirectory());
                        obj.put("size", Math.max(0L, entry.getSize()));
                        obj.put("compressedSize", Math.max(0L, entry.getCompressedSize()));
                        obj.put("lastModified", entry.getTime() > 0 ? entry.getTime() : 0L);
                        entries.put(obj);
                        count++;
                    } catch (JSONException ignored) {}
                }
            } catch (Exception e) {
                sendJsonError("Archive preview failed: " + e.getMessage());
                return;
            }
        } else {
            // Fallback for when no real filesystem path is resolvable (pure SAF,
            // non-primary volume, no root): sequential streaming still works,
            // just slower, and compressed entries may report size 0 until read.
            try (InputStream in = storage.openInputStream(relPath);
                 ZipInputStream zis = new ZipInputStream(new BufferedInputStream(in))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (count >= MAX_ARCHIVE_ENTRIES) break;
                    JSONObject obj = new JSONObject();
                    try {
                        obj.put("name", entry.getName());
                        obj.put("isDirectory", entry.isDirectory());
                        obj.put("size", Math.max(0L, entry.getSize()));
                        obj.put("compressedSize", Math.max(0L, entry.getCompressedSize()));
                        obj.put("lastModified", entry.getTime() > 0 ? entry.getTime() : 0L);
                        entries.put(obj);
                        count++;
                    } catch (JSONException ignored) {}
                    zis.closeEntry();
                }
            } catch (Exception e) {
                sendJsonError("Archive preview failed: " + e.getMessage());
                return;
            }
        }
        JSONObject response = new JSONObject();
        try {
            response.put("status", "ok");
            response.put("path", relPath);
            response.put("count", count);
            response.put("entries", entries);
        } catch (JSONException ignored) {}
        byte[] jsonBytes = response.toString().getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\nContent-Length: " +
                     jsonBytes.length + "\r\nConnection: close\r\n\r\n";
        rawOut.write(hdr.getBytes(StandardCharsets.UTF_8));
        rawOut.write(jsonBytes);
        rawOut.flush();
    }

    private void serveDirectory(StorageHelper storage, String relPath, String encodedPath, boolean showActions,
                                boolean authRequired, boolean authenticated) throws IOException {
        List<StorageItem> items = storage.listDirectory(relPath);
        int totalCount = items.size();
        boolean truncated = totalCount > MAX_DIR_ITEMS;
        if (truncated) items = items.subList(0, MAX_DIR_ITEMS);

        String absoluteBase = encodedPath;
        if (absoluteBase.endsWith("/") && absoluteBase.length() > 1) {
            absoluteBase = absoluteBase.substring(0, absoluteBase.length() - 1);
        }

        boolean parentExists = false;
        String parentEncoded = null;
        if (!isRootPath(relPath)) {
            String parentRelPath = getParentRelativePath(relPath);
            parentExists = storage.exists(parentRelPath);
            if (parentExists) parentEncoded = getParentPathEncoded(encodedPath);
        }

        JSONArray itemsArr = new JSONArray();
        for (StorageItem item : items) {
            JSONObject obj = new JSONObject();
            try {
                obj.put("name", item.name);
                obj.put("isDirectory", item.isDirectory);
                obj.put("size", item.size);
                obj.put("lastModified", item.lastModified);
                itemsArr.put(obj);
            } catch (JSONException ignored) {}
        }

        this.rawOut.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=UTF-8\r\n".getBytes(StandardCharsets.UTF_8));
        this.rawOut.write("Content-Security-Policy: default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; frame-src 'self' blob: data: chrome-extension:; object-src 'self' blob: data: chrome-extension:; media-src 'self' blob:\r\n".getBytes(StandardCharsets.UTF_8));
        this.rawOut.write("Connection: close\r\n\r\n".getBytes(StandardCharsets.UTF_8));

        PrintWriter out = new PrintWriter(new BufferedWriter(new OutputStreamWriter(this.rawOut, StandardCharsets.UTF_8)));
        WebUiHtml.writeHtmlPrologue(out);
        WebUiHtml.writeNoScriptFallback(out, items, absoluteBase, parentExists, parentEncoded);
        long freeSpaceForPage = getAvailableSpace(storage, relPath);
        long totalSpaceForPage = getTotalSpace(storage, relPath);
        WebUiHtml.writeJavaScript(out, absoluteBase, GlobalVars.hostHtmlEnabled, authRequired, authenticated,
                requestAuthRemainingSeconds, itemsArr.toString(), parentExists, truncated, totalCount, 0, MAX_DIR_ITEMS,
                freeSpaceForPage, totalSpaceForPage);
        out.flush();
    }

    private String getParentPathEncoded(String encodedPath) {
        if (encodedPath == null || encodedPath.isEmpty() || encodedPath.equals("/")) return "/";
        if (encodedPath.endsWith("/")) encodedPath = encodedPath.substring(0, encodedPath.length() - 1);
        int lastSlash = encodedPath.lastIndexOf('/');
        return lastSlash <= 0 ? "/" : encodedPath.substring(0, lastSlash);
    }

    public static String escapeHtmlStatic(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    public static String escapeJsStatic(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"")
                   .replace("<", "\\x3c").replace(">", "\\x3e").replace("\n", "\\n");
    }

    public static String formatSizeStatic(long bytes) {
        if (bytes >= 1073741824) return String.format("%.2f GB", bytes / 1073741824.0);
        if (bytes >= 1048576) return String.format("%.2f MB", bytes / 1048576.0);
        if (bytes >= 1024) return String.format("%.2f KB", bytes / 1024.0);
        return bytes + " B";
    }

    private void send401() throws IOException {
        sendJsonHttpError(401, "Unauthorized", "Unlock Secure Mode to perform this operation", null);
    }

    private Map<String, String> parseFormData(String body) {
        Map<String, String> map = new HashMap<>();
        String placeholder = "\u0000\u0000";
        body = body.replace("%26", placeholder);
        for (String pair : body.split("&")) {
            pair = pair.replace(placeholder, "%26");
            String[] kv = pair.split("=", 2);
            try { map.put(URLDecoder.decode(kv[0], "UTF-8"), kv.length > 1 ? URLDecoder.decode(kv[1], "UTF-8") : ""); } catch (Exception ignored) {}
        }
        return map;
    }

    /**
     * Identifies the existing file-manager API surface when static Host HTML is enabled.
     * Normal website paths continue to be served as static assets. The API supports the
     * same requests as the built-in file manager: GET metadata/list/archive, POST form
     * actions, octet-stream upload preflight, and multipart upload/chunk transfer.
     */
    private static boolean isHostHtmlFileManagerApiRequest(String method,
                                                            Map<String, String> query,
                                                            String contentType) {
        if ("GET".equals(method)) {
            return query.containsKey("json") || query.containsKey("info") || query.containsKey("archive");
        }
        if (!"POST".equals(method)) return false;

        // Finalize and chunk continuation requests identify themselves in the URL
        // and may use text/plain or an empty body, so recognize their query markers
        // before relying on Content-Type.
        if (query.containsKey("action") || query.containsKey("token")) return true;

        String type = contentType != null ? contentType.toLowerCase(Locale.ROOT) : "";
        return type.startsWith("application/x-www-form-urlencoded")
                || type.startsWith("application/json")
                || type.startsWith("application/octet-stream")
                || type.startsWith("multipart/form-data");
    }

    /**
     * Serves {@code storage}'s root as a plain static site: GET/HEAD-only, no file-manager
     * JSON API, index.html resolution for directories. Shared by Host HTML mode
     * (global root) and custom domains (per-domain root) so both modes behave
     * identically other than which folder they read from.
     */
    private void serveStaticSite(StorageHelper storage, String requestedPath, String method,
                                  String rangeHeader, boolean authRequired, boolean authOk) throws IOException {
        // Static website reads are intentionally public even when Secure Mode is
        // configured. Authentication is enforced only by the storage mutation API.

        // Host HTML and custom-domain mode are intentionally read-only. A write
        // method is not an authentication failure: answering 401 here triggers a
        // fresh browser Basic-auth prompt for every POST, even after a valid login.
        if (!method.equals("GET") && !method.equals("HEAD")) {
            sendJsonHttpError(405, "Method Not Allowed",
                    "This is a static website route. Use the Secure Mode-protected storage API to create or modify stored files.",
                    "Allow: GET, HEAD\r\n");
            return;
        }
        Map<String, String> query = parseQueryParams(requestedPath);
        if (query.containsKey("json") || query.containsKey("download") || query.containsKey("action") || query.containsKey("token")) {
            sendJsonHttpError(404, "Not Found", "The file-manager API is not available in hosted-site mode.", null);
            return;
        }

        boolean headOnly = method.equals("HEAD");
        String relativePath = cleanPath(requestedPath);

        String servePath = relativePath;
        boolean forceInline = false;
        if (relativePath.isEmpty() || storage.isDirectory(relativePath)) {
            servePath = findIndexFile(storage, relativePath);
            forceInline = true;
            if (servePath == null) {
                serveError();
                return;
            }
        }

        // PHP/Python files are not executed by this static server. Never expose their
        // source as a web page while an actual, sandboxed interpreter is unavailable.
        if (isUnexecutedScriptFile(servePath)) {
            sendJsonHttpError(501, "Not Implemented",
                    "PHP/Python runtime is not installed. This server will not expose script source as plain text.", null);
            return;
        }
        serveFileStream(storage, servePath, rangeHeader, forceInline, headOnly);
    }

    private static boolean isUnexecutedScriptFile(String relPath) {
        if (relPath == null) return false;
        String lower = relPath.toLowerCase(Locale.ROOT);
        return lower.endsWith(".php") || lower.endsWith(".phtml")
                || lower.endsWith(".py") || lower.endsWith(".pyw");
    }

    private void serveFileStream(StorageHelper storage, String relPath, String rangeHeader, boolean forceInline) throws IOException {
        serveFileStream(storage, relPath, rangeHeader, forceInline, false);
    }

    private void serveFileStream(StorageHelper storage, String relPath, String rangeHeader,
                                 boolean forceInline, boolean headOnly) throws IOException {
        if (!headOnly && rangeHeader != null && !rangeHeader.isEmpty()) {
            if (RangeHelper.handleRangeRequest(rawOut, relPath, storage, rangeHeader)) {
                return;
            }
        }

        long length;
        try { length = storage.length(relPath); } catch (Exception e) { serveError(); return; }
        String mime = getMimeType(relPath);
        if (mime.startsWith("text/") || mime.equals("application/json") || mime.equals("application/xml") || mime.equals("application/javascript")) mime += "; charset=UTF-8";
        StringBuilder hdr = new StringBuilder();
        hdr.append("HTTP/1.1 200 OK\r\n");
        hdr.append("Server: WebServer/4.0\r\n");
        hdr.append("Accept-Ranges: bytes\r\n");
        hdr.append("Content-Length: ").append(length).append("\r\n");
        if (forceInline || mime.startsWith("text/html") || mime.startsWith("text/htm") || "application/pdf".equals(mime)) {
            hdr.append("Content-Disposition: inline\r\n");
        }
        hdr.append("Connection: close\r\n");
        hdr.append("Content-Type: ").append(mime).append("\r\n\r\n");
        rawOut.write(hdr.toString().getBytes(StandardCharsets.ISO_8859_1));
        if (headOnly) {
            rawOut.flush();
            return;
        }
        int bufferSize = Math.max(GlobalVars.bufferSizeKB * 1024, 4096);
        byte[] buffer = new byte[bufferSize];
        try (InputStream is = storage.openInputStream(relPath); BufferedOutputStream bos = new BufferedOutputStream(rawOut, bufferSize)) {
            int bytesRead;
            while ((bytesRead = is.read(buffer)) != -1) bos.write(buffer, 0, bytesRead);
            bos.flush();
        }
    }

    private String escapeJson(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default: if (c < ' ') sb.append(String.format("\\u%04x", (int)c)); else sb.append(c);
            }
        }
        return sb.toString();
    }

    private void serveError() { WebUiHtml.write404ErrorPage(rawOut); }

    // Cached once per process: many connections may request /favicon.ico concurrently
    // (browsers refetch it per tab/reload), and re-reading the resource stream each time
    // would be wasted work for bytes that never change while the app is running.
    private static volatile byte[] faviconBytes;

    private static byte[] getFaviconBytes() {
        byte[] cached = faviconBytes;
        if (cached != null) return cached;
        synchronized (ServerHandler.class) {
            if (faviconBytes == null) {
                try (InputStream is = GlobalVars.appContext.getResources().openRawResource(R.mipmap.ic_launcher)) {
                    ByteArrayOutputStream buf = new ByteArrayOutputStream();
                    byte[] tmp = new byte[4096];
                    int n;
                    while ((n = is.read(tmp)) != -1) buf.write(tmp, 0, n);
                    faviconBytes = buf.toByteArray();
                } catch (IOException e) {
                    AppLogger.log("ServerHandler", "Failed to load launcher icon for favicon", e);
                    faviconBytes = new byte[0];
                }
            }
            return faviconBytes;
        }
    }

    private void serveFavicon() throws IOException {
        byte[] data = getFaviconBytes();
        if (data.length == 0) { serveError(); return; }
        String hdr = "HTTP/1.1 200 OK\r\n" +
                     "Content-Type: image/png\r\n" +
                     "Cache-Control: public, max-age=86400\r\n" +
                     "Content-Length: " + data.length + "\r\n" +
                     "Connection: close\r\n\r\n";
        rawOut.write(hdr.getBytes(StandardCharsets.ISO_8859_1));
        rawOut.write(data);
        rawOut.flush();
    }


    private String getMimeType(String fileName) {
        String name = fileName.toLowerCase();
        int dot = name.lastIndexOf('.');
        if (dot == -1) return "application/octet-stream";
        String ext = name.substring(dot + 1);
        String mime = MimeMap.MAP.get(ext);
        return mime != null ? mime : "application/octet-stream";
    }

    private String sanitizeForHeader(String input) {
        if (input == null) return "download";
        return input.replace("\"", "").replace("\r", "").replace("\n", "").replace("\\", "");
    }

    private void serveFileDirectly(String filePath) throws IOException {
        if (filePath.startsWith("/")) filePath = filePath.substring(1);
        StorageHelper storage = new StorageHelper(GlobalVars.appContext);
        if (!storage.exists(filePath) || storage.isDirectory(filePath)) { serveError(); return; }
        String fileName = filePath.substring(filePath.lastIndexOf('/') + 1);
        long length = storage.length(filePath);
        String mime = getMimeType(fileName);
        String safeFileName = sanitizeForHeader(fileName);
        String header = "HTTP/1.1 200 OK\r\nContent-Type: " + mime + "\r\nContent-Disposition: attachment; filename=\"" + safeFileName + "\"\r\nContent-Length: " + length + "\r\nAccept-Ranges: bytes\r\nConnection: close\r\n\r\n";
        rawOut.write(header.getBytes(StandardCharsets.ISO_8859_1));
        int bufferSize = Math.max(GlobalVars.bufferSizeKB * 1024, 4096);
        byte[] buffer = new byte[bufferSize];
        try (InputStream is = storage.openInputStream(filePath); BufferedOutputStream bos = new BufferedOutputStream(rawOut, bufferSize)) {
            int bytesRead;
            while ((bytesRead = is.read(buffer)) != -1) bos.write(buffer, 0, bytesRead);
            bos.flush();
        }
    }

    private void serveFolderAsZip(String folderPath) throws IOException {
        if (folderPath.startsWith("/")) folderPath = folderPath.substring(1);
        if (!folderPath.endsWith("/")) folderPath += "/";
        StorageHelper storage = new StorageHelper(GlobalVars.appContext);
        if (!storage.exists(folderPath) || !storage.isDirectory(folderPath)) {
            serveError();
            return;
        }
        String zipName = folderPath.replace('/', '_');
        if (zipName.endsWith("_")) zipName = zipName.substring(0, zipName.length() - 1);
        if (zipName.isEmpty()) zipName = "download";
        zipName += ".zip";
        zipName = sanitizeForHeader(zipName);

        String realFolderPath = null;
        String baseReal = storage.getRealPath();
        if (baseReal != null) {
            try {
                File f = StorageHelper.resolveSafely(baseReal, folderPath);
                if (f.exists()) realFolderPath = f.getAbsolutePath();
            } catch (Exception ignored) {}
        }
        if (realFolderPath == null && GlobalVars.legacyPath != null) {
            try {
                File f = StorageHelper.resolveSafely(GlobalVars.legacyPath, folderPath);
                if (f.exists()) realFolderPath = f.getAbsolutePath();
            } catch (Exception ignored) {}
        }

        if (realFolderPath != null) {
            String header = "HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Disposition: attachment; filename=\"" + zipName + "\"\r\nConnection: close\r\n\r\n";
            rawOut.write(header.getBytes(StandardCharsets.ISO_8859_1));
            ZipOutputStream zos = null;
            try {
                zos = new ZipOutputStream(rawOut);
                zipDirectory(new File(realFolderPath), "", zos, new HashSet<>(), 10000, 0L);
            } catch (SocketException ignored) {
            } catch (Exception e) {
                AppLogger.log("WebServer", "ZIP stream error", e);
            } finally {
                if (zos != null) {
                    try { zos.finish(); } catch (Exception ignored) {}
                    try { zos.close(); } catch (Exception ignored) {}
                }
            }
            return;
        }

        String header = "HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Disposition: attachment; filename=\"" + zipName + "\"\r\nConnection: close\r\n\r\n";
        rawOut.write(header.getBytes(StandardCharsets.ISO_8859_1));
        ZipOutputStream zos = null;
        byte[] buffer = new byte[8192];
        int entryCount = 0;
        final int MAX_ZIP_ENTRIES = 10000;
        final long MAX_ZIP_TOTAL = 10L * 1024 * 1024 * 1024;
        long zipTotalBytes = 0;
        try {
            zos = new ZipOutputStream(rawOut);
            Deque<ZipStackItem> stack = new ArrayDeque<>();
            stack.push(new ZipStackItem(folderPath, ""));
            while (!stack.isEmpty()) {
                ZipStackItem item = stack.pop();
                String currentPath = item.basePath + item.subPath;
                List<StorageItem> children = storage.listDirectory(currentPath);
                for (StorageItem child : children) {
                    if (entryCount >= MAX_ZIP_ENTRIES) throw new IOException("Too many files for ZIP download");
                    String childPath = currentPath + child.name;
                    String entryName = item.subPath + child.name;
                    if (child.isDirectory) {
                        zos.putNextEntry(new ZipEntry(entryName + "/"));
                        zos.closeEntry();
                        stack.push(new ZipStackItem(folderPath, entryName + "/"));
                    } else {
                        zos.putNextEntry(new ZipEntry(entryName));
                        try (InputStream is = storage.openInputStream(childPath)) {
                            int len;
                            while ((len = is.read(buffer)) != -1) {
                                zos.write(buffer, 0, len);
                                zipTotalBytes += len;
                                if (zipTotalBytes > MAX_ZIP_TOTAL) throw new IOException("ZIP file size limit exceeded");
                            }
                        }
                        zos.closeEntry();
                        entryCount++;
                    }
                }
            }
        } catch (SocketException ignored) {
        } catch (Exception e) {
            AppLogger.log("WebServer", "ZIP stream error", e);
        } finally {
            if (zos != null) {
                try { zos.finish(); } catch (Exception ignored) {}
                try { zos.close(); } catch (Exception ignored) {}
            }
        }
    }

    private void zipDirectory(File directory, String basePath, ZipOutputStream zos, Set<String> visited, int maxEntries, long currentTotal) throws IOException {
        final long MAX_ZIP_TOTAL = 10L * 1024 * 1024 * 1024;
        if (maxEntries <= 0) throw new IOException("Too many files in ZIP");
        if (currentTotal > MAX_ZIP_TOTAL) throw new IOException("ZIP file size limit exceeded");
        File[] files = directory.listFiles();
        if (files != null) {
            for (File file : files) {
                if (isSymlink(file)) continue;
                String entryName = basePath + file.getName();
                if (file.isDirectory()) {
                    String canonical = file.getCanonicalPath();
                    if (visited.contains(canonical)) continue;
                    visited.add(canonical);
                    zos.putNextEntry(new ZipEntry(entryName + "/"));
                    zos.closeEntry();
                    zipDirectory(file, entryName + "/", zos, visited, maxEntries - 1, currentTotal);
                } else {
                    zos.putNextEntry(new ZipEntry(entryName));
                    try (FileInputStream fis = new FileInputStream(file)) {
                        byte[] buffer = new byte[8192];
                        int len;
                        while ((len = fis.read(buffer)) != -1) {
                            zos.write(buffer, 0, len);
                            currentTotal += len;
                            if (currentTotal > MAX_ZIP_TOTAL) throw new IOException("ZIP file size limit exceeded");
                        }
                    }
                    zos.closeEntry();
                    maxEntries--;
                    if (maxEntries <= 0) throw new IOException("Too many files in ZIP");
                }
            }
        }
    }

    private boolean isSymlink(File file) {
        try {
            return !file.getCanonicalPath().equals(file.getAbsolutePath());
        } catch (IOException e) {
            return true;
        }
    }

    private String findIndexFile(StorageHelper storage, String dirRelPath) {
        String[] indexNames = {"index.html", "index.htm", "index.php", "index.phtml", "index.shtml", "index.jsp", "index.asp", "index.aspx"};
        String base = dirRelPath.isEmpty() ? "" : dirRelPath + "/";
        for (String name : indexNames) {
            String path = base + name;
            if (storage.exists(path) && !storage.isDirectory(path)) {
                return path;
            }
        }
        return null;
    }

    private static long getAvailableSpace(StorageHelper storage, String relativePath) {
        if (GlobalVars.legacyPath != null) {
            try {
                File dir = StorageHelper.resolveSafely(GlobalVars.legacyPath, relativePath);
                if (!dir.exists()) dir = new File(GlobalVars.legacyPath);
                return dir.getFreeSpace();
            } catch (Exception e) { return -1; }
        }
        return -1;
    }

    private static long getTotalSpace(StorageHelper storage, String relativePath) {
        if (GlobalVars.legacyPath != null) {
            try {
                File dir = StorageHelper.resolveSafely(GlobalVars.legacyPath, relativePath);
                if (!dir.exists()) dir = new File(GlobalVars.legacyPath);
                return dir.getTotalSpace();
            } catch (Exception e) { return -1; }
        }
        return -1;
    }

    private static class ZipStackItem {
        String basePath, subPath;
        ZipStackItem(String basePath, String subPath) { this.basePath = basePath; this.subPath = subPath; }
    }
}
