package studio.topt.webserver.cloudflare;
import android.content.Context;
import android.os.Environment;
import android.util.Log;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import studio.topt.webserver.GlobalVars;
public final class CloudflareLogger {
    private static final String FOLDER_NAME = "Web Server";
    private static final String FILE_NAME = "cloudflare_log.txt";
    private static final int MAX_MEMORY_LINES = 500;
    private static final SimpleDateFormat FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
    private static final ArrayDeque<String> RECENT_ENTRIES = new ArrayDeque<>();
    private CloudflareLogger() {}
    public static synchronized void log(Context context, String tag, String message) {
        log(context, tag, message, null);
    }
    public static synchronized void log(Context context, String tag, String message, Throwable error) {
        String safeTag = sanitize(tag == null ? "App" : tag);
        StringBuilder entry = new StringBuilder().append(FORMAT.format(new Date()))
                .append(" [Cloudflare/").append(safeTag).append("] ")
                .append(redact(message == null ? "" : message));
        if (error != null) {
            Throwable detail = error;
            for (int depth = 0; depth < 6
                    && (detail.getMessage() == null || detail.getMessage().trim().isEmpty())
                    && detail.getCause() != null && detail.getCause() != detail; depth++) detail = detail.getCause();
            String errorMessage = detail.getMessage();
            if (errorMessage == null || errorMessage.trim().isEmpty()) errorMessage = detail.getClass().getSimpleName();
            String safeError = redact(errorMessage);
            entry.append(" [").append(error.getClass().getSimpleName()).append("] ").append(safeError);
            Log.e("CloudflareLogger", "Cloudflare operation failed (" + error.getClass().getSimpleName() + "): " + safeError);
        }
        String line = entry.toString();
        addEntry(line);
        String persistedLine = line + "\n";
        File internal = resolveInternalFile(context);
        append(internal, persistedLine);
        File external = resolveExternalFile();
        if (external != null && (internal == null || !external.equals(internal))) append(external, persistedLine);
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
        String persisted = readTail(resolveInternalFile(context), maxLines);
        if (persisted.isEmpty()) persisted = readTail(resolveExternalFile(), maxLines);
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
        safe = safe.replaceAll("(?i)(\"(?:api_token|connector_secret)\"\\s*:\\s*\")[^\"]*(\")", "$1[redacted]$2");
        if (safe.length() > 2000) safe = safe.substring(0, 2000) + "…";
        return safe;
    }
    public static File getLogFile() {
        File internal = resolveInternalFile(GlobalVars.appContext);
        return internal == null ? resolveExternalFile() : internal;
    }
    public static File getExternalLogFile() { return resolveExternalFile(); }
    private static void addEntry(String entry) {
        RECENT_ENTRIES.addLast(entry);
        while (RECENT_ENTRIES.size() > MAX_MEMORY_LINES) RECENT_ENTRIES.removeFirst();
    }
    private static String readTail(File file, int maxLines) {
        if (file == null || !file.isFile()) return "";
        ArrayDeque<String> lines = new ArrayDeque<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.addLast(line);
                while (lines.size() > maxLines) lines.removeFirst();
            }
        } catch (Exception error) {
            Log.w("CloudflareLogger", "Could not read Cloudflare log file", error);
            return "";
        }
        StringBuilder result = new StringBuilder();
        for (String line : lines) {
            if (result.length() > 0) result.append('\n');
            result.append(line);
        }
        return result.toString();
    }
    private static void append(File file, String value) {
        if (file == null) return;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) return;
            try (FileOutputStream output = new FileOutputStream(file, true)) {
                output.write(value.getBytes(StandardCharsets.UTF_8));
                output.flush();
            }
        } catch (Throwable failure) {
            Log.e("CloudflareLogger", "Could not append Cloudflare diagnostics", failure);
        }
    }
    private static File resolveInternalFile(Context context) {
        try {
            Context source = context == null ? GlobalVars.appContext : context;
            if (source == null) return null;
            Context app = source.getApplicationContext();
            if (app == null) app = source;
            File directory = new File(app.getFilesDir(), "logs");
            if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) return null;
            return new File(directory, FILE_NAME);
        } catch (Throwable ignored) {
            return null;
        }
    }
    private static File resolveExternalFile() {
        try {
            File root = Environment.getExternalStorageDirectory();
            if (root == null) return null;
            File directory = new File(root, FOLDER_NAME);
            if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) return null;
            return new File(directory, FILE_NAME);
        } catch (Throwable ignored) {
            return null;
        }
    }
    private static String sanitize(String value) {
        if (value == null) return "";
        return value.replace("\r", "\\r").replace("\n", "\\n");
    }
}
