package studio.topt.webserver.util;
import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.cloudflare.CloudflareLogger;
import android.content.Context;
import android.os.Environment;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
public final class AppLogger {
    private static final String FOLDER_NAME = "Web Server";
    private static final String FILE_NAME = "log.txt";
    private static final SimpleDateFormat FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
    private static volatile boolean crashHandlerInstalled;
    private AppLogger() {}
    public static void installCrashHandler(Context context) {
        synchronized (AppLogger.class) {
            if (crashHandlerInstalled) return;
            if (context != null && GlobalVars.appContext == null) GlobalVars.appContext = context.getApplicationContext();
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override public void uncaughtException(Thread thread, Throwable error) {
                    String threadName = thread == null ? "unknown" : thread.getName();
                    try {
                        log("FATAL", "Uncaught exception on thread " + threadName, error);
                    } catch (Throwable loggingFailure) {
                        Log.e("AppLogger", "Failed to write fatal exception to app log", loggingFailure);
                    }
                    try {
                        CloudflareLogger.log(GlobalVars.appContext, "FATAL", "Uncaught exception on thread " + threadName, error);
                    } catch (Throwable loggingFailure) {
                        Log.e("AppLogger", "Failed to forward fatal exception to Cloudflare log", loggingFailure);
                    }
                    if (previous != null) {
                        previous.uncaughtException(thread, error);
                    } else {
                        android.os.Process.killProcess(android.os.Process.myPid());
                        System.exit(10);
                    }
                }
            });
            crashHandlerInstalled = true;
        }
    }
    public static synchronized void log(String tag, String message) {
        log(tag, message, null);
    }
    public static synchronized void log(String tag, String message, Throwable error) {
        String safeTag = tag == null ? "App" : tag;
        StringBuilder entry = new StringBuilder();
        entry.append(FORMAT.format(new Date())).append(" [").append(safeTag).append("] ").append(message == null ? "" : message).append('\n');
        if (error != null) {
            StringWriter stack = new StringWriter();
            error.printStackTrace(new PrintWriter(stack));
            entry.append(stack);
        }
        String text = sanitize(entry.toString());
        File internal = getInternalLogFile();
        append(internal, text);
        File legacy = getLegacyLogFile();
        if (legacy != null && (internal == null || !legacy.equals(internal))) append(legacy, text);
        if (error != null) Log.e(safeTag, message == null ? "" : message, error);
        else Log.i(safeTag, message == null ? "" : message);
    }
    private static File getInternalLogFile() {
        Context context = GlobalVars.appContext;
        if (context == null) return null;
        try {
            File directory = new File(context.getFilesDir(), "logs");
            if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) return null;
            return new File(directory, FILE_NAME);
        } catch (Throwable ignored) {
            return null;
        }
    }
    private static File getLegacyLogFile() {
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
            try (FileOutputStream output = new FileOutputStream(file, true)) {
                output.write(value.getBytes(StandardCharsets.UTF_8));
                output.flush();
            }
        } catch (Throwable failure) {
            Log.e("AppLogger", "Could not write log file " + file.getAbsolutePath(), failure);
        }
    }
    private static String sanitize(String value) {
        return value.replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+", "$1[redacted]");
    }
}