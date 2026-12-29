package studio.topt.webserver.util;

import android.content.Context;
import android.util.Log;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import studio.topt.webserver.storage.LogFileStorage;

public final class LogMerger {
    private static final String[] LOG_FILES = {"log.txt", "cloudflare_log.txt"};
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
        if (trim(state.entries)) writeState(context, fileName, state);
        else LogFileStorage.append(context, fileName, incoming.raw + "\n");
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
        if (trimmed || !render(entries).equals(existing)) writeState(context, fileName, state);
        return state;
    }

    private static List<Entry> parse(String text) {
        List<Entry> result = new ArrayList<>();
        if (text == null || text.isEmpty()) return result;
        Entry current = null;
        int lineStart = 0;
        while (lineStart <= text.length()) {
            int lineEnd = text.indexOf('\n', lineStart);
            if (lineEnd < 0) lineEnd = text.length();
            String line = text.substring(lineStart, lineEnd);
            if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
            if (!line.isEmpty()) {
                String datedEntry = parseEntryStart(line);
                if (datedEntry != null) {
                    if (current != null) result.add(current);
                    current = new Entry(datedEntry);
                } else if (current == null) current = new Entry(line);
                else current.append(line);
            }
            if (lineEnd == text.length()) break;
            lineStart = lineEnd + 1;
        }
        if (current != null) result.add(current);
        return result;
    }

    private static String parseEntryStart(String line) {
        if (line == null || line.length() < 11) return null;
        if (!isDigit(line.charAt(0)) || !isDigit(line.charAt(1))
                || !isDigit(line.charAt(2)) || !isDigit(line.charAt(3))
                || line.charAt(4) != '-' || !isDigit(line.charAt(5))
                || !isDigit(line.charAt(6)) || line.charAt(7) != '-'
                || !isDigit(line.charAt(8)) || !isDigit(line.charAt(9))) return null;
        int separator = 10;
        char separatorChar = line.charAt(separator);
        int contentStart;
        if (separatorChar == 'T') {
            int end = timestampEnd(line, separator + 1);
            if (end < 0) return null;
            contentStart = skipWhitespace(line, end);
        } else if (separatorChar == ' ') {
            int end = timestampEnd(line, separator + 1);
            contentStart = end >= 0 ? skipWhitespace(line, end) : skipWhitespace(line, separator);
        } else if (isWhitespace(separatorChar)) {
            contentStart = skipWhitespace(line, separator);
        } else return null;
        return line.substring(0, 10) + " " + line.substring(contentStart);
    }

    private static int timestampEnd(String value, int start) {
        if (start + 8 >= value.length()) return -1;
        if (!isDigit(value.charAt(start)) || !isDigit(value.charAt(start + 1))
                || value.charAt(start + 2) != ':'
                || !isDigit(value.charAt(start + 3)) || !isDigit(value.charAt(start + 4))
                || value.charAt(start + 5) != ':'
                || !isDigit(value.charAt(start + 6)) || !isDigit(value.charAt(start + 7))) return -1;
        int end = start + 8;
        if (end < value.length() && value.charAt(end) == '.') {
            int fractionStart = ++end;
            while (end < value.length() && isDigit(value.charAt(end)) && end - fractionStart < 3) end++;
            if (end == fractionStart || (end < value.length() && isDigit(value.charAt(end)))) return -1;
        }
        return end < value.length() && isWhitespace(value.charAt(end)) ? end : -1;
    }

    private static String canonicalKey(Entry entry) {
        int firstLineEnd = entry.raw.indexOf('\n');
        String firstLine = firstLineEnd < 0 ? entry.raw : entry.raw.substring(0, firstLineEnd);
        String dated = parseEntryStart(firstLine);
        if (dated != null && dated.length() >= 11) firstLine = dated.substring(11);
        firstLine = stripSourcePrefix(firstLine);
        String tag = loggerTag(firstLine);
        if (tag != null && !isExceptionName(tag)) firstLine = stripLoggerTag(firstLine, tag);
        StringBuilder key = new StringBuilder(normalize(firstLine));
        int lineStart = firstLineEnd < 0 ? entry.raw.length() : firstLineEnd + 1;
        while (lineStart < entry.raw.length()) {
            int lineEnd = entry.raw.indexOf('\n', lineStart);
            if (lineEnd < 0) lineEnd = entry.raw.length();
            String exception = parseExceptionSummary(entry.raw.substring(lineStart, lineEnd).trim());
            if (exception != null) {
                key.append('|').append(normalize(exception));
                break;
            }
            lineStart = lineEnd + 1;
        }
        return key.toString();
    }

    private static String stripSourcePrefix(String value) {
        if (!value.startsWith("[Source:")) return value;
        int close = value.indexOf(']', 8);
        if (close < 0 || close - 8 < 1 || close - 8 > 180) return value;
        return value.substring(skipWhitespace(value, close + 1));
    }

    private static String loggerTag(String value) {
        if (value.isEmpty() || value.charAt(0) != '[') return null;
        int close = value.indexOf(']');
        if (close < 2 || close > 121) return null;
        for (int i = 1; i < close; i++) {
            char c = value.charAt(i);
            if (!((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '.' || c == '/' || c == '-')) return null;
        }
        return value.substring(1, close);
    }

    private static String stripLoggerTag(String value, String tag) {
        return value.substring(skipWhitespace(value, tag.length() + 2));
    }

    private static String parseExceptionSummary(String value) {
        if (value == null || value.isEmpty()) return null;
        String candidate = value;
        if (candidate.startsWith("Caused by:")) candidate = candidate.substring(10).trim();
        if (candidate.isEmpty()) return null;
        char first = candidate.charAt(0);
        if (!isAsciiLetter(first) && first != '_' && first != '$') return null;
        int nameEnd = 1;
        while (nameEnd < candidate.length()) {
            char c = candidate.charAt(nameEnd);
            if (!isAsciiLetter(c) && !isDigit(c) && c != '_' && c != '.' && c != '$') break;
            nameEnd++;
        }
        String name = candidate.substring(0, nameEnd);
        if (!isExceptionName(name)) return null;
        if (nameEnd < candidate.length() && candidate.charAt(nameEnd) != ':') return null;
        String detail = nameEnd < candidate.length()
                ? candidate.substring(skipWhitespace(candidate, nameEnd + 1)) : "";
        return name + ": " + detail;
    }

    private static boolean isExceptionName(String value) {
        return value.endsWith("Exception") || value.endsWith("Error");
    }

    private static String normalize(String value) {
        if (value == null || value.isEmpty()) return "";
        StringBuilder normalized = new StringBuilder(value.length());
        boolean pendingSpace = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (isWhitespace(c)) {
                if (normalized.length() > 0) pendingSpace = true;
            } else {
                if (pendingSpace) normalized.append(' ');
                normalized.append(c);
                pendingSpace = false;
            }
        }
        return normalized.toString().toLowerCase(Locale.ROOT);
    }

    private static int skipWhitespace(String value, int start) {
        int index = start;
        while (index < value.length() && isWhitespace(value.charAt(index))) index++;
        return index;
    }

    private static boolean isWhitespace(char value) {
        return value == ' ' || value == '\t' || value == '\n' || value == '\r'
                || value == '\f' || value == '\u000B';
    }

    private static boolean isDigit(char value) {
        return value >= '0' && value <= '9';
    }

    private static boolean isAsciiLetter(char value) {
        return (value >= 'A' && value <= 'Z') || (value >= 'a' && value <= 'z');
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
