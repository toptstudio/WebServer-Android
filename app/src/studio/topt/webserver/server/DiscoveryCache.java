package studio.topt.webserver.server;

import android.content.Context;
import android.util.AtomicFile;
import studio.topt.webserver.util.AppLogger;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.InetAddress;
import java.net.Inet6Address;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DiscoveryCache {
    private static final String CACHE_FILE = "discovery_cache.json";
    private static final int MAX_ENTRIES = 50;
    private static final long MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final long ALLOWED_FUTURE_SKEW_MS = 5L * 60L * 1000L;
    private static final Object CACHE_LOCK = new Object();

    private final File cacheFile;

    public DiscoveryCache(Context context) {
        cacheFile = new File(context.getCacheDir(), CACHE_FILE);
    }

    public static class CachedServer {
        public final String ip;
        public final int port;
        public final long lastSeen;

        public CachedServer(String ip, int port, long lastSeen) {
            this.ip = ip;
            this.port = port;
            this.lastSeen = lastSeen;
        }
    }

    public List<CachedServer> loadAll() {
        synchronized (CACHE_LOCK) {
            List<CachedServer> list = new ArrayList<>();
            if (!cacheFile.isFile()) return list;

            try {
                JSONArray array = new JSONArray(readFileToString(cacheFile));
                Map<String, CachedServer> unique = new LinkedHashMap<>();
                long now = System.currentTimeMillis();

                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.optJSONObject(i);
                    if (item == null) continue;
                    String ip = item.optString("ip", "").trim();
                    int port = item.optInt("port", 0);
                    long lastSeen = item.optLong("lastSeen", 0L);

                    if (!isValidIp(ip) || port < 1 || port > 65535
                            || lastSeen <= 0L
                            || lastSeen > now + ALLOWED_FUTURE_SKEW_MS
                            || now - lastSeen > MAX_AGE_MS) {
                        continue;
                    }

                    String key = endpointKey(ip, port);
                    CachedServer previous = unique.get(key);
                    if (previous == null || lastSeen > previous.lastSeen) {
                        unique.put(key, new CachedServer(ip, port, lastSeen));
                    }
                }

                list.addAll(unique.values());
                sortNewestFirst(list);
                if (list.size() > MAX_ENTRIES) {
                    list = new ArrayList<>(list.subList(0, MAX_ENTRIES));
                }

                if (list.size() != array.length()) {
                    saveListLocked(list);
                }
            } catch (Exception e) {
                AppLogger.log("DiscoveryCache", "Invalid discovery cache; clearing it", e);
                new AtomicFile(cacheFile).delete();
                return new ArrayList<>();
            }
            return list;
        }
    }

    public void addOrUpdate(String ip, int port, long lastSeen) {
        if (!isValidIp(ip) || port < 1 || port > 65535 || lastSeen <= 0L) return;
        synchronized (CACHE_LOCK) {
            List<CachedServer> list = loadAllLocked();
            String key = endpointKey(ip, port);
            Iterator<CachedServer> iterator = list.iterator();
            while (iterator.hasNext()) {
                CachedServer current = iterator.next();
                if (endpointKey(current.ip, current.port).equals(key)) {
                    iterator.remove();
                }
            }
            list.add(new CachedServer(ip, port, lastSeen));
            sortNewestFirst(list);
            if (list.size() > MAX_ENTRIES) {
                list = new ArrayList<>(list.subList(0, MAX_ENTRIES));
            }
            saveListLocked(list);
        }
    }

    public void remove(String ip, int port) {
        if (ip == null || port < 1 || port > 65535) return;
        synchronized (CACHE_LOCK) {
            List<CachedServer> list = loadAllLocked();
            String key = endpointKey(ip, port);
            boolean changed = false;
            Iterator<CachedServer> iterator = list.iterator();
            while (iterator.hasNext()) {
                CachedServer current = iterator.next();
                if (endpointKey(current.ip, current.port).equals(key)) {
                    iterator.remove();
                    changed = true;
                }
            }
            if (changed) saveListLocked(list);
        }
    }

    private List<CachedServer> loadAllLocked() {
        List<CachedServer> list = new ArrayList<>();
        if (!cacheFile.isFile()) return list;
        try {
            JSONArray array = new JSONArray(readFileToString(cacheFile));
            long now = System.currentTimeMillis();
            Map<String, CachedServer> unique = new LinkedHashMap<>();
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                String ip = item.optString("ip", "").trim();
                int port = item.optInt("port", 0);
                long lastSeen = item.optLong("lastSeen", 0L);
                if (!isValidIp(ip) || port < 1 || port > 65535
                        || lastSeen <= 0L
                        || lastSeen > now + ALLOWED_FUTURE_SKEW_MS
                        || now - lastSeen > MAX_AGE_MS) {
                    continue;
                }
                String key = endpointKey(ip, port);
                CachedServer previous = unique.get(key);
                if (previous == null || lastSeen > previous.lastSeen) {
                    unique.put(key, new CachedServer(ip, port, lastSeen));
                }
            }
            list.addAll(unique.values());
            sortNewestFirst(list);
            if (list.size() > MAX_ENTRIES) {
                return new ArrayList<>(list.subList(0, MAX_ENTRIES));
            }
        } catch (Exception e) {
            AppLogger.log("DiscoveryCache", "Failed to read discovery cache", e);
        }
        return list;
    }

    private void saveListLocked(List<CachedServer> list) {
        JSONArray array = new JSONArray();
        for (CachedServer server : list) {
            JSONObject item = new JSONObject();
            try {
                item.put("ip", server.ip);
                item.put("port", server.port);
                item.put("lastSeen", server.lastSeen);
                array.put(item);
            } catch (Exception ignored) {}
        }

        AtomicFile atomic = new AtomicFile(cacheFile);
        FileOutputStream output = null;
        try {
            output = atomic.startWrite();
            output.write(array.toString().getBytes("UTF-8"));
            output.getFD().sync();
            atomic.finishWrite(output);
        } catch (Exception e) {
            if (output != null) atomic.failWrite(output);
            AppLogger.log("DiscoveryCache", "Failed to save discovery cache", e);
        }
    }

    private static boolean isValidIp(String ip) {
        if (ip == null || ip.isEmpty() || ip.length() > 64) return false;
        if (ip.indexOf(':') < 0) {
            String[] octets = ip.split("\\.", -1);
            if (octets.length != 4) return false;
            for (String octet : octets) {
                if (octet.isEmpty() || octet.length() > 3
                        || !octet.matches("[0-9]+")) return false;
                try {
                    int value = Integer.parseInt(octet);
                    if (value < 0 || value > 255) return false;
                } catch (NumberFormatException e) {
                    return false;
                }
            }
            return true;
        }

        String addressPart = ip;
        int zoneSeparator = addressPart.indexOf('%');
        if (zoneSeparator >= 0) {
            String zone = addressPart.substring(zoneSeparator + 1);
            if (zone.isEmpty() || !zone.matches("[A-Za-z0-9_.-]{1,32}")) return false;
            addressPart = addressPart.substring(0, zoneSeparator);
        }
        if (!addressPart.matches("[0-9A-Fa-f:.]+")) return false;
        try {
            return InetAddress.getByName(addressPart) instanceof Inet6Address;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    private static String endpointKey(String ip, int port) {
        return ip.toLowerCase(java.util.Locale.ROOT) + ":" + port;
    }

    private static void sortNewestFirst(List<CachedServer> list) {
        Collections.sort(list, (first, second) ->
                Long.compare(second.lastSeen, first.lastSeen));
    }

    private static String readFileToString(File file) throws Exception {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int length;
            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }
            return output.toString("UTF-8");
        }
    }
}
