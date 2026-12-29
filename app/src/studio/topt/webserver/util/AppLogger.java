package studio.topt.webserver.util;
import android.util.Log;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.storage.LogFileStorage;

public final class AppLogger {
    private static final String FILE_NAME = "log.txt";
    private static final SimpleDateFormat FORMAT = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private static final int MAX_STACK_TRACE_CHARS = 32000;
    private static volatile boolean crashHandlerInstalled;

    private AppLogger() {}

    public static void installCrashHandler(android.content.Context context) {
        synchronized (AppLogger.class) {
            if (crashHandlerInstalled) return;
            if (context != null && GlobalVars.appContext == null) {
                GlobalVars.appContext = context.getApplicationContext();
            }
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread thread, Throwable error) {
                    String threadName = thread == null ? "unknown" : thread.getName();
                    try {
                        log("FATAL", "Uncaught exception on thread " + threadName, error);
                    } catch (Throwable loggingFailure) {
                        Log.e("AppLogger", "Failed to write fatal exception to app log", loggingFailure);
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
        String safeTag = cleanTag(tag == null ? "App" : tag);
        String safeMessage = redact(message == null ? "" : message)
                .replace("\r", "\\r").replace("\n", "\\n");
        StringBuilder entry = new StringBuilder()
                .append(FORMAT.format(new Date()))
                .append(" [Source: ").append(findSource(safeTag, error)).append("] [")
                .append(safeTag).append("] ").append(safeMessage).append('\n');
        String safeStack = "";
        if (error != null) {
            StringWriter stack = new StringWriter();
            error.printStackTrace(new PrintWriter(stack));
            safeStack = redact(stack.toString());
            if (safeStack.length() > MAX_STACK_TRACE_CHARS) {
                safeStack = safeStack.substring(0, MAX_STACK_TRACE_CHARS) + "\n[stack trace truncated]";
            }
            entry.append(safeStack);
        }
        String text = entry.toString();
        LogFileStorage.append(GlobalVars.appContext, FILE_NAME, text);
        if (error != null) {
            Log.e(safeTag, safeMessage + (safeStack.isEmpty() ? "" : "\n" + safeStack));
        } else {
            Log.i(safeTag, safeMessage);
        }
    }

    private static String findSource(String tag, Throwable error) {
        StackTraceElement[] frames;
        if ("FATAL".equalsIgnoreCase(tag) && error != null) {
            frames = error.getStackTrace();
        } else {
            frames = new Throwable().getStackTrace();
        }
        for (StackTraceElement frame : frames) {
            if (frame == null) continue;
            String className = frame.getClassName();
            if (className.startsWith(AppLogger.class.getName())
                    || className.startsWith("java.")
                    || className.startsWith("android.")) continue;
            return describeSource(frame);
        }
        return "Component: " + cleanTag(tag);
    }

    private static String describeSource(StackTraceElement frame) {
        String className = frame.getClassName();
        int packageEnd = className.lastIndexOf('.');
        String simpleName = packageEnd >= 0 ? className.substring(packageEnd + 1) : className;
        int nested = simpleName.indexOf('$');
        if (nested >= 0) simpleName = simpleName.substring(0, nested);
        String kind = simpleName.endsWith("Activity") ? "Activity"
                : simpleName.endsWith("Service") ? "Service" : "Component";
        return kind + ": " + simpleName + "#" + frame.getMethodName();
    }

    private static String cleanTag(String value) {
        return value.replace("\r", "").replace("\n", "").replace("[", "(").replace("]", ")");
    }

    private static String redact(String value) {
        if (value == null) return "";
        String safe = value;
        safe = safe.replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+", "$1[redacted]");
        safe = safe.replaceAll("(?i)(api[_ -]?token|api[_ -]?key|connector[_ -]?secret|authorization)(\\s*[:=]\\s*)([\"']?)[^\\s,;\"'}]+", "$1$2$3[redacted]");
        safe = safe.replaceAll("(?i)(cfat_|cfut_|cfoat_)[A-Za-z0-9._~-]+", "[redacted-token]");
        safe = safe.replaceAll("(?i)(\\"(?:api_token|connector_secret)\\"\\s*:\\s*\\")[^\\"]*(\\")", "$1[redacted]$2");
        return safe;
    }
}
