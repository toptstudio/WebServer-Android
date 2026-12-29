package studio.topt.webserver.cloudflare;
import android.content.Context;
import android.util.Log;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import studio.topt.webserver.storage.LogFileStorage;

public final class CloudflareLogger {
    private static final String FILE_NAME = "cloudflare_log.txt";
    private static final int MAX_MEMORY_LINES = 500;
    private static final SimpleDateFormat FORMAT = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private static final ArrayDeque<String> RECENT_ENTRIES = new ArrayDeque<>();

    private CloudflareLogger() {}

    public static synchronized void log(Context context, String tag, String message) {
        log(context, tag, message, null);
    }

    public static synchronized void log(Context context, String tag, String message, Throwable error) {
        String safeTag = sanitize(tag == null ? "App" : tag);
        StringBuilder entry = new StringBuilder()
                .append(FORMAT.format(new Date()))
                .append(" [Source: ").append(findSource(context)).append("] [Cloudflare/")
                .append(safeTag).append("] ")
                .append(redact(message == null ? "" : message));
        if (error != null) {
            Throwable detail = error;
            for (int depth = 0; depth < 6
                    && (detail.getMessage() == null || detail.getMessage().trim().isEmpty())
                    && detail.getCause() != null && detail.getCause() != detail; depth++) {
                detail = detail.getCause();
            }
            String errorMessage = detail.getMessage();
            if (errorMessage == null || errorMessage.trim().isEmpty()) {
                errorMessage = detail.getClass().getSimpleName();
            }
            String safeError = redact(errorMessage);
            entry.append(" [").append(error.getClass().getSimpleName()).append("] ").append(safeError);
            Log.e("CloudflareLogger", "Cloudflare operation failed ("
                    + error.getClass().getSimpleName() + "): " + safeError);
        }
        String line = entry.toString();
        addEntry(line);
        LogFileStorage.append(context, FILE_NAME, line + "\n");
    }

    public static synchronized void importLegacyEntries(Context context, JSONArray entries) {
        if (entries == null || entries.length() == 0) return;
        int count = Math.min(entries.length(), MAX_MEMORY_LINES);
        for (int i = 0; i < count; i++) {
            String value = entries.optString(i, "");
            if (value != null && !value.trim().isEmpty()) log(context, "Legacy", value);
        }
    }

    public static synchronized String readLatest(Context context, int maxLines) {
        if (maxLines <= 0) return "";
        String persisted = LogFileStorage.readLatest(context, FILE_NAME, maxLines);
        if (!persisted.isEmpty()) return persisted;
        List<String> snapshot = new ArrayList<>(RECENT_ENTRIES);
        int start = Math.max(0, snapshot.size() - maxLines);
        StringBuilder result = new StringBuilder();
        for (int i = start; i < snapshot.size(); i++) {
            if (result.length() > 0) result.append('\n');
            result.append(snapshot.get(i));
        }
        return result.toString();
    }

    public static String redact(String value) {
        if (value == null) return "";
        String safe = sanitize(value);
        safe = safe.replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+", "$1[redacted]");
        safe = safe.replaceAll("(?i)(api[_ -]?token|api[_ -]?key|connector[_ -]?secret|authorization)(\\s*[:=]\\s*)([\"']?)[^\\s,;\"'}]+", "$1$2$3[redacted]");
        safe = safe.replaceAll("(?i)(cfat_|cfut_|cfoat_)[A-Za-z0-9._~-]+", "[redacted-token]");
        safe = safe.replaceAll("(?i)(\\"(?:api_token|connector_secret)\\"\\s*:\\s*\\")[^\\"]*(\\")", "$1[redacted]$2");
        if (safe.length() > 2000) safe = safe.substring(0, 2000) + "…";
        return safe;
    }

    private static String findSource(Context context) {
        StackTraceElement caller = findCaller();
        String className = context == null ? "" : context.getClass().getName();
        if (className.isEmpty() || className.endsWith("Application")
                || className.endsWith("ContextImpl") || className.endsWith("ContextWrapper")) {
            if (caller != null) className = caller.getClassName();
        }
        String simpleName = className;
        int packageEnd = simpleName.lastIndexOf('.');
        if (packageEnd >= 0) simpleName = simpleName.substring(packageEnd + 1);
        int nested = simpleName.indexOf('$');
        if (nested >= 0) simpleName = simpleName.substring(0, nested);
        String method = caller == null ? "unknown" : caller.getMethodName();
        String kind = simpleName.endsWith("Activity") ? "Activity"
                : simpleName.endsWith("Service") ? "Service" : "Component";
        return sanitize(kind + ": " + simpleName + "#" + method);
    }

    private static StackTraceElement findCaller() {
        for (StackTraceElement frame : new Throwable().getStackTrace()) {
            if (frame == null) continue;
            String className = frame.getClassName();
            if (className.startsWith(CloudflareLogger.class.getName())
                    || className.startsWith("java.") || className.startsWith("android.")) continue;
            return frame;
        }
        return null;
    }

    private static void addEntry(String entry) {
        RECENT_ENTRIES.addLast(entry);
        while (RECENT_ENTRIES.size() > MAX_MEMORY_LINES) RECENT_ENTRIES.removeFirst();
    }

    private static String sanitize(String value) {
        if (value == null) return "";
        return value.replace("\r", "\\r").replace("\n", "\\n")
                .replace("[", "(").replace("]", ")");
    }
}
