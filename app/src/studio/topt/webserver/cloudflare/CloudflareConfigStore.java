package studio.topt.webserver.cloudflare;

import android.content.Context;
import android.util.AtomicFile;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import org.json.JSONException;
import org.json.JSONObject;

public final class CloudflareConfigStore {
  public static final String FILE_NAME = "cloudflare_settings.json";
  public static final String API_SECTION = "api";
  public static final String WORKER_SECTION = "worker";
  public static final String CREDENTIALS_SECTION = "credentials";
  private static final int SCHEMA_VERSION = 1;

  private CloudflareConfigStore() {}

  public static synchronized JSONObject readRoot(Context context) throws Exception {
    File file = configFile(context);
    if (!file.isFile()) return newRoot();
    AtomicFile atomic = new AtomicFile(file);
    try (InputStream input = atomic.openRead()) {
      ByteArrayOutputStream output = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int count;
      while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
      JSONObject root = new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
      int version = root.optInt("schema_version", SCHEMA_VERSION);
      if (version != SCHEMA_VERSION) {
        throw new SecurityException("Unsupported Cloudflare settings schema: " + version);
      }
      return root;
    } catch (JSONException e) {
      throw new SecurityException(
          "Cloudflare settings JSON is damaged; refusing to overwrite it", e);
    }
  }

  public static synchronized JSONObject readSection(Context context, String section)
      throws Exception {
    JSONObject root = readRoot(context);
    JSONObject value = root.optJSONObject(section);
    return value == null ? new JSONObject() : copy(value);
  }

  public static synchronized boolean updateSections(
      Context context, JSONObject apiValues, JSONObject workerValues) {
    try {
      JSONObject root = readRoot(context);
      JSONObject api = ensureSection(root, API_SECTION);
      JSONObject worker = ensureSection(root, WORKER_SECTION);
      merge(api, apiValues);
      merge(worker, workerValues);
      return writeRoot(context, root);
    } catch (Exception e) {
      return false;
    }
  }

  public static synchronized boolean mergeLegacySections(
      Context context, JSONObject legacyApi, JSONObject legacyWorker) {
    try {
      JSONObject root = readRoot(context);
      JSONObject api = ensureSection(root, API_SECTION);
      JSONObject worker = ensureSection(root, WORKER_SECTION);
      mergeMissing(api, legacyApi);
      mergeMissing(worker, legacyWorker);
      return writeRoot(context, root);
    } catch (Exception e) {
      return false;
    }
  }

  public static synchronized JSONObject readCredentials(Context context) throws Exception {
    JSONObject root = readRoot(context);
    JSONObject credentials = root.optJSONObject(CREDENTIALS_SECTION);
    return credentials == null ? null : copy(credentials);
  }

  public static synchronized boolean writeCredentials(Context context, JSONObject envelope)
      throws Exception {
    if (envelope == null)
      throw new IllegalArgumentException("Encrypted credential envelope is required");
    JSONObject root = readRoot(context);
    root.put(CREDENTIALS_SECTION, copy(envelope));
    if (!writeRoot(context, root)) throw new IOException("Could not save cloudflare_settings.json");
    return true;
  }

  public static synchronized boolean removeCredentials(Context context) {
    try {
      JSONObject root = readRoot(context);
      root.remove(CREDENTIALS_SECTION);
      return writeRoot(context, root);
    } catch (Exception e) {
      return false;
    }
  }

  public static synchronized boolean hasCredentials(Context context) {
    try {
      JSONObject root = readRoot(context);
      JSONObject credentials = root.optJSONObject(CREDENTIALS_SECTION);
      return credentials != null && credentials.length() > 0;
    } catch (Exception e) {
      return false;
    }
  }

  private static JSONObject newRoot() throws JSONException {
    JSONObject root = new JSONObject();
    root.put("schema_version", SCHEMA_VERSION);
    root.put(API_SECTION, new JSONObject());
    root.put(WORKER_SECTION, new JSONObject());
    return root;
  }

  private static JSONObject ensureSection(JSONObject root, String name) throws JSONException {
    JSONObject section = root.optJSONObject(name);
    if (section == null) {
      section = new JSONObject();
      root.put(name, section);
    }
    return section;
  }

  private static void merge(JSONObject destination, JSONObject source) throws JSONException {
    if (destination == null || source == null) return;
    Iterator<String> iterator = source.keys();
    while (iterator.hasNext()) {
      String key = iterator.next();
      Object value = source.opt(key);
      if (value != null && value != JSONObject.NULL) destination.put(key, value);
    }
  }

  private static void mergeMissing(JSONObject destination, JSONObject source) throws JSONException {
    if (destination == null || source == null) return;
    Iterator<String> iterator = source.keys();
    while (iterator.hasNext()) {
      String key = iterator.next();
      Object value = source.opt(key);
      if (!destination.has(key) && value != null && value != JSONObject.NULL) {
        destination.put(key, value);
      }
    }
  }

  private static boolean writeRoot(Context context, JSONObject root) {
    AtomicFile atomic = new AtomicFile(configFile(context));
    FileOutputStream output = null;
    try {
      output = atomic.startWrite();
      output.write(root.toString().getBytes(StandardCharsets.UTF_8));
      output.flush();
      output.getFD().sync();
      atomic.finishWrite(output);
      return true;
    } catch (Exception e) {
      if (output != null) atomic.failWrite(output);
      return false;
    }
  }

  private static JSONObject copy(JSONObject source) throws JSONException {
    return new JSONObject(source.toString());
  }

  private static File configFile(Context context) {
    Context app = context.getApplicationContext();
    if (app == null) app = context;
    return new File(app.getFilesDir(), FILE_NAME);
  }
}
