package studio.topt.webserver.cloudflare;

import studio.topt.webserver.GlobalVars;
import android.content.Context;
import android.os.Environment;
import android.util.Log;
import org.json.JSONArray;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class CloudflareLogger {
    private static final String FOLDER_NAME = "Web Server";
    private static final String FILE_NAME = "cloudflare_log.txt";
    private static final int MAX_MEMORY_LINES = 500;
    private static final SimpleDateFormat FORMAT =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
    private static final ArrayDeque<String> RECENT_ENTRIES = new ArrayDeque<>();
    private static boolean persistedLogCleanupAttempted;

    private CloudflareLogger() {}

    public static synchronized void log(Context context, String tag, String message) {
        log(context, tag, message, null);
    }

    public static synchronized void log(
            Context context,
            String tag,
            String message,
            Throwable error
    ) {
        cleanupPersistedLogs(context);
        String safeTag = sanitize(tag == null ? "App" : tag);
        addEntry(FORMAT.format(new Date()) + " [Cloudflare/" + safeTag
                + "] Diagnostic details withheld.");
        if (error != null) {
            Log.e("CloudflareLogger",
                    "Cloudflare diagnostic error (" + error.getClass().getSimpleName() + ")");
        }
    }

    public static synchronized void importLegacyEntries(Context context, JSONArray entries) {
        cleanupPersistedLogs(context);
        if (entries == null || entries.length() == 0) return;
        addEntry(FORMAT.format(new Date()) + " [Cloudflare/Legacy] "
                + entries.length() + " legacy entries imported; details withheld.");
    }

    public static synchronized String readLatest(Context context, int maxLines) {
        cleanupPersistedLogs(context);
        if (maxLines <= 0 || RECENT_ENTRIES.isEmpty()) return "";
        List<String> snapshot = new ArrayList<>(RECENT_ENTRIES);
        int start = Math.max(0, snapshot.size() - maxLines);
        StringBuilder result = new StringBuilder();
        for (int i = start; i < snapshot.size(); i++) {
            if (result.length() > 0) result.append('\n');
            result.append(snapshot.get(i));
        }
        return result.toString();
    }

    /**
     * Persistent Cloudflare diagnostic files are deliberately disabled because
     * older versions could include credentials and request metadata in logs.
     */
    public static File getLogFile() {
        return null;
    }

    private static void addEntry(String entry) {
        RECENT_ENTRIES.addLast(entry);
        while (RECENT_ENTRIES.size() > MAX_MEMORY_LINES) {
            RECENT_ENTRIES.removeFirst();
        }
    }

    private static void cleanupPersistedLogs(Context context) {
        if (persistedLogCleanupAttempted) return;
        File internal = resolveInternalFile(context);
        File legacy = resolveLegacyFile();
        if (internal == null && legacy == null) return;
        deleteWithoutReading(internal);
        deleteWithoutReading(legacy);
        persistedLogCleanupAttempted = true;
    }

    private static File resolveInternalFile(Context context) {
        try {
            Context source = context == null ? GlobalVars.appContext : context;
            Context app = source == null ? null : source.getApplicationContext();
            if (app == null) return null;
            return new File(new File(app.getFilesDir(), "logs"), FILE_NAME);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static File resolveLegacyFile() {
        try {
            return new File(new File(Environment.getExternalStorageDirectory(), FOLDER_NAME),
                    FILE_NAME);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static void deleteWithoutReading(File file) {
        if (file == null || !file.exists()) return;
        try {
            if (!file.delete()) {
                Log.w("CloudflareLogger", "Could not remove an old persistent Cloudflare log");
            }
        } catch (SecurityException ignored) {
            Log.w("CloudflareLogger", "Could not remove an old persistent Cloudflare log");
        }
    }

    private static String sanitize(String value) {
        if (value == null) return "";
        return value.replace("\r", "\\r").replace("\n", "\\n");
    }
}
