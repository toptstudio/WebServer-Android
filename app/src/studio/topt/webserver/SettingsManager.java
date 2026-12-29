package studio.topt.webserver;

import android.content.Context;
import android.util.AtomicFile;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import studio.topt.webserver.cloudflare.CloudflareConfigStore;
import studio.topt.webserver.cloudflare.CloudflareLogger;
import studio.topt.webserver.cloudflare.CloudflareSecretStore;

public class SettingsManager {
  private static final String SETTINGS_FILE = "webserver_settings.json";
  private static final String LEGACY_CLOUDFLARE_API_FILE = "cloudflare_api_settings.json";
  private static final String LEGACY_CLOUDFLARE_WORKER_FILE = "cloudflare_worker_settings.json";

  private SettingsManager() {}

  public static synchronized JSONObject loadSettings(Context context) {
    Context app = appContext(context);
    File directory = app.getFilesDir();
    File settingsFile = new File(directory, SETTINGS_FILE);
    JSONObject settings = defaultSettings();
    boolean mainCorrupt = false;
    if (settingsFile.isFile()) {
      try (FileInputStream input = new FileInputStream(settingsFile)) {
        String content = readAll(input);
        if (content.trim().isEmpty()) throw new JSONException("Settings file is empty");
        settings = new JSONObject(content);
      } catch (Exception e) {
        settings = defaultSettings();
        mainCorrupt = true;
      }
    }
    JSONObject api = new JSONObject();
    JSONObject worker = new JSONObject();
    boolean cloudflareConfigCorrupt = false;
    try {
      api = CloudflareConfigStore.readSection(app, CloudflareConfigStore.API_SECTION);
      worker = CloudflareConfigStore.readSection(app, CloudflareConfigStore.WORKER_SECTION);
    } catch (Exception e) {
      cloudflareConfigCorrupt = true;
    }
    File legacyApiFile = new File(directory, LEGACY_CLOUDFLARE_API_FILE);
    File legacyWorkerFile = new File(directory, LEGACY_CLOUDFLARE_WORKER_FILE);
    JSONObject legacyApi = new JSONObject();
    JSONObject legacyWorker = new JSONObject();
    if (!cloudflareConfigCorrupt) {
      try {
        legacyApi = readOptionalJson(legacyApiFile);
        legacyWorker = readOptionalJson(legacyWorkerFile);
      } catch (Exception e) {
        cloudflareConfigCorrupt = true;
      }
    }
    List<String> legacyMainKeys = new ArrayList<>();
    Iterator<String> iterator = settings.keys();
    while (iterator.hasNext()) {
      String key = iterator.next();
      if (key != null && key.startsWith("cloudflare_")) {
        legacyMainKeys.add(key);
        if (!"cloudflare_logs".equals(key)) {
          try {
            (isApiSetting(key) ? legacyApi : legacyWorker).put(key, settings.opt(key));
          } catch (JSONException ignored) {
          }
        }
      }
    }
    JSONArray legacyCloudflareLogs = settings.optJSONArray("cloudflare_logs");
    boolean hasLegacyConfig =
        legacyApiFile.isFile() || legacyWorkerFile.isFile() || !legacyMainKeys.isEmpty();
    if (hasLegacyConfig && !cloudflareConfigCorrupt) {
      boolean saved = CloudflareConfigStore.mergeLegacySections(app, legacyApi, legacyWorker);
      if (saved) {
        if (legacyApiFile.isFile()) legacyApiFile.delete();
        if (legacyWorkerFile.isFile()) legacyWorkerFile.delete();
        for (String key : legacyMainKeys) settings.remove(key);
        boolean cleanedMain = legacyMainKeys.isEmpty() || writeJsonAtomic(settingsFile, settings);
        if (cleanedMain && legacyCloudflareLogs != null && legacyCloudflareLogs.length() > 0) {
          CloudflareLogger.importLegacyEntries(app, legacyCloudflareLogs);
        }
        try {
          api = CloudflareConfigStore.readSection(app, CloudflareConfigStore.API_SECTION);
          worker = CloudflareConfigStore.readSection(app, CloudflareConfigStore.WORKER_SECTION);
        } catch (Exception ignored) {
          cloudflareConfigCorrupt = true;
        }
      }
    }
    if (!cloudflareConfigCorrupt && CloudflareSecretStore.hasLegacyStorage(app)) {
      try {
        CloudflareSecretStore.migrateLegacyStorage(app);
      } catch (Exception e) {
        cloudflareConfigCorrupt = true;
      }
    }
    mergeInto(settings, api);
    mergeInto(settings, worker);
    ensureDefaults(settings);
    if (mainCorrupt) {
      try {
        settings.put("secure_mode_corrupt", true);
      } catch (JSONException ignored) {
      }
    }
    if (cloudflareConfigCorrupt) {
      try {
        settings.put("cloudflare_config_corrupt", true);
      } catch (JSONException ignored) {
      }
    }
    return settings;
  }

