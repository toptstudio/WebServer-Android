package studio.topt.webserver.storage;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.server.Server;
import studio.topt.webserver.util.AppLogger;
import studio.topt.webserver.util.RootChecker;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import androidx.documentfile.provider.DocumentFile;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class StorageHelper {
    private final Context context;
    private final boolean useSaf;
    private String realPath;

    private static final String TAG = "StorageHelper";
    private static final long MAX_ROOT_READ_SIZE = 100L * 1024 * 1024;

    public StorageHelper(Context context) {
        this.context = context;
        this.useSaf = (GlobalVars.rootUri != null);
        this.realPath = null;
        if (useSaf) {
            // Only map Android's external-storage provider IDs to a verified path.
            // Other providers stay on DocumentFile; guessing by leaf folder name can
            // silently expose a different folder with the same name.
            this.realPath = tryGetRealPath(GlobalVars.rootUri);
        }
    }

    /**
     * Scopes this instance to a fixed real filesystem path, bypassing
     * GlobalVars.rootUri/legacyPath entirely. Every other method already
     * branches on realPath first, so this makes the whole class usable for a
     * secondary root - e.g. a custom domain's own folder - without touching
     * the app-wide root at all. Used by virtual hosting (ServerHandler) and
     * has no effect on the primary StorageHelper(Context) behavior above.
     */
    public StorageHelper(Context context, String fixedRealPath) {
        this.context = context;
        this.useSaf = false;
        this.realPath = fixedRealPath;
    }

    public boolean isLegacyMode() {
        return !useSaf || realPath != null;
    }

    public String getRealPath() {
        return realPath;
    }

    private static String tryGetRealPath(Uri treeUri) {
        if (treeUri == null || !"com.android.externalstorage.documents".equals(treeUri.getAuthority())) {
            return null;
        }
        try {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            if (docId == null) return null;
            int separator = docId.indexOf(':');
            if (separator <= 0) return null;

            String volumeId = docId.substring(0, separator);
            String relativePath = docId.substring(separator + 1);
            File volumeRoot = null;
            if ("primary".equalsIgnoreCase(volumeId)) {
                volumeRoot = Environment.getExternalStorageDirectory();
            } else {
                File[] externalDirs = GlobalVars.appContext != null
                        ? GlobalVars.appContext.getExternalFilesDirs(null) : new File[0];
                for (File dir : externalDirs) {
                    if (dir == null) continue;
                    String absolute = dir.getAbsolutePath();
                    int marker = absolute.indexOf("/Android/data/");
                    if (marker < 0) marker = absolute.indexOf("/Android/data");
                    if (marker <= 0) continue;
                    File candidateRoot = new File(absolute.substring(0, marker)).getCanonicalFile();
                    if (candidateRoot.getName().equalsIgnoreCase(volumeId)) {
                        volumeRoot = candidateRoot;
                        break;
                    }
                }
                if (volumeRoot == null) volumeRoot = new File("/storage", volumeId);
            }

            File canonicalRoot = volumeRoot.getCanonicalFile();
            File candidate = resolveSafely(canonicalRoot.getAbsolutePath(), relativePath);
            return candidate.isDirectory() ? candidate.getAbsolutePath() : null;
        } catch (Exception e) {
            AppLogger.log(TAG, "Could not map selected SAF tree to a verified external-storage path", e);
            return null;
        }
    }

    public List<StorageItem> listDirectory(String relativePath) throws IOException {
        if (realPath != null) {
            File dir = getSafeFile(relativePath);
            if (!dir.exists() || !dir.isDirectory()) return new ArrayList<>();
            File[] files = dir.listFiles();
            List<StorageItem> items = new ArrayList<>();
            if (files != null) {
                for (File f : files) {
                    String name = f.getName();
                    items.add(new StorageItem(name, f.isDirectory(),
                            f.isDirectory() ? 0 : f.length(), f.lastModified()));
                }
            }
            Collections.sort(items);
            return items;
        }
        if (useSaf) {
            DocumentFile root = getSafRoot();
            DocumentFile dir = navigateToSaf(root, relativePath);
            if (dir == null) return new ArrayList<>();
            List<StorageItem> items = new ArrayList<>();
            try {
                for (DocumentFile f : dir.listFiles()) {
                    if (!f.canRead()) continue;
                    String name = f.getName();
                    if (name == null || name.isEmpty()) continue;
                    items.add(new StorageItem(name, f.isDirectory(), f.isDirectory() ? 0 : f.length(), f.lastModified()));
                }
            } catch (SecurityException e) {
                AppLogger.log(TAG, "SAF permission lost", e);
                return new ArrayList<>();
            }
            Collections.sort(items);
            return items;
        } else if (GlobalVars.legacyPath != null) {
            File dir = getSafeFile(relativePath);
            List<StorageItem> items = new ArrayList<>();
            File[] files = dir.listFiles();
            if (files != null && files.length > 0) {
                for (File f : files) {
                    if (!f.canRead()) continue;
                    String name = f.getName();
                    if (name == null) continue;
                    items.add(new StorageItem(name, f.isDirectory(), f.isDirectory() ? 0 : f.length(), f.lastModified()));
                }
                if (!items.isEmpty()) {
                    Collections.sort(items);
                    return items;
                }
            }
            if (RootChecker.isDeviceRooted()) {
                String base = dir.getAbsolutePath();
                // Two plain `find` passes instead of `ls -1p | while read ...`. Every flag
                // used here (-mindepth/-maxdepth/-L/-exec/the default -print action) is
                // supported by both toybox (AOSP's default root toolbox) and busybox; GNU
                // find's -printf is deliberately avoided since busybox's find rejects it
                // outright ("find: unrecognized: -printf"). -L makes a symlinked directory
                // count as a directory, matching what `[ -d "$f" ]` would have reported.
                // Parsing happens entirely in Java below rather than inside the shell
                // script, so odd filenames (spaces, quotes, etc.) can't break a fragile
                // pipe-delimited "d|$f" / "f|$f|$sz" format the way the old command could.
                List<String> dirLines = runCommandWithTimeout(
                        "find -L " + escapeShellArg(base) + " -mindepth 1 -maxdepth 1 -type d 2>/dev/null", 10000);
                if (dirLines != null) {
                    for (String path : dirLines) {
                        String name = basenameOf(path);
                        if (name != null && !name.isEmpty() && !name.startsWith(".")) {
                            items.add(new StorageItem(name, true, 0, 0));
                        }
                    }
                }
                // Size comes from `stat -c` - the same format flavour already used by the
                // root fallback in length() elsewhere in this class - paired with its
                // filename in one call so the two can't come from mismatched find invocations.
                List<String> fileLines = runCommandWithTimeout(
                        "find -L " + escapeShellArg(base) + " -mindepth 1 -maxdepth 1 -type f -exec stat -c '%s %n' {} \\; 2>/dev/null", 10000);
                if (fileLines != null) {
                    for (String line : fileLines) {
                        if (line == null) continue;
                        String trimmed = line.trim();
                        int sp = trimmed.indexOf(' ');
                        if (sp <= 0) continue;
                        String name = basenameOf(trimmed.substring(sp + 1));
                        if (name == null || name.isEmpty() || name.startsWith(".")) continue;
                        long size = 0;
                        try { size = Long.parseLong(trimmed.substring(0, sp)); } catch (NumberFormatException ignored) {}
                        items.add(new StorageItem(name, false, size, 0));
                    }
                }
                if (!items.isEmpty()) {
                    Collections.sort(items);
                }
            }
            return items;
        }
        throw new IOException("No storage root configured");
    }

    private static String basenameOf(String path) {
        if (path == null) return null;
        String trimmed = path.trim();
        if (trimmed.isEmpty()) return null;
        int slash = trimmed.lastIndexOf('/');
        return slash >= 0 ? trimmed.substring(slash + 1) : trimmed;
    }

    public InputStream openInputStream(String relativePath) throws IOException {
        if (realPath != null) {
            File f = getSafeFile(relativePath);
            return new FileInputStream(f);
        }
        if (useSaf) {
            DocumentFile root = getSafRoot();
            String parent = "", name = relativePath;
            if (relativePath != null && relativePath.contains("/")) {
                int last = relativePath.lastIndexOf('/');
                parent = relativePath.substring(0, last);
                name = relativePath.substring(last + 1);
            }
            DocumentFile dir = navigateToSaf(root, parent);
            if (dir == null) throw new IOException("Parent not found: " + relativePath);
            DocumentFile file = dir.findFile(name);
            if (file == null || !file.isFile()) throw new IOException("File not found: " + relativePath);
            return context.getContentResolver().openInputStream(file.getUri());
        } else if (GlobalVars.legacyPath != null) {
            File f = getSafeFile(relativePath);
            if (f.canRead()) return new FileInputStream(f);
            if (RootChecker.isDeviceRooted()) {
                if (f.length() > MAX_ROOT_READ_SIZE) {
                    throw new IOException("File too large for root access");
                }
                return new RootInputStream(f);
            }
            throw new IOException("Permission denied");
        }
        throw new IOException("No storage configured");
    }

    public OutputStream openOutputStream(String relativePath, String mimeType) throws IOException {
        if (realPath != null) {
            File f = getSafeFile(relativePath);
            f.getParentFile().mkdirs();
            return new FileOutputStream(f);
        }
        if (useSaf) {
            // Persisted SAF modes are granted by the picker and survive restarts.
            // Re-requesting READ+WRITE here cannot elevate a read-only grant and
            // can mask the real provider permission error.
            DocumentFile root = getSafRoot();
            String parent = "", name = relativePath;
            if (relativePath.contains("/")) {
                int last = relativePath.lastIndexOf('/');
                parent = relativePath.substring(0, last);
                name = relativePath.substring(last + 1);
            }
            DocumentFile dir = navigateToSaf(root, parent);
            if (dir == null) {
                DocumentFile current = root;
                for (String part : parent.split("/")) {
                    if (part.isEmpty()) continue;
                    DocumentFile child = current.findFile(part);
                    if (child == null) child = current.createDirectory(part);
                    current = child;
                }
                dir = current;
            }
            DocumentFile file = dir.createFile(mimeType, name);
            if (file == null) throw new IOException("Cannot create file: " + relativePath);
            return context.getContentResolver().openOutputStream(file.getUri());
        } else if (GlobalVars.legacyPath != null) {
            return new FileOutputStream(getSafeFile(relativePath));
        }
        throw new IOException("No storage configured");
    }

    /** Returns source modification time for cache invalidation; does not alter storage state. */
    public long lastModified(String relativePath) {
        try {
            if (realPath != null) return getSafeFile(relativePath).lastModified();
            if (useSaf) {
                DocumentFile root = getSafRoot();
                DocumentFile target = navigateToSaf(root, relativePath);
                return target != null ? target.lastModified() : 0L;
            }
            if (GlobalVars.legacyPath != null) return getSafeFile(relativePath).lastModified();
        } catch (Exception e) {
            AppLogger.log(TAG, "lastModified", e);
        }
        return 0L;
    }

    public long length(String relativePath) {
        try {
            if (realPath != null) {
                File f = getSafeFile(relativePath);
                return f.isDirectory() ? recursiveLength(f) : f.length();
            }
            if (useSaf) {
                DocumentFile root = getSafRoot();
                DocumentFile target = navigateToSaf(root, relativePath);
                if (target == null) return 0;
                return target.isDirectory() ? recursiveLength(target) : target.length();
            } else if (GlobalVars.legacyPath != null) {
                File f = getSafeFile(relativePath);
                if (f.canRead()) return f.isDirectory() ? recursiveLength(f) : f.length();
                if (RootChecker.isDeviceRooted()) {
                    String out = runCommandSingleWithTimeout("stat -c%s " + escapeShellArg(f.getAbsolutePath()), 5000);
                    if (out != null) return Long.parseLong(out.trim());
                }
                return 0;
            }
        } catch (Exception e) { AppLogger.log(TAG, "length", e); }
        return 0;
    }

    public long recursiveLength(String relativePath) {
        try {
            if (realPath != null) {
                File f = getSafeFile(relativePath);
                return recursiveLength(f);
            }
            if (useSaf) {
                DocumentFile root = getSafRoot();
                DocumentFile target = navigateToSaf(root, relativePath);
                return recursiveLength(target);
            } else if (GlobalVars.legacyPath != null) {
                File f = getSafeFile(relativePath);
                return recursiveLength(f);
            }
        } catch (Exception e) { AppLogger.log(TAG, "recursiveLength", e); }
        return 0L;
    }

    private long recursiveLength(File f) {
        if (f == null || !f.exists()) return 0L;
        if (f.isFile()) return f.length();
        long total = 0L;
        File[] children = f.listFiles();
        if (children != null) {
            for (File child : children) total += recursiveLength(child);
        }
        return total;
    }

    private long recursiveLength(DocumentFile doc) {
        if (doc == null || !doc.exists()) return 0L;
        if (doc.isFile()) return doc.length();
        long total = 0L;
        try {
            for (DocumentFile child : doc.listFiles()) total += recursiveLength(child);
        } catch (SecurityException e) { AppLogger.log(TAG, "recursiveLength SAF", e); }
        return total;
    }

    public boolean exists(String relativePath) {
        try {
            if (realPath != null) {
                File f = getSafeFile(relativePath);
                return f.exists();
            }
            if (useSaf) {
                DocumentFile root = getSafRoot();
                DocumentFile target = navigateToSaf(root, relativePath);
                return target != null;
            } else if (GlobalVars.legacyPath != null) {
                File f = getSafeFile(relativePath);
                if (f.exists()) return true;
                if (RootChecker.isDeviceRooted()) {
                    String res = runCommandSingleWithTimeout("test -e " + escapeShellArg(f.getAbsolutePath()) + " && echo yes", 5000);
                    return "yes".equals(res);
                }
                return false;
            }
        } catch (Exception e) { AppLogger.log(TAG, "exists", e); }
        return false;
    }

    public boolean isDirectory(String relativePath) {
        try {
            if (realPath != null) {
                File f = getSafeFile(relativePath);
                return f.isDirectory();
            }
            if (useSaf) {
                DocumentFile root = getSafRoot();
                DocumentFile target = navigateToSaf(root, relativePath);
                return target != null && target.isDirectory();
            } else if (GlobalVars.legacyPath != null) {
                File f = getSafeFile(relativePath);
                if (f.isDirectory()) return true;
                if (RootChecker.isDeviceRooted()) {
                    String res = runCommandSingleWithTimeout("test -d " + escapeShellArg(f.getAbsolutePath()) + " && echo yes", 5000);
                    return "yes".equals(res);
                }
                return false;
            }
        } catch (Exception e) { AppLogger.log(TAG, "isDirectory", e); }
        return false;
    }

    public void deleteForced(String relativePath) throws IOException {
        if (realPath != null) {
            File target = getSafeFile(relativePath);
            if (target.exists()) {
                if (RootChecker.isDeviceRooted()) {
                    runRootCommand("rm -rf " + escapeShellArg(target.getAbsolutePath()));
                    if (target.exists()) throw new IOException("Root delete failed for " + relativePath);
                } else {
                    deleteFileRecursive(target);
                }
            }
            return;
        }
        if (useSaf) {
            DocumentFile root = getSafRoot();
            DocumentFile target = navigateToSaf(root, relativePath);
            if (target == null) return;

            try {
                if (DocumentsContract.deleteDocument(context.getContentResolver(), target.getUri())) {
                    return;
                }
            } catch (Exception ignored) {}

            if (!deleteRecursiveSaf(target)) {
                String path = tryGetPathFromUri(target.getUri());
                if (path != null) {
                    deleteFileRecursive(new File(path));
                    return;
                }
                throw new IOException("SAF delete failed for " + relativePath);
            }
            return;
        }
        if (GlobalVars.legacyPath != null) {
            File f = getSafeFile(relativePath);
            if (f.exists()) deleteFileRecursive(f);
            return;
        }
        throw new IOException("No storage configured");
    }

    public boolean delete(String relativePath) {
        try {
            deleteForced(relativePath);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void deleteFileRecursive(File file) throws IOException {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteFileRecursive(child);
            }
        }
        if (!file.delete()) {
            try { Thread.sleep(50); } catch (InterruptedException ignored) {}
            if (!file.delete() && file.exists()) {
                throw new IOException("Cannot delete " + file.getAbsolutePath());
            }
        }
    }

    private boolean deleteRecursiveSaf(DocumentFile doc) {
        if (doc.isDirectory()) {
            try {
                for (DocumentFile child : doc.listFiles()) deleteRecursiveSaf(child);
            } catch (SecurityException e) {
                AppLogger.log(TAG, "SAF permission lost during delete", e);
            }
        }
        return doc.delete();
    }

    public boolean rename(String oldRelativePath, String newName) {
        return rename(oldRelativePath, newName, false);
    }

    public boolean rename(String oldRelativePath, String newName, boolean overwrite) {
        if (oldRelativePath == null || newName == null) return false;
        newName = sanitizeForSaf(newName);
        if (newName.isEmpty()) return false;
        try {
            if (realPath != null || GlobalVars.legacyPath != null) {
                File oldFile = getSafeFile(oldRelativePath);
                String parentPath = oldRelativePath.contains("/") ? oldRelativePath.substring(0, oldRelativePath.lastIndexOf('/')) : "";
                String newRelativePath = parentPath.isEmpty() ? newName : parentPath + "/" + newName;
                File newFile = getSafeFile(newRelativePath);
                if (newFile.exists()) {
                    if (!overwrite) return false;
                    deleteFileRecursive(newFile);
                }
                if (realPath != null && RootChecker.isDeviceRooted()) {
                    runRootCommand("mv " + escapeShellArg(oldFile.getAbsolutePath()) + " " + escapeShellArg(newFile.getAbsolutePath()));
                    return newFile.exists();
                }
                return oldFile.renameTo(newFile);
            }
            if (useSaf) {
                DocumentFile root = getSafRoot();
                DocumentFile target = navigateToSaf(root, oldRelativePath);
                if (target == null) return false;
                String parentPath = oldRelativePath.contains("/") ? oldRelativePath.substring(0, oldRelativePath.lastIndexOf('/')) : "";
                DocumentFile parent = parentPath.isEmpty() ? root : navigateToSaf(root, parentPath);
                if (parent == null) return false;
                if (overwrite) {
                    DocumentFile existing = parent.findFile(newName);
                    if (existing != null) {
                        if (existing.isDirectory()) deleteRecursiveSaf(existing);
                        else existing.delete();
                    }
                }
                try {
                    Uri resultUri = DocumentsContract.renameDocument(context.getContentResolver(), target.getUri(), newName);
                    if (resultUri != null) return true;
                } catch (Exception ignored) {}
                if (target.isDirectory()) {
                    DocumentFile newDir = parent.createDirectory(newName);
                    if (newDir == null) return false;
                    if (!copyDirectory(target, newDir)) { deleteRecursiveSaf(newDir); return false; }
                    if (!deleteRecursiveSaf(target)) { deleteRecursiveSaf(newDir); return false; }
                } else {
                    DocumentFile newFile = parent.createFile(target.getType() != null ? target.getType() : "application/octet-stream", newName);
                    if (newFile == null) return false;
                    if (!copyFile(target, newFile)) { newFile.delete(); return false; }
                    if (!target.delete()) { newFile.delete(); return false; }
                }
                return true;
            }
        } catch (Exception e) { AppLogger.log(TAG, "rename", e); }
        return false;
    }

    public boolean mkdir(String relativePath) {
        try {
            if (realPath != null) {
                File dir = getSafeFile(relativePath);
                return dir.mkdirs();
            }
            if (useSaf) {
                if (relativePath == null) return false;
                DocumentFile root = getSafRoot();
                DocumentFile target = root;
                for (String part : relativePath.split("/")) {
                    if (part.isEmpty() || part.equals(".")) continue;
                    if (part.equals("..")) return false;
                    DocumentFile child = target.findFile(part);
                    if (child == null) {
                        child = target.createDirectory(part);
                        if (child == null) return false;
                    } else if (!child.isDirectory()) return false;
                    target = child;
                }
                return true;
            } else if (GlobalVars.legacyPath != null) {
                File dir = getSafeFile(relativePath);
                if (dir.mkdirs()) return true;
                if (RootChecker.isDeviceRooted()) {
                    runCommandWithTimeout("mkdir -p " + escapeShellArg(dir.getAbsolutePath()), 10000);
                    return dir.exists();
                }
                return false;
            }
        } catch (Exception e) { AppLogger.log(TAG, "mkdir", e); }
        return false;
    }

    private DocumentFile getSafRoot() throws IOException {
        if (realPath != null) throw new IOException("Real path available, SAF bypassed");
        if (!isSafRootValid()) throw new IOException("Root URI invalid");
        DocumentFile root = DocumentFile.fromTreeUri(context, GlobalVars.rootUri);
        if (root == null) throw new IOException("Cannot access root URI");
        return root;
    }

    private DocumentFile navigateToSaf(DocumentFile root, String relativePath) {
        if (relativePath == null || relativePath.isEmpty()) return root;
        String[] parts = relativePath.split("/");
        DocumentFile target = root;
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (part.equals(".")) continue;
            // The root is exactly the folder selected by the user. Never permit
            // a request-relative path to navigate above that selected tree.
            if (part.equals("..")) return null;
            DocumentFile child = target.findFile(part);
            if (child == null) return null;
            target = child;
        }
        return target;
    }

    private boolean isSafRootValid() {
        try {
            DocumentFile root = DocumentFile.fromTreeUri(context, GlobalVars.rootUri);
            return root != null && root.canRead();
        } catch (Exception e) {
            AppLogger.log(TAG, "Selected SAF root is not readable; reselect the folder to restore access", e);
            return false;
        }
    }

    private String tryGetPathFromUri(Uri uri) {
        if (uri == null || !"com.android.externalstorage.documents".equals(uri.getAuthority())) return null;
        try {
            String docId = DocumentsContract.getDocumentId(uri);
            if (docId == null) return null;
            int separator = docId.indexOf(':');
            if (separator <= 0) return null;
            String volumeId = docId.substring(0, separator);
            String relativePath = docId.substring(separator + 1);
            File volumeRoot = "primary".equalsIgnoreCase(volumeId)
                    ? Environment.getExternalStorageDirectory() : new File("/storage", volumeId);
            File candidate = resolveSafely(volumeRoot.getAbsolutePath(), relativePath);
            return candidate.exists() ? candidate.getAbsolutePath() : null;
        } catch (Exception e) {
            AppLogger.log(TAG, "Could not resolve document URI to a verified external-storage path", e);
            return null;
        }
    }

    private File getSafeFile(String relativePath) throws IOException {
        if (realPath != null) {
            return resolveSafely(realPath, relativePath);
        }
        if (!isLegacyMode()) throw new IOException("Not in legacy mode");
        return resolveSafely(GlobalVars.legacyPath, relativePath);
    }

    /**
     * Resolves relativePath against root and verifies the canonical result is still
     * inside root's canonical form, rejecting "../" traversal (including via symlinks).
     * Public so other classes that join a root directory with a request-derived path
     * (zip download, dedupe hashing, chunked-upload reassembly) can use the same check
     * instead of constructing the File directly.
     */
    public static File resolveSafely(String root, String relativePath) throws IOException {
        if (root == null) throw new IOException("No root configured");
        File rootFile = new File(root).getCanonicalFile();
        File target = new File(rootFile, relativePath == null ? "" : relativePath).getCanonicalFile();
        if (!target.toPath().startsWith(rootFile.toPath())) {
            throw new SecurityException("Path traversal attempt: " + relativePath);
        }
        return target;
    }

    private static String sanitizeForSaf(String name) {
        String s = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (s.isEmpty() || s.equals(".") || s.equals("..")) s = "renamed_file";
        if (s.length() > 200) s = s.substring(0, 200);
        return s;
    }

    private boolean copyFile(DocumentFile source, DocumentFile dest) {
        try (InputStream in = context.getContentResolver().openInputStream(source.getUri());
             OutputStream out = context.getContentResolver().openOutputStream(dest.getUri())) {
            byte[] buf = new byte[8192]; int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            return true;
        } catch (IOException e) { return false; }
    }

    private boolean copyDirectory(DocumentFile sourceDir, DocumentFile destDir) {
        try {
            for (DocumentFile child : sourceDir.listFiles()) {
                if (child.isDirectory()) {
                    DocumentFile newChildDir = destDir.createDirectory(child.getName());
                    if (newChildDir == null) return false;
                    if (!copyDirectory(child, newChildDir)) return false;
                } else {
                    DocumentFile newFile = destDir.createFile(child.getType() != null ? child.getType() : "application/octet-stream", child.getName());
                    if (newFile == null) return false;
                    if (!copyFile(child, newFile)) return false;
                }
            }
        } catch (SecurityException e) {
            AppLogger.log(TAG, "SAF permission lost during copy", e);
            return false;
        }
        return true;
    }

    private static String escapeShellArg(String arg) {
        return "'" + arg.replace("'", "'\\''") + "'";
    }

    private static void runRootCommand(String command) throws IOException {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", command});
            p.waitFor();
            if (p.exitValue() != 0) throw new IOException("Root command failed: " + command);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private List<String> runCommandWithTimeout(String command, long timeoutMs) {
        if (!RootChecker.isDeviceRooted()) return null;
        final Process[] procHolder = new Process[1];
        final List<String> result = new ArrayList<>();
        final AtomicBoolean finished = new AtomicBoolean(false);
        Thread worker = new Thread(() -> {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", command});
                procHolder[0] = p;
                StreamGobbler outGobbler = new StreamGobbler(p.getInputStream());
                StreamGobbler errGobbler = new StreamGobbler(p.getErrorStream());
                outGobbler.start();
                errGobbler.start();
                p.waitFor();
                outGobbler.join(1000);
                errGobbler.join(1000);
                result.addAll(outGobbler.getLines());
                finished.set(true);
            } catch (Exception ignored) {}
        });
        worker.start();
        try {
            worker.join(timeoutMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!finished.get()) {
            if (procHolder[0] != null) procHolder[0].destroyForcibly();
            worker.interrupt();
            return null;
        }
        return result.isEmpty() ? null : result;
    }

    private String runCommandSingleWithTimeout(String command, long timeoutMs) {
        List<String> lines = runCommandWithTimeout(command, timeoutMs);
        return (lines != null && !lines.isEmpty()) ? lines.get(0) : null;
    }

    private static class RootInputStream extends InputStream {
        private final Process process;
        private final InputStream input;

        RootInputStream(File file) throws IOException {
            try {
                process = new ProcessBuilder("su", "-c", "cat " + escapeShellArg(file.getAbsolutePath())).start();
                input = process.getInputStream();
            } catch (IOException e) {
                throw new IOException("Cannot start root process", e);
            }
        }

        @Override
        public int read() throws IOException {
            int b = input.read();
            if (b == -1) {
                closeProcess();
            }
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int bytesRead = input.read(b, off, len);
            if (bytesRead == -1) {
                closeProcess();
            }
            return bytesRead;
        }

        @Override
        public void close() throws IOException {
            super.close();
            closeProcess();
        }

        private void closeProcess() {
            try { input.close(); } catch (IOException ignored) {}
            process.destroy();
        }
    }

    private static class StreamGobbler extends Thread {
        private final InputStream is;
        private final List<String> lines = new ArrayList<>();
        StreamGobbler(InputStream is) { this.is = is; }
        @Override public void run() {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is))) {
                String line;
                while ((line = br.readLine()) != null) lines.add(line);
            } catch (IOException ignored) {}
        }
        List<String> getLines() { return lines; }
    }

    public static File selectBestTempStorage(long requiredSpace) {
        List<File> candidates = new ArrayList<>();
        File internal = Environment.getExternalStorageDirectory();
        if (internal != null && internal.canWrite()) candidates.add(internal);
        File[] externalDirs = GlobalVars.appContext.getExternalFilesDirs(null);
        for (File dir : externalDirs) {
            if (dir != null && !dir.equals(internal) && dir.canWrite()) {
                String path = dir.getAbsolutePath();
                int idx = path.indexOf("/Android/");
                if (idx > 0) {
                    File root = new File(path.substring(0, idx));
                    if (root.exists() && root.canWrite()) candidates.add(root);
                } else {
                    candidates.add(dir);
                }
            }
        }
        candidates.sort((a, b) -> Long.compare(b.getFreeSpace(), a.getFreeSpace()));
        for (File cand : candidates) {
            if (cand.getFreeSpace() >= requiredSpace) {
                File tempDir = new File(cand, "Web Server");
                if (!tempDir.exists()) tempDir.mkdirs();
                return tempDir;
            }
        }
        File fallback = new File(internal, "Web Server");
        if (!fallback.exists()) fallback.mkdirs();
        return fallback;
    }
}