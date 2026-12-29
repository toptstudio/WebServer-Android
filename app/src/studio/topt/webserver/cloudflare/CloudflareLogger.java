package studio.topt.webserver.cloudflare;
import studio.topt.webserver.GlobalVars;
import android.content.Context;
import android.os.Environment;
import android.util.Log;
import org.json.JSONArray;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
public final class CloudflareLogger {
    private static final String FOLDER_NAME = "Web Server";
    private static final String FILE_NAME = "cloudflare_log.txt";
    private static final long MAX_LOG_BYTES = 2L * 1024L * 1024L;
    private static final long KEEP_AFTER_TRIM_BYTES = 1024L * 1024L;
    private static final SimpleDateFormat FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
    private CloudflareLogger() {}
    public static synchronized void log(Context context, String tag, String message) {
        log(context, tag, message, null);
    }
    public static synchronized void log(Context context, String tag, String message, Throwable error) {
        StringBuilder entry = new StringBuilder();
        entry.append(FORMAT.format(new Date())).append(" [Cloudflare/").append(sanitize(tag == null ? "App" : tag)).append("] ");
        entry.append(sanitize(message == null ? "" : message)).append('\n');
        String stackTrace = null;
        if (error != null) {
            StringWriter stack = new StringWriter();
            error.printStackTrace(new PrintWriter(stack));
            stackTrace = sanitize(stack.toString());
            entry.append(stackTrace).append('\n');
        }
        writeBoth(context, entry.toString());
        if (error != null) {
            Log.e("CloudflareLogger", sanitize(message == null ? "" : message) + " | " + stackTrace);
        }
    }
    public static synchronized void importLegacyEntries(Context context, JSONArray entries) {
        if (entries == null || entries.length() == 0) return;
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < entries.length(); i++) {
            String value = entries.optString(i, "");
            int separator = value.indexOf('|');
            long timestamp = 0L;
            String message = value;
            if (separator >= 0) {
                try { timestamp = Long.parseLong(value.substring(0, separator)); }
                catch (NumberFormatException ignored) {}
                message = value.substring(separator + 1);
            }
            output.append(FORMAT.format(timestamp > 0 ? new Date(timestamp) : new Date()));
            output.append(" [Cloudflare/Legacy] ").append(sanitize(message)).append('\n');
        }
        writeBoth(context, output.toString());
    }
    public static synchronized String readLatest(Context context, int maxLines) {
        if (maxLines <= 0) return "";
        File file = resolveInternalFile(context);
        if (file == null || !file.isFile()) file = resolveLegacyFile();
        if (file == null || !file.isFile()) return "";
        ArrayDeque<String> lines = new ArrayDeque<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.addLast(line);
                while (lines.size() > maxLines) lines.removeFirst();
            }
        } catch (IOException | SecurityException failure) {
            Log.e("CloudflareLogger", "Could not read Cloudflare log file", failure);
            return "";
        }
        StringBuilder result = new StringBuilder();
        for (String line : lines) {
            if (result.length() > 0) result.append('\n');
            result.append(line);
        }
        return result.toString();
    }
    public static File getLogFile() {
        File internal = resolveInternalFile(GlobalVars.appContext);
        return internal != null ? internal : resolveLegacyFile();
    }
    private static void writeBoth(Context context, String value) {
        File internal = resolveInternalFile(context);
        File legacy = resolveLegacyFile();
        File primary = internal != null ? internal : legacy;
        append(primary, value);
        if (legacy != null && primary != null && !legacy.equals(primary)) append(legacy, value);
    }
    private static File resolveInternalFile(Context context) {
        try {
            Context app = context == null ? GlobalVars.appContext : context.getApplicationContext();
            if (app == null) return null;
            File directory = new File(app.getFilesDir(), "logs");
            if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) return null;
            return new File(directory, FILE_NAME);
        } catch (Throwable ignored) {
            return null;
        }
    }
    private static File resolveLegacyFile() {
        try {
            File directory = new File(Environment.getExternalStorageDirectory(), FOLDER_NAME);
            if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) return null;
            return new File(directory, FILE_NAME);
        } catch (Throwable ignored) {
            return null;
        }
    }
    private static void append(File file, String value) {
        if (file == null) return;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) return;
            trimInPlaceIfNeeded(file);
            try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8)) {
                writer.write(value);
                writer.flush();
            }
        } catch (Throwable failure) {
            Log.e("CloudflareLogger", "Could not write Cloudflare log file " + file.getAbsolutePath(), failure);
        }
    }
    private static void trimInPlaceIfNeeded(File file) {
        if (!file.isFile() || file.length() <= MAX_LOG_BYTES) return;
        byte[] tail;
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            long start = Math.max(0L, input.length() - KEEP_AFTER_TRIM_BYTES);
            input.seek(start);
            if (start > 0) {
                int value;
                while ((value = input.read()) != -1 && value != '\n') {}
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int count;
            while ((count = input.read(chunk)) != -1) buffer.write(chunk, 0, count);
            tail = buffer.toByteArray();
        } catch (IOException failure) {
            Log.e("CloudflareLogger", "Could not trim Cloudflare log file", failure);
            return;
        }
        try (FileOutputStream output = new FileOutputStream(file, false)) {
            output.write((FORMAT.format(new Date()) + " [Cloudflare/Logger] Older entries trimmed.\n").getBytes(StandardCharsets.UTF_8));
            output.write(tail);
            output.flush();
            output.getFD().sync();
        } catch (IOException failure) {
            Log.e("CloudflareLogger", "Could not save trimmed Cloudflare log file", failure);
        }
    }
    private static String sanitize(String value) {
        String safe = value == null ? "" : value;
        safe = safe.replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+", "$1[redacted]");
        safe = safe.replaceAll("(?i)(\\\"?(?:api[_ -]?token|connector[_ -]?secret|authorization|password|client[_ -]?secret)\\\"?\\s*[:=]\\s*\\\"?)[^\\\"\\s,;}]+", "$1[redacted]");
        safe = safe.replace("\r", "\\r").replace("\n", "\\n");
        return safe;
    }
}