  public static synchronized void updateSetting(Context context, String key, Object value) {
    if (context == null || key == null || key.trim().isEmpty()) return;
    JSONObject settings = loadSettings(context);
    try {
      settings.put(key, value);
      saveSettings(context, settings);
    } catch (JSONException ignored) {
    }
  }

  public static synchronized void saveSettings(Context context, JSONObject json) {
    if (context == null || json == null) return;
    Context app = appContext(context);
    File settingsFile = new File(app.getFilesDir(), SETTINGS_FILE);
    JSONObject general = new JSONObject();
    JSONObject apiPatch = new JSONObject();
    JSONObject workerPatch = new JSONObject();
    List<String> keys = new ArrayList<>();
    Iterator<String> iterator = json.keys();
    while (iterator.hasNext()) keys.add(iterator.next());
    for (String key : keys) {
      Object value = json.opt(key);
      try {
        if (key == null || value == null || value == JSONObject.NULL) continue;
        if (key.startsWith("cloudflare_")) {
          if ("cloudflare_logs".equals(key) || "cloudflare_config_corrupt".equals(key)) continue;
          (isApiSetting(key) ? apiPatch : workerPatch).put(key, value);
        } else {
          general.put(key, value);
        }
      } catch (JSONException ignored) {
      }
    }
    if ((apiPatch.length() > 0 || workerPatch.length() > 0)
        && !CloudflareConfigStore.updateSections(app, apiPatch, workerPatch)) {
      return;
    }
    writeJsonAtomic(settingsFile, general);
  }

  private static boolean isApiSetting(String key) {
    return "cloudflare_account_id".equals(key)
        || "cloudflare_zone_id".equals(key)
        || "cloudflare_zone_name".equals(key)
        || "cloudflare_api_account_email".equals(key);
  }

  private static JSONObject defaultSettings() {
    JSONObject json = new JSONObject();
    ensureDefaults(json);
    return json;
  }

  private static void ensureDefaults(JSONObject json) {
    try {
      if (!json.has("port")) json.put("port", 9999);
      if (!json.has("ip")) json.put("ip", "0.0.0.0");
      if (!json.has("https_enabled")) json.put("https_enabled", false);
      if (!json.has("storage_path")) json.put("storage_path", "");
      if (!json.has("legacy_picker_last_path")) json.put("legacy_picker_last_path", "");
      if (!json.has("server_running")) json.put("server_running", false);
      if (!json.has("username")) json.put("username", "");
      if (!json.has("discovery_active")) json.put("discovery_active", false);
      if (!json.has("mode")) json.put("mode", "normal");
      if (!json.has("host_html")) json.put("host_html", false);
      if (!json.has("host_php")) json.put("host_php", false);
      if (!json.has("local_dns_enabled")) json.put("local_dns_enabled", false);
      if (!json.has("dns_upstream")) json.put("dns_upstream", "8.8.8.8");
    } catch (JSONException ignored) {
    }
  }

  private static JSONObject readOptionalJson(File file) throws Exception {
    if (file == null || !file.isFile()) return new JSONObject();
    try (FileInputStream input = new FileInputStream(file)) {
      String content = readAll(input);
      if (content.trim().isEmpty())
        throw new JSONException("Legacy Cloudflare settings file is empty");
      return new JSONObject(content);
    }
  }

  private static void mergeInto(JSONObject destination, JSONObject source) {
    if (destination == null || source == null) return;
    Iterator<String> iterator = source.keys();
    while (iterator.hasNext()) {
      String key = iterator.next();
      Object value = source.opt(key);
      try {
        if (value != null && value != JSONObject.NULL) destination.put(key, value);
      } catch (JSONException ignored) {
      }
    }
  }

  private static boolean writeJsonAtomic(File file, JSONObject json) {
    AtomicFile atomic = new AtomicFile(file);
    FileOutputStream output = null;
    try {
      output = atomic.startWrite();
      output.write(json.toString().getBytes("UTF-8"));
      output.flush();
      output.getFD().sync();
      atomic.finishWrite(output);
      return true;
    } catch (Exception e) {
      if (output != null) atomic.failWrite(output);
      return false;
    }
  }

  private static Context appContext(Context context) {
    if (context == null) throw new IllegalArgumentException("Context is required");
    Context app = context.getApplicationContext();
    return app == null ? context : app;
  }

  private static String readAll(InputStream input) throws IOException {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    byte[] data = new byte[4096];
    int count;
    while ((count = input.read(data)) != -1) buffer.write(data, 0, count);
    return buffer.toString("UTF-8");
  }
}
