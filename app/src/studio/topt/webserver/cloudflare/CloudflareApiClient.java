package studio.topt.webserver.cloudflare;

import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class CloudflareApiClient {
  private static final String API = "https://api.cloudflare.com/client/v4";
  private static final int CONNECT_TIMEOUT_MS = 15_000;
  private static final int READ_TIMEOUT_MS = 45_000;
  private final String apiToken;

  public CloudflareApiClient(String apiToken) {
    if (apiToken == null || apiToken.trim().isEmpty())
      throw new IllegalArgumentException("Cloudflare API token is required");
    this.apiToken = apiToken.trim();
  }

  public static final class Account {
    public final String id;
    public final String name;

    public Account(String id, String name) {
      this.id = id;
      this.name = name;
    }

    @Override
    public String toString() {
      return name;
    }
  }

  public static final class Zone {
    public final String id;
    public final String name;
    public final String status;

    public Zone(String id, String name, String status) {
      this.id = id;
      this.name = name;
      this.status = status;
    }

    @Override
    public String toString() {
      return "active".equalsIgnoreCase(status) ? name : name + " · " + status;
    }
  }

  public static final class Deployment {
    public final String workerName;
    public final String versionId;
    public final String workersDevUrl;

    public Deployment(String workerName, String versionId, String workersDevUrl) {
      this.workerName = workerName;
      this.versionId = versionId;
      this.workersDevUrl = workersDevUrl;
    }
  }

  public JSONObject verifyToken() throws IOException {
    return request("GET", "/user/tokens/verify", null, null, null);
  }

  public List<Account> listAccounts() throws IOException {
    List<Account> accounts = new ArrayList<>();
    for (int page = 1; page <= 100; page++) {
      JSONObject response = request("GET", "/accounts?per_page=50&page=" + page, null, null, null);
      JSONArray items = response.optJSONArray("result");
      if (items == null) break;
      for (int i = 0; i < items.length(); i++) {
        JSONObject item = items.optJSONObject(i);
        if (item == null) continue;
        accounts.add(
            new Account(item.optString("id"), item.optString("name", "Cloudflare account")));
      }
      if (page >= totalPages(response) || items.length() == 0) break;
    }
    return accounts;
  }

  public List<Zone> listZones(String accountId) throws IOException {
    requireId(accountId, "Cloudflare account ID");
    List<Zone> zones = new ArrayList<>();
    for (int page = 1; page <= 100; page++) {
      JSONObject response =
          request(
              "GET",
              "/zones?account.id=" + encode(accountId) + "&per_page=50&page=" + page,
              null,
              null,
              null);
      JSONArray items = response.optJSONArray("result");
      if (items == null) break;
      for (int i = 0; i < items.length(); i++) {
        JSONObject item = items.optJSONObject(i);
        if (item == null) continue;
        JSONObject account = item.optJSONObject("account");
        if (account != null && !accountId.equals(account.optString("id"))) continue;
        zones.add(
            new Zone(
                item.optString("id"), item.optString("name"), item.optString("status", "unknown")));
      }
      if (page >= totalPages(response) || items.length() == 0) break;
    }
    return zones;
  }

  public Deployment deployWorker(
      String accountId,
      String workerName,
      String workerSource,
      String connectorSecret,
      boolean enableWorkersDev)
      throws IOException {
    requireId(accountId, "Cloudflare account ID");
    validateWorkerName(workerName);
    if (workerSource == null || workerSource.trim().isEmpty())
      throw new IllegalArgumentException("Worker source is empty");
    if (connectorSecret == null || connectorSecret.length() < 24)
      throw new IllegalArgumentException("Connector secret must contain at least 24 characters");
    String accountSubdomain = "";
    if (enableWorkersDev) {
      JSONObject subdomainResult =
          request("GET", "/accounts/" + encode(accountId) + "/workers/subdomain", null, null, null);
      accountSubdomain =
          subdomainResult.optJSONObject("result") == null
              ? ""
              : subdomainResult.optJSONObject("result").optString("subdomain", "");
      if (accountSubdomain.isEmpty()) {
        throw new IOException(
            "This Cloudflare account has no workers.dev subdomain yet. Create or enable one in the"
                + " Cloudflare dashboard, then retry. The app did not create a Worker.");
      }
    }
    JSONObject existingWorker = findWorker(accountId, workerName);
    String workerId = workerName;
    boolean namespaceProvisioned = false;
    if (existingWorker == null) {
      JSONObject create = new JSONObject();
      put(create, "name", workerName);
      put(create, "logpush", false);
      JSONObject subdomain = new JSONObject();
      put(subdomain, "enabled", enableWorkersDev);
      put(subdomain, "previews_enabled", false);
      put(create, "subdomain", subdomain);
      JSONArray tags = new JSONArray();
      tags.put("webserver-android-cloudflare");
      put(create, "tags", tags);
      put(create, "tail_consumers", new JSONArray());
      JSONObject created =
          request(
              "POST",
              "/accounts/" + encode(accountId) + "/workers/workers",
              "application/json",
              create.toString().getBytes(StandardCharsets.UTF_8),
              null);
      JSONObject createdResult = created.optJSONObject("result");
      if (createdResult != null) workerId = createdResult.optString("id", workerName);
    } else {
      JSONArray workerTags = existingWorker.optJSONArray("tags");
      boolean ownedWorkerMarker = false;
      if (workerTags != null) {
        for (int i = 0; i < workerTags.length(); i++) {
          if ("webserver-android-cloudflare".equals(workerTags.optString(i)))
            ownedWorkerMarker = true;
        }
      }
      if (!ownedWorkerMarker) {
        throw new IOException(
            "Worker '"
                + workerName
                + "' already exists and is not marked as a WebServer Android relay. Choose a"
                + " dedicated Worker name; the existing Worker was not modified.");
      }
      JSONObject existingSubdomain = existingWorker.optJSONObject("subdomain");
      if (existingSubdomain == null || !existingSubdomain.has("enabled")) {
        throw new IOException(
            "Cloudflare did not return the existing Worker's workers.dev setting. Choose a new"
                + " dedicated Worker name instead of changing an unverified Worker.");
      }
      if (existingSubdomain.optBoolean("enabled", false) != enableWorkersDev) {
        throw new IOException(
            "The existing WebServer Android Worker already has a different workers.dev setting."
                + " Reuse the same setting or choose a new Worker name; the existing Worker was not"
                + " modified.");
      }
      workerId = existingWorker.optString("id", workerName);
      if (!existingWorker.optString("deployed_on", "").isEmpty()) {
        JSONObject latestResponse =
            request(
                "GET",
                "/accounts/"
                    + encode(accountId)
                    + "/workers/workers/"
                    + encode(workerId)
                    + "/versions/latest",
                null,
                null,
                null);
        JSONObject latest = latestResponse.optJSONObject("result");
        JSONObject exports = latest == null ? null : latest.optJSONObject("exports");
        JSONObject relayClass = exports == null ? null : exports.optJSONObject("RelayDO");
        namespaceProvisioned =
            relayClass != null
                && "durable-object".equals(relayClass.optString("type"))
                && "sqlite".equals(relayClass.optString("storage"));
      }
    }
    if (!namespaceProvisioned) {
      String bootstrapSource =
          "export class RelayDO {\n"
              + "  constructor(ctx, env) { this.ctx = ctx; this.env = env; }\n"
              + "  async fetch() { return new Response('Relay initialization is incomplete.', {"
              + " status: 503 }); }\n"
              + "}\n"
              + "export default { async fetch() { return new Response('WebServer Android relay is"
              + " being configured.', { status: 503, headers: { 'cache-control': 'no-store' } }); }"
              + " };\n";
      JSONObject bootstrap = new JSONObject();
      put(bootstrap, "main_module", "worker.mjs");
      put(bootstrap, "compatibility_date", "2026-12-21");
      JSONObject bootstrapAnnotations = new JSONObject();
      put(
          bootstrapAnnotations,
          "workers/message",
          "WebServer Android: provision RelayDO namespace");
      put(bootstrapAnnotations, "workers/tag", "webserver-android-bootstrap-v1");
      put(bootstrap, "annotations", bootstrapAnnotations);
      JSONArray bootstrapModules = new JSONArray();
      JSONObject bootstrapModule = new JSONObject();
      put(bootstrapModule, "name", "worker.mjs");
      put(bootstrapModule, "content_type", "application/javascript+module");
      put(
          bootstrapModule,
          "content_base64",
          Base64.encodeToString(bootstrapSource.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
      bootstrapModules.put(bootstrapModule);
      put(bootstrap, "modules", bootstrapModules);
      JSONObject exports = new JSONObject();
      JSONObject relayClass = new JSONObject();
      put(relayClass, "type", "durable-object");
      put(relayClass, "state", "created");
      put(relayClass, "storage", "sqlite");
      put(exports, "RelayDO", relayClass);
      put(bootstrap, "exports", exports);
      createAndDeployVersion(
          accountId,
          workerId,
          bootstrap,
          "Cloudflare created the Worker, but could not deploy the Durable Object bootstrap"
              + " version. No relay binding was attempted.");
      waitForRelayNamespace(accountId, workerId);
      namespaceProvisioned = true;
    }
    JSONObject version = new JSONObject();
    put(version, "main_module", "worker.mjs");
    put(version, "compatibility_date", "2026-12-21");
    JSONObject annotations = new JSONObject();
    put(annotations, "workers/message", "WebServer Android Cloudflare origin relay");
    put(annotations, "workers/tag", "webserver-android-relay-v1");
    put(version, "annotations", annotations);
    JSONObject versionExports = new JSONObject();
    JSONObject versionRelayClass = new JSONObject();
    put(versionRelayClass, "type", "durable-object");
    put(versionRelayClass, "state", "created");
    put(versionRelayClass, "storage", "sqlite");
    put(versionExports, "RelayDO", versionRelayClass);
    put(version, "exports", versionExports);
    JSONArray modules = new JSONArray();
    JSONObject module = new JSONObject();
    put(module, "name", "worker.mjs");
    put(module, "content_type", "application/javascript+module");
    put(
        module,
        "content_base64",
        Base64.encodeToString(workerSource.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
    modules.put(module);
    put(version, "modules", modules);
    JSONArray bindings = new JSONArray();
    JSONObject relayBinding = new JSONObject();
    put(relayBinding, "type", "durable_object_namespace");
    put(relayBinding, "name", "RELAY");
    put(relayBinding, "class_name", "RelayDO");
    bindings.put(relayBinding);
    JSONObject secretBinding = new JSONObject();
    put(secretBinding, "type", "secret_text");
    put(secretBinding, "name", "CONNECTOR_SECRET");
    put(secretBinding, "text", connectorSecret);
    bindings.put(secretBinding);
    put(version, "bindings", bindings);
    String versionId =
        createAndDeployVersion(
            accountId,
            workerId,
            version,
            "The RelayDO namespace exists, but Cloudflare rejected the final relay version. The"
                + " bootstrap Worker remains available for another retry.");
    String devUrl =
        enableWorkersDev ? "https://" + workerName + "." + accountSubdomain + ".workers.dev" : null;
    return new Deployment(workerName, versionId, devUrl);
  }

  private String createAndDeployVersion(
      String accountId, String workerId, JSONObject version, String failureContext)
      throws IOException {
    JSONObject response =
        request(
            "POST",
            "/accounts/"
                + encode(accountId)
                + "/workers/workers/"
                + encode(workerId)
                + "/versions?deploy=true",
            "application/json",
            version.toString().getBytes(StandardCharsets.UTF_8),
            null);
    JSONObject result = response.optJSONObject("result");
    String versionId = result == null ? "" : result.optString("id", "");
    if (versionId.isEmpty())
      throw new IOException(
          failureContext
              + " Cloudflare returned no version ID. Check Worker → Deployments before retrying.");
    return versionId;
  }

  private void waitForRelayNamespace(String accountId, String workerId) throws IOException {
    IOException lastError = null;
    for (int attempt = 0; attempt < 8; attempt++) {
      try {
        JSONObject response =
            request(
                "GET",
                "/accounts/"
                    + encode(accountId)
                    + "/workers/workers/"
                    + encode(workerId)
                    + "/versions/latest",
                null,
                null,
                null);
        JSONObject latest = response.optJSONObject("result");
        JSONObject exports = latest == null ? null : latest.optJSONObject("exports");
        JSONObject relayClass = exports == null ? null : exports.optJSONObject("RelayDO");
        if (relayClass != null
            && "durable-object".equals(relayClass.optString("type"))
            && "sqlite".equals(relayClass.optString("storage"))) return;
      } catch (IOException e) {
        lastError = e;
      }
      try {
        Thread.sleep(500L);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IOException(
            "Interrupted while waiting for Cloudflare to provision the RelayDO namespace.", e);
      }
    }
    if (lastError != null)
      throw new IOException(
          "Cloudflare deployed the bootstrap version, but its RelayDO export could not be"
              + " confirmed. Retry Deploy & save; the existing Worker will be reused. Details: "
              + lastError.getMessage(),
          lastError);
    throw new IOException(
        "Cloudflare deployed the bootstrap version, but did not report the RelayDO SQLite export."
            + " Retry Deploy & save; the existing Worker will be reused.");
  }

  private JSONObject findWorker(String accountId, String workerName) throws IOException {
    for (int page = 1; page <= 100; page++) {
      JSONObject response =
          request(
              "GET",
              "/accounts/" + encode(accountId) + "/workers/workers?page=" + page + "&per_page=100",
              null,
              null,
              null);
      JSONArray items = response.optJSONArray("result");
      if (items == null) return null;
      for (int i = 0; i < items.length(); i++) {
        JSONObject item = items.optJSONObject(i);
        if (item == null) continue;
        if (workerName.equals(item.optString("id")) || workerName.equals(item.optString("name"))) {
          JSONObject detail =
              request(
                  "GET",
                  "/accounts/" + encode(accountId) + "/workers/workers/" + encode(workerName),
                  null,
                  null,
                  null);
          JSONObject full = detail.optJSONObject("result");
          return full == null ? item : full;
        }
      }
      if (page >= totalPages(response) || items.length() == 0) break;
    }
    return null;
  }

  public String attachCustomDomain(
      String accountId, String zoneId, String zoneName, String workerName, String hostname)
      throws IOException {
    requireId(accountId, "Cloudflare account ID");
    requireId(zoneId, "Cloudflare zone ID");
    validateWorkerName(workerName);
    String normalizedHost = normalizeHostname(hostname);
    if (!normalizedHost.equals(zoneName) && !normalizedHost.endsWith("." + zoneName)) {
      throw new IllegalArgumentException("Hostname is not within the selected Cloudflare zone");
    }
    for (int page = 1; page <= 100; page++) {
      JSONObject domains =
          request(
              "GET",
              "/accounts/" + encode(accountId) + "/workers/domains?per_page=100&page=" + page,
              null,
              null,
              null);
      JSONArray existing = domains.optJSONArray("result");
      if (existing == null) break;
      for (int i = 0; i < existing.length(); i++) {
        JSONObject item = existing.optJSONObject(i);
        if (item == null || !normalizedHost.equalsIgnoreCase(item.optString("hostname"))) continue;
        if (workerName.equals(item.optString("service"))) {
          if (item.optBoolean("enabled", true)) return "https://" + normalizedHost;
          throw new IOException(
              "Hostname "
                  + normalizedHost
                  + " is attached to this Worker but disabled in Cloudflare. Enable it in the"
                  + " Cloudflare dashboard, then retry.");
        }
        throw new IOException(
            "Hostname "
                + normalizedHost
                + " is already attached to a different Worker. It was not reassigned.");
      }
      if (page >= totalPages(domains) || existing.length() == 0) break;
    }
    JSONObject body = new JSONObject();
    put(body, "enabled", true);
    put(body, "hostname", normalizedHost);
    put(body, "previews_enabled", false);
    put(body, "service", workerName);
    put(body, "zone_id", zoneId);
    put(body, "zone_name", zoneName);
    request(
        "PUT",
        "/accounts/" + encode(accountId) + "/workers/domains",
        "application/json",
        body.toString().getBytes(StandardCharsets.UTF_8),
        null);
    return "https://" + normalizedHost;
  }

  public JSONObject getWorkerDomain(String accountId, String domainId) throws IOException {
    return request(
        "GET",
        "/accounts/" + encode(accountId) + "/workers/domains/" + encode(domainId),
        null,
        null,
        null);
  }

  public JSONObject getWorkerStatus(String accountId, String workerName) throws IOException {
    return request(
        "GET",
        "/accounts/" + encode(accountId) + "/workers/scripts/" + encode(workerName),
        null,
        null,
        null);
  }

  private JSONObject request(
      String method, String path, String contentType, byte[] body, String accept)
      throws IOException {
    HttpsURLConnection connection = null;
    try { // Cloudflare-managed API certificates rotate; Cloudflare discourages static SPKI pinning
      // for provider-managed certificate chains; the platform trust store and hostname
      // verification remain enabled. See
      // https://developers.cloudflare.com/ssl/reference/certificate-pinning/.
      // codeql[java/android/missing-certificate-pinning]
      URL requestUrl = new URL(API + path);
      if (!"https".equalsIgnoreCase(requestUrl.getProtocol())
          || !"api.cloudflare.com".equalsIgnoreCase(requestUrl.getHost())) {
        throw new IOException("Cloudflare API request URL is outside the trusted HTTPS endpoint");
      }
      connection = (HttpsURLConnection) requestUrl.openConnection();
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod(method);
      connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
      connection.setReadTimeout(READ_TIMEOUT_MS);
      connection.setUseCaches(false);
      connection.setRequestProperty("Authorization", "Bearer " + apiToken);
      connection.setRequestProperty("Accept", accept == null ? "application/json" : accept);
      if (contentType != null) connection.setRequestProperty("Content-Type", contentType);
      if (body != null) {
        connection.setDoOutput(true);
        connection.setFixedLengthStreamingMode(body.length);
        try (OutputStream out = connection.getOutputStream()) {
          out.write(body);
        }
      }
      int status = connection.getResponseCode();
      InputStream stream =
          status >= 200 && status < 400 ? connection.getInputStream() : connection.getErrorStream();
      byte[] bytes = readAll(stream);
      JSONObject response;
      try {
        response = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
      } catch (JSONException e) {
        throw new IOException(
            "Cloudflare API returned an unreadable response (HTTP " + status + ")");
      }
      if (status < 200 || status >= 300 || !response.optBoolean("success", false)) {
        throw new IOException(apiError(response, status));
      }
      return response;
    } finally {
      if (connection != null) connection.disconnect();
    }
  }

  private static int totalPages(JSONObject response) {
    JSONObject info = response.optJSONObject("result_info");
    int pages = info == null ? 1 : info.optInt("total_pages", 1);
    return Math.max(1, Math.min(100, pages));
  }

  private static String apiError(JSONObject response, int status) {
    JSONArray errors = response.optJSONArray("errors");
    if (errors != null && errors.length() > 0) {
      JSONObject first = errors.optJSONObject(0);
      if (first != null)
        return "Cloudflare API error "
            + first.optInt("code", status)
            + ": "
            + first.optString("message", "Request failed");
    }
    return "Cloudflare API request failed (HTTP " + status + ")";
  }

  private static byte[] readAll(InputStream input) throws IOException {
    if (input == null) return new byte[0];
    try (InputStream in = input;
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[8192];
      int read;
      while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
      return out.toByteArray();
    }
  }

  private static void put(JSONObject object, String key, Object value) throws IOException {
    try {
      object.put(key, value);
    } catch (JSONException e) {
      throw new IOException("Could not create Cloudflare API payload");
    }
  }

  private static String encode(String value) throws IOException {
    try {
      return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
    } catch (Exception e) {
      throw new IOException("Could not encode Cloudflare API parameter");
    }
  }

  private static void requireId(String value, String label) {
    if (value == null || !value.matches("[a-zA-Z0-9_-]{8,64}"))
      throw new IllegalArgumentException("Invalid " + label);
  }

  private static void validateWorkerName(String value) {
    if (value == null || !value.matches("[a-z0-9_][a-z0-9_-]{1,55}"))
      throw new IllegalArgumentException(
          "Worker name must use lowercase letters, numbers, underscore or hyphen");
  }

  private static String normalizeHostname(String value) {
    if (value == null) throw new IllegalArgumentException("Hostname is required");
    String host = value.trim().toLowerCase();
    host = host.replaceFirst("(?i)^https?://", "").replaceAll("/.*$", "").replaceAll("\\.$", "");
    if (host.length() > 253
        || host.contains(":")
        || !host.matches(
            "(?=.{1,253}$)([a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)*[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")) {
      throw new IllegalArgumentException("Enter a valid domain hostname");
    }
    return host;
  }
}
