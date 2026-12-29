package studio.topt.webserver.util;
import android.content.Context;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import studio.topt.webserver.cloudflare.CloudflareLogger;
import studio.topt.webserver.storage.LogFileStorage;

public final class LogMerger {
    private static final Pattern LOG_LINE = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2})(?:[ T]\\d{2}:\\d{2}:\\d{2}(?:\\.\\d{1,3})?)?\\s+(.*)$");
    private static final Pattern SOURCE_PREFIX = Pattern.compile("^\\[Source:([^\\]]{1,180})\\]\\s*(.*)$");
    private static final Pattern TAG_PREFIX = Pattern.compile("^\\[[^\\]]{1,180}\\]\\s*(.*)$");
    private static final int MAX_INPUT_LINES = 5000;
    private static final int MAX_ENTRY_CHARS = 16000;
    private static final int MAX_OUTPUT_CHARS = 200000;

    private LogMerger() {}

    public static String readLatest(Context context, int maxEntries) {
        if (context == null || maxEntries <= 0) return "";
        int lineLimit = (int) Math.min(MAX_INPUT_LINES, Math.max(100L, (long) maxEntries * 8L));
        String appLog = LogFileStorage.readLatest(context, "log.txt", lineLimit);
        String cloudflareLog = LogFileStorage.readLatest(context, "cloudflare_log.txt", lineLimit);
        if (cloudflareLog == null || cloudflareLog.isEmpty()) {
            cloudflareLog = CloudflareLogger.readLatest(context, lineLimit);
        }
        return merge(appLog, cloudflareLog, maxEntries);
    }

    public static String merge(String appLog, String cloudflareLog, int maxEntries) {
        if (maxEntries <= 0) return "";
        List<Entry> combined = new ArrayList<>();
        parse(appLog, "Application log", "log.txt", combined);
        parse(cloudflareLog, "Cloudflare log", "cloudflare_log.txt", combined);

        Map<String, Entry> firstByKey = new LinkedHashMap<>();
        List<Entry> merged = new ArrayList<>();
        for (Entry entry : combined) {
            String key = entry.date + "\u0000" + canonicalMessage(entry.message);
            Entry existing = firstByKey.get(key);
            if (existing != null && !existing.fileName.equals(entry.fileName)) {
                existing.sources.addAll(entry.sources);
                if (entry.message.length() > existing.message.length()) {
                    existing.message = entry.message;
                }
            } else {
                merged.add(entry);
                if (existing == null) firstByKey.put(key, entry);
            }
        }

        Collections.sort(merged, (left, right) -> left.date.compareTo(right.date));
        int start = Math.max(0, merged.size() - maxEntries);
        StringBuilder output = new StringBuilder();
        for (int i = start; i < merged.size(); i++) {
            Entry entry = merged.get(i);
            String header = entry.date + " [Source: " + join(entry.sources) + "] ";
            int required = header.length() + entry.message.length() + (output.length() == 0 ? 0 : 1);
            if (output.length() + required > MAX_OUTPUT_CHARS) {
                if (output.length() > 0) break;
                int allowed = Math.max(0, MAX_OUTPUT_CHARS - header.length());
                output.append(header).append(entry.message, 0, Math.min(entry.message.length(), allowed));
                break;
            }
            if (output.length() > 0) output.append('\n');
            output.append(header).append(entry.message);
        }
        return output.toString();
    }

    private static void parse(String sourceText, String fallbackSource, String fileName, List<Entry> output) {
        if (sourceText == null || sourceText.isEmpty()) return;
        Entry current = null;
        String[] lines = sourceText.split("\\r?\\n", -1);
        for (String line : lines) {
            Matcher header = LOG_LINE.matcher(line);
            if (header.matches()) {
                if (current != null) output.add(current);
                String date = header.group(1);
                String payload = header.group(2);
                String source = fallbackSource;
                Matcher sourcePrefix = SOURCE_PREFIX.matcher(payload);
                if (sourcePrefix.matches()) {
                    source = sourcePrefix.group(1).trim();
                    payload = sourcePrefix.group(2);
                }
                current = new Entry(date, fileName, source, payload);
            } else if (current != null && !line.isEmpty()) {
                current.append(line);
            }
        }
        if (current != null) output.add(current);
    }

    private static String canonicalMessage(String message) {
        if (message == null) return "";
        String firstLine = message;
        int newline = firstLine.indexOf('\n');
        if (newline >= 0) firstLine = firstLine.substring(0, newline);
        firstLine = firstLine.trim();
        Matcher tag = TAG_PREFIX.matcher(firstLine);
        while (tag.matches()) {
            firstLine = tag.group(1).trim();
            tag = TAG_PREFIX.matcher(firstLine);
        }
        firstLine = firstLine.replaceAll("\\s+\\[[A-Za-z0-9_$]*(?:Exception|Error)\\]\\s+.*$", "").trim();
        return firstLine.replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    private static String join(LinkedHashSet<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (result.length() > 0) result.append(" + ");
            result.append(value);
        }
        return result.toString();
    }

    private static final class Entry {
        final String date;
        final String fileName;
        final LinkedHashSet<String> sources = new LinkedHashSet<>();
        String message;

        Entry(String date, String fileName, String source, String message) {
            this.date = date;
            this.fileName = fileName;
            this.sources.add(source == null || source.isEmpty() ? fileName : source);
            this.message = message == null ? "" : message;
            if (this.message.length() > MAX_ENTRY_CHARS) {
                this.message = this.message.substring(0, MAX_ENTRY_CHARS) + "\n[entry truncated]";
            }
        }

        void append(String line) {
            if (message.length() >= MAX_ENTRY_CHARS) return;
            int remaining = MAX_ENTRY_CHARS - message.length();
            message += "\n" + line.substring(0, Math.min(line.length(), remaining));
        }
    }
}
