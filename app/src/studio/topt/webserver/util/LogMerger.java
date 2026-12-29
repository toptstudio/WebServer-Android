package studio.topt.webserver.util;

import android.content.Context;
import android.util.Log;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import studio.topt.webserver.storage.LogFileStorage;

public final class LogMerger {
    private static final String[] LOG_FILES = {"log.txt", "cloudflare_log.txt"};
    private static final Pattern ENTRY_START = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2})(?:[ T]\\d{2}:\\d{2}:\\d{2}(?:\\.\\d{1,3})?)?\\s+(.*)$");
    private static final Pattern SOURCE_PREFIX = Pattern.compile("^\\[Source:[^\\]]{1,180}\\]\\s*(.*)$");
    private static final Pattern LOGGER_TAG = Pattern.compile("^\\[([A-Za-z0-9_./-]{1,120})\\]\\s*(.*)$");
    private static final Pattern EXCEPTION_SUMMARY = Pattern.compile(
            "^(?:Caused by:\\s*)?([A-Za-z_$][A-Za-z0-9_.$]*(?:Exception|Error))(?::\\s*(.*))?$");
    private static final int MAX_INPUT_LINES = 12000;
    private static final int MAX_ENTRIES = 4000;
    private static final int MAX_ENTRY_CHARS = 32000;
    private static final int MAX_FILE_CHARS = 480000;
    private static final Map<String, FileState> FILE_STATES = new LinkedHashMap<>();

    private LogMerger() {}

    public static synchronized boolean append(Context context, String fileName, String value) {
        if (context == null || !isLogFile(fileName) || value == null || value.isEmpty()) return false;
        FileState state = stateFor(context, fileName);
        List<Entry> incomingEntries = parse(value);
        if (incomingEntries.isEmpty()) return false;
        Entry incoming = incomingEntries.get(incomingEntries.size() - 1);
        String key = canonicalKey(incoming);
        if (key.isEmpty()) {
            LogFileStorage.append(context, fileName, incoming.raw + "\n");
            return true;
        }

        Entry previous = state.entries.get(key);
        if (previous != null) {
            if (previous.raw.equals(incoming.raw)) return false;
            state.entries.remove(key);
            state.entries.put(key, incoming);
            trim(state.entries);
            writeState(context, fileName, state);
            return true;
        }

        state.entries.put(key, incoming);
        if (trim(state.entries)) {
            writeState(context, fileName, state);
        } else {
            LogFileStorage.append(context, fileName, incoming.raw + "\n");
        }
        return true;
    }

    public static synchronized void compactAll(Context context) {
        if (context == null) return;
        for (String fileName : LOG_FILES) {
            FILE_STATES.remove(fileName);
            stateFor(context, fileName);
        }
    }

    public static synchronized void compactFile(Context context, String fileName) {
        if (context == null || !isLogFile(fileName)) return;
        FILE_STATES.remove(fileName);
        stateFor(context, fileName);
    }

    private static FileState stateFor(Context context, String fileName) {
        FileState cached = FILE_STATES.get(fileName);
        if (cached != null) return cached;

        String existing = LogFileStorage.readLatest(context, fileName, MAX_INPUT_LINES);
        LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();
        for (Entry entry : parse(existing)) {
            String key = canonicalKey(entry);
            if (key.isEmpty()) key = "unkeyed:" + normalize(entry.raw);
            entries.remove(key);
            entries.put(key, entry);
        }

        boolean trimmed = trim(entries);
        FileState state = new FileState(entries);
        FILE_STATES.put(fileName, state);
        String normalized = render(entries);
        if (trimmed || !normalized.equals(existing)) writeState(context, fileName, state);
        return state;
    }

    private static List<Entry> parse(String text) {
        List<Entry> result = new ArrayList<>();
        if (text == null || text.isEmpty()) return result;
        Entry current = null;
        for (String line : text.split("\\r?\\n", -1)) {
            if (line.isEmpty()) continue;
            Matcher start = ENTRY_START.matcher(line);
            if (start.matches()) {
                if (current != null) result.add(current);
                current = new Entry(start.group(1) + " " + start.group(2));
            } else if (current == null) {
                current = new Entry(line);
            } else {
                current.append(line);
            }
        }
        if (current != null) result.add(current);
        return result;
    }

    private static String canonicalKey(Entry entry) {
        String[] lines = entry.raw.split("\\n", -1);
        if (lines.length == 0) return "";
        String firstLine = lines[0];
        Matcher dated = ENTRY_START.matcher(firstLine);
        if (dated.matches()) firstLine = dated.group(2);

        Matcher source = SOURCE_PREFIX.matcher(firstLine);
        if (source.matches()) firstLine = source.group(1);
        Matcher tag = LOGGER_TAG.matcher(firstLine);
        if (tag.matches() && !isExceptionName(tag.group(1))) firstLine = tag.group(2);

        StringBuilder key = new StringBuilder(normalize(firstLine));
        for (int i = 1; i < lines.length; i++) {
            String continuation = lines[i].trim();
            Matcher exception = EXCEPTION_SUMMARY.matcher(continuation);
            if (exception.matches()) {
                key.append('|').append(normalize(exception.group(1) + ": "
                        + (exception.group(2) == null ? "" : exception.group(2))));
                break;
            }
        }
        return key.toString();
    }

    private static boolean isExceptionName(String value) {
        return value.endsWith("Exception") || value.endsWith("Error");
    }

    private static String normalize(String value) {
        if (value == null) return "";
        return value.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    private static boolean trim(LinkedHashMap<String, Entry> entries) {
        boolean changed = false;
        while (entries.size() > MAX_ENTRIES || characterCount(entries) > MAX_FILE_CHARS) {
            Iterator<Map.Entry<String, Entry>> iterator = entries.entrySet().iterator();
            if (!iterator.hasNext()) break;
            iterator.next();
            iterator.remove();
            changed = true;
        }
        return changed;
    }

    private static int characterCount(LinkedHashMap<String, Entry> entries) {
        int count = 0;
        for (Entry entry : entries.values()) {
            count += entry.raw.length() + 1;
            if (count > MAX_FILE_CHARS) return count;
        }
        return count;
    }

    private static String render(LinkedHashMap<String, Entry> entries) {
        StringBuilder result = new StringBuilder(Math.min(MAX_FILE_CHARS, characterCount(entries)));
        for (Entry entry : entries.values()) {
            if (result.length() > 0) result.append('\n');
            result.append(entry.raw);
        }
        if (result.length() > 0) result.append('\n');
        return result.toString();
    }

    private static void writeState(Context context, String fileName, FileState state) {
        if (!LogFileStorage.replaceContents(context, fileName, render(state.entries))) {
            Log.e("LogMerger", "Could not compact " + fileName + "; keeping the existing file intact");
        }
    }

    private static boolean isLogFile(String fileName) {
        return "log.txt".equals(fileName) || "cloudflare_log.txt".equals(fileName);
    }

    private static final class FileState {
        final LinkedHashMap<String, Entry> entries;
        FileState(LinkedHashMap<String, Entry> entries) { this.entries = entries; }
    }

    private static final class Entry {
        String raw;
        Entry(String raw) {
            this.raw = raw.length() > MAX_ENTRY_CHARS
                    ? raw.substring(0, MAX_ENTRY_CHARS) + "\n[entry truncated]" : raw;
        }
        void append(String line) {
            if (raw.length() >= MAX_ENTRY_CHARS) return;
            int remaining = MAX_ENTRY_CHARS - raw.length();
            raw += "\n" + line.substring(0, Math.min(line.length(), remaining));
        }
    }
}
