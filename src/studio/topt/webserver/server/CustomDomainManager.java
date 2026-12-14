package studio.topt.webserver.server;

import studio.topt.webserver.util.AppLogger;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Persists the list of custom domain -> folder mappings ("virtual hosts") and
 * provides lookup by hostname. Backed by a small JSON file, written atomically
 * the same way SettingsManager writes webserver_settings.json.
 *
 * The in-memory cache is read on every incoming HTTP request and every DNS
 * query, so lookups here must stay cheap and lock-free; mutations (add/remove/
 * setEnabled) are rare (user-initiated) and take a lock and rebuild the list.
 */
public class CustomDomainManager {
    private static final String TAG = "CustomDomainManager";
    private static final String DOMAINS_FILE = "custom_domains.json";

    // A conservative hostname-label pattern: labels are alphanumeric (with
    // internal hyphens allowed), separated by dots. Good enough to reject
    // obviously-wrong input without being a full RFC 1035 validator.
    private static final Pattern DOMAIN_PATTERN =
            Pattern.compile("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)*");

    public static final class DomainEntry {
        public final String domain; // normalized: lowercase, no port, no trailing dot
        public final String path;   // absolute filesystem path
        public final boolean enabled;

        public DomainEntry(String domain, String path, boolean enabled) {
            this.domain = domain;
            this.path = path;
            this.enabled = enabled;
        }
    }

    private static volatile List<DomainEntry> cache = null;
    private static final Object lock = new Object();

    private CustomDomainManager() {}

    public static List<DomainEntry> getAll(Context context) {
        List<DomainEntry> c = cache;
        if (c != null) return c;
        synchronized (lock) {
            if (cache == null) cache = load(context);
            return cache;
        }
    }

    /**
     * Looks up a Host header (e.g. "mywebsite.local" or "mywebsite.local:9999")
     * or a bare DNS question name against the configured, enabled domains.
     * Returns null if nothing matches - callers should fall back to normal
     * behavior in that case, not treat it as an error.
     */
    public static DomainEntry match(Context context, String hostOrHeader) {
        String name = normalizeHost(hostOrHeader);
        if (name == null || name.isEmpty()) return null;
        for (DomainEntry e : getAll(context)) {
            if (e.enabled && e.domain.equals(name)) return e;
        }
        return null;
    }

    public static boolean hasAnyEnabled(Context context) {
        for (DomainEntry e : getAll(context)) {
            if (e.enabled) return true;
        }
        return false;
    }

    public static String normalizeHost(String hostHeader) {
        if (hostHeader == null) return null;
        String h = hostHeader.trim();
        if (h.isEmpty()) return null;
        if (h.startsWith("[")) {
            int end = h.indexOf(']');
            if (end == -1) return null;
            h = h.substring(0, end + 1);
        } else {
            int colon = h.indexOf(':');
            if (colon != -1) h = h.substring(0, colon);
        }
        h = h.toLowerCase(Locale.ROOT);
        while (h.endsWith(".") && h.length() > 1) h = h.substring(0, h.length() - 1);
        return h;
    }

    public static boolean isValidDomainName(String domain) {
        String norm = normalizeHost(domain);
        return norm != null && !norm.isEmpty() && norm.length() <= 253 && DOMAIN_PATTERN.matcher(norm).matches();
    }

    /** Adds a new mapping, or replaces the path/enabled state of an existing one with the same name. */
    public static boolean add(Context context, String domain, String path) {
        if (!isValidDomainName(domain) || path == null || path.isEmpty()) return false;
        String norm = normalizeHost(domain);
        synchronized (lock) {
            List<DomainEntry> list = new ArrayList<>(getAll(context));
            boolean replaced = false;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).domain.equals(norm)) {
                    list.set(i, new DomainEntry(norm, path, true));
                    replaced = true;
                    break;
                }
            }
            if (!replaced) list.add(new DomainEntry(norm, path, true));
            save(context, list);
        }
        return true;
    }

    public static void remove(Context context, String domain) {
        String norm = normalizeHost(domain);
        if (norm == null) return;
        synchronized (lock) {
            List<DomainEntry> list = new ArrayList<>(getAll(context));
            Iterator<DomainEntry> it = list.iterator();
            while (it.hasNext()) {
                if (it.next().domain.equals(norm)) it.remove();
            }
            save(context, list);
        }
    }

    public static void setEnabled(Context context, String domain, boolean enabled) {
        String norm = normalizeHost(domain);
        if (norm == null) return;
        synchronized (lock) {
            List<DomainEntry> list = new ArrayList<>(getAll(context));
            for (int i = 0; i < list.size(); i++) {
                DomainEntry e = list.get(i);
                if (e.domain.equals(norm)) {
                    list.set(i, new DomainEntry(e.domain, e.path, enabled));
                    break;
                }
            }
            save(context, list);
        }
    }

    private static File getFile(Context context) {
        return new File(context.getFilesDir(), DOMAINS_FILE);
    }

    private static List<DomainEntry> load(Context context) {
        List<DomainEntry> list = new ArrayList<>();
        File file = getFile(context);
        if (!file.exists()) return list;
        try (FileInputStream fis = new FileInputStream(file)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] data = new byte[4096];
            int n;
            while ((n = fis.read(data)) != -1) buf.write(data, 0, n);
            String content = buf.toString("UTF-8");
            if (content.isEmpty()) return list;
            JSONArray arr = new JSONArray(content);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String domain = normalizeHost(o.optString("domain", ""));
                String path = o.optString("path", "");
                boolean enabled = o.optBoolean("enabled", true);
                if (domain != null && !domain.isEmpty() && !path.isEmpty()) {
                    list.add(new DomainEntry(domain, path, enabled));
                }
            }
        } catch (Exception e) {
            AppLogger.log(TAG, "Failed to load custom domains", e);
        }
        return list;
    }

    // Same atomic write-then-rename approach as SettingsManager, so a crash or
    // kill mid-write can never leave custom_domains.json half-written.
    private static void save(Context context, List<DomainEntry> list) {
        JSONArray arr = new JSONArray();
        try {
            for (DomainEntry e : list) {
                JSONObject o = new JSONObject();
                o.put("domain", e.domain);
                o.put("path", e.path);
                o.put("enabled", e.enabled);
                arr.put(o);
            }
        } catch (JSONException ignored) {}

        File file = getFile(context);
        File tempFile = new File(context.getFilesDir(), DOMAINS_FILE + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tempFile)) {
            fos.write(arr.toString().getBytes("UTF-8"));
            fos.flush();
            fos.getFD().sync();
        } catch (IOException e) {
            tempFile.delete();
            AppLogger.log(TAG, "Failed to save custom domains", e);
            return;
        }
        if (!tempFile.renameTo(file)) {
            try (FileInputStream fis = new FileInputStream(tempFile);
                 FileOutputStream fos = new FileOutputStream(file)) {
                byte[] buf = new byte[4096];
                int len;
                while ((len = fis.read(buf)) != -1) fos.write(buf, 0, len);
                fos.flush();
                fos.getFD().sync();
                tempFile.delete();
            } catch (IOException e) {
                AppLogger.log(TAG, "Failed to finalize custom domains save", e);
                cache = list;
                return;
            }
        }
        // Publish last: readers on other threads only ever see a fully-formed
        // list, either the previous one or this one, never a partial mutation.
        cache = list;
    }
}
