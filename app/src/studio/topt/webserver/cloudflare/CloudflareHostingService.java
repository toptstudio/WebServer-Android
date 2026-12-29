package studio.topt.webserver.cloudflare;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.R;
import studio.topt.webserver.SettingsManager;
import studio.topt.webserver.server.AuthManager;
import studio.topt.webserver.server.ServerService;

public final class CloudflareHostingService extends Service {
  public static final String ACTION_START = "studio.topt.webserver.cloudflare.START";
  public static final String ACTION_STOP = "studio.topt.webserver.cloudflare.STOP";
  public static final String ACTION_RECONNECT = "studio.topt.webserver.cloudflare.RECONNECT";
  private static final String CHANNEL_ID = "cloudflare_hosting";
  private static final int NOTIFICATION_ID = 4107;
  private final AtomicBoolean startInProgress = new AtomicBoolean(false);
  private final AtomicBoolean stopRequested = new AtomicBoolean(false);
  private final AtomicBoolean statusPolling = new AtomicBoolean(false);
  private volatile boolean startedServerServiceForHosting;
  private volatile boolean startupFailed;
  private volatile CloudflareConnector connector;
  private volatile Thread starterThread;
  private volatile Thread statusThread;

  public static void start(Context context) {
    Intent intent = new Intent(context, CloudflareHostingService.class).setAction(ACTION_START);
    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
    else context.startService(intent);
  }

  public static void stop(Context context) {
    Intent intent = new Intent(context, CloudflareHostingService.class).setAction(ACTION_STOP);
    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
    else context.startService(intent);
  }

  public static void reconnect(Context context) {
    Intent intent = new Intent(context, CloudflareHostingService.class).setAction(ACTION_RECONNECT);
    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
    else context.startService(intent);
  }

  @Override
  public void onCreate() {
    super.onCreate();
    createNotificationChannel();
    startForegroundCompat("Preparing Cloudflare hosting", false);
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    if (intent != null && ACTION_STOP.equals(intent.getAction())) {
      SettingsManager.updateSetting(this, "cloudflare_hosting_phase", "stopping");
      SettingsManager.updateSetting(
          this, "cloudflare_hosting_phase_updated_at", System.currentTimeMillis());
      SettingsManager.updateSetting(this, "cloudflare_connector_status", "stopping");
      logEvent(this, "Hosting stopped by user");
      stopHosting();
      stopSelf();
      return START_NOT_STICKY;
    }
    if (intent != null && ACTION_RECONNECT.equals(intent.getAction())) {
      CloudflareConnector current = connector;
      if (current != null && current.isRunning()) {
        SettingsManager.updateSetting(this, "cloudflare_hosting_phase", "reconnecting");
        SettingsManager.updateSetting(
            this, "cloudflare_hosting_phase_updated_at", System.currentTimeMillis());
        logEvent(this, "Manual connector reconnect requested");
        current.reconnectNow();
        notifyStatus("Reconnecting the Android origin to Cloudflare", false);
        return START_STICKY;
      }
      if (startInProgress.get()) return START_STICKY;
    } else if (connector != null && connector.isRunning()) {
      return START_STICKY;
    }
    stopRequested.set(false);
    startupFailed = false;
    SettingsManager.updateSetting(this, "cloudflare_hosting_phase", "starting");
    SettingsManager.updateSetting(
        this, "cloudflare_hosting_phase_updated_at", System.currentTimeMillis());
    SettingsManager.updateSetting(this, "cloudflare_connector_state", "connecting");
    SettingsManager.updateSetting(this, "cloudflare_connector_status", "connecting");
    if (startInProgress.compareAndSet(false, true)) {
      starterThread = new Thread(this::startHosting, "CloudflareHostingStarter");
      starterThread.setDaemon(true);
      starterThread.start();
    }
    return START_STICKY;
  }

  private void startHosting() {
    try {
      logEvent(this, "Cloudflare hosting startup requested");
      CloudflareSecretStore.Credentials credentials = CloudflareSecretStore.load(this);
      if (credentials == null)
        throw new IllegalStateException("Connect your Cloudflare account before starting hosting");
      JSONObject settings = SettingsManager.loadSettings(this);
      boolean hostHtmlPreference = settings.optBoolean("host_html", false);
      boolean hostPhpPreference = settings.optBoolean("host_php", false);
      boolean httpsWasEnabled = settings.optBoolean("https_enabled", false);
      GlobalVars.hostHtmlEnabled = hostHtmlPreference;
      GlobalVars.hostPhpEnabled = hostPhpPreference;
      if (!hostHtmlPreference && !AuthManager.isAuthRequired()) {
        throw new IllegalStateException(
            "Host HTML is OFF. Set a Secure Mode password before public hosting so the file manager"
                + " and stored files are not exposed, or enable Host HTML for read-only website"
                + " hosting.");
      }
      String relayHost = settings.optString("cloudflare_relay_host", "");
      int port = settings.optInt("port", 9999);
      if (relayHost.trim().isEmpty())
        throw new IllegalStateException("No Cloudflare Worker hostname is configured");
      notifyStatus("Preparing the local Android server", false);
      boolean serverWasRunning = ServerService.isRunning();
      startedServerServiceForHosting = !serverWasRunning;
      if (serverWasRunning && !httpsWasEnabled) {
        notifyStatus("Restarting the local server to enable HTTPS", false);
        stopService(new Intent(this, ServerService.class));
        long stopDeadline = System.currentTimeMillis() + 12_000L;
        while (ServerService.isRunning()
            && System.currentTimeMillis() < stopDeadline
            && !stopRequested.get()) {
          try {
            Thread.sleep(120);
          } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Server restart was interrupted");
          }
        }
        if (ServerService.isRunning()) {
          throw new IllegalStateException(
              "The existing server could not be stopped to apply HTTPS");
        }
      }
      if (!httpsWasEnabled) {
        SettingsManager.updateSetting(this, "https_enabled", true);
        logEvent(this, "HTTPS enabled automatically for Cloudflare hosting");
      }
      GlobalVars.httpsEnabled = true;
      SettingsManager.updateSetting(this, "server_running", true);
      Intent serverIntent = new Intent(this, ServerService.class);
      if (Build.VERSION.SDK_INT >= 26) startForegroundService(serverIntent);
      else startService(serverIntent);
      if (!waitForLocalOrigin(port, 25_000) || stopRequested.get()) {
        throw new IllegalStateException(
            stopRequested.get()
                ? "Hosting start was cancelled"
                : "The existing Android HTTP server did not become ready on loopback port " + port);
      }
      if (stopRequested.get()) throw new IllegalStateException("Hosting start was cancelled");
      notifyStatus("Connecting Android origin to Cloudflare", false);
      CloudflareConnector newConnector =
          new CloudflareConnector(
              new CloudflareConnector.Listener() {
                @Override
                public void onState(String state) {
                  if ("connected".equals(state)) {
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this, "cloudflare_hosting_phase", "running");
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this,
                        "cloudflare_hosting_phase_updated_at",
                        System.currentTimeMillis());
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this, "cloudflare_connector_state", "connected");
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this, "cloudflare_connector_status", "connected");
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this,
                        "cloudflare_last_connected",
                        System.currentTimeMillis());
                    logEvent(
                        CloudflareHostingService.this, "Android connector connected to Cloudflare");
                    notifyStatus("Connected — Android origin is online", true);
                  } else if ("reconnecting".equals(state) || "connecting".equals(state)) {
                    String phase =
                        SettingsManager.loadSettings(CloudflareHostingService.this)
                            .optString("cloudflare_hosting_phase", "starting");
                    String lifecycle =
                        "running".equals(phase) || "reconnecting".equals(phase)
                            ? "reconnecting"
                            : "starting";
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this, "cloudflare_hosting_phase", lifecycle);
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this,
                        "cloudflare_hosting_phase_updated_at",
                        System.currentTimeMillis());
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this, "cloudflare_connector_state", state);
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this, "cloudflare_connector_status", state);
                    logEvent(CloudflareHostingService.this, "Cloudflare connector state: " + state);
                    notifyStatus("Cloudflare connector " + state, false);
                  } else {
                    logEvent(CloudflareHostingService.this, "Cloudflare connector state: " + state);
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this, "cloudflare_connector_state", state);
                    SettingsManager.updateSetting(
                        CloudflareHostingService.this, "cloudflare_connector_status", state);
                    if (!stopRequested.get()) {
                      SettingsManager.updateSetting(
                          CloudflareHostingService.this, "cloudflare_hosting_phase", "error");
                      SettingsManager.updateSetting(
                          CloudflareHostingService.this,
                          "cloudflare_hosting_phase_updated_at",
                          System.currentTimeMillis());
                    }
                    notifyStatus("Cloudflare hosting stopped", false);
                  }
                }

                @Override
                public void onError(String message) {
                  SettingsManager.updateSetting(
                      CloudflareHostingService.this, "cloudflare_last_error", message);
                  logEvent(CloudflareHostingService.this, "Connector error: " + message);
                  notifyStatus("Cloudflare connection error — retrying", false);
                }
              },
              getCacheDir());
      if (stopRequested.get()) {
        newConnector.stop();
        throw new IllegalStateException("Hosting start was cancelled");
      }
      connector = newConnector;
      newConnector.start(relayHost, credentials.connectorSecret, port);
      startStatusPolling();
    } catch (Exception e) {
      startupFailed = !stopRequested.get();
      String phase = startupFailed ? "error" : "stopped";
      SettingsManager.updateSetting(this, "cloudflare_hosting_phase", phase);
      SettingsManager.updateSetting(
          this, "cloudflare_hosting_phase_updated_at", System.currentTimeMillis());
      SettingsManager.updateSetting(
          this, "cloudflare_connector_state", startupFailed ? "error" : "stopped");
      SettingsManager.updateSetting(
          this, "cloudflare_connector_status", startupFailed ? "error" : "stopped");
      if (startupFailed) {
        SettingsManager.updateSetting(this, "cloudflare_last_error", safeMessage(e));
        logEvent(this, "Hosting startup failed: " + safeMessage(e));
        notifyStatus("Cloudflare hosting could not start: " + safeMessage(e), false);
      } else {
        logEvent(this, "Hosting startup cancelled by user");
        notifyStatus("Cloudflare hosting stopped", false);
      }
      stopOwnedServerServiceIfNeeded();
      stopSelf();
    } finally {
      startInProgress.set(false);
    }
  }

  private boolean waitForLocalOrigin(int port, long timeoutMs) {
    long until = System.currentTimeMillis() + timeoutMs;
    while (System.currentTimeMillis() < until) {
      if (Thread.currentThread().isInterrupted()) return false;
      try (Socket test = new Socket()) {
        test.connect(new InetSocketAddress("127.0.0.1", port), 700);
        return true;
      } catch (Exception ignored) {
        try {
          Thread.sleep(350);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          return false;
        }
      }
    }
    return false;
  }

  private void startStatusPolling() {
    if (!statusPolling.compareAndSet(false, true)) return;
    statusThread =
        new Thread(
            () -> {
              while (statusPolling.get() && !stopRequested.get()) {
                probePublicStatus();
                try {
                  Thread.sleep(60_000);
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                  break;
                }
              }
            },
            "CloudflarePublicHealthCheck");
    statusThread.setDaemon(true);
    statusThread.start();
  }

  private void probePublicStatus() {
    JSONObject settings = SettingsManager.loadSettings(this);
    String base = settings.optString("cloudflare_public_url", "");
    if (base.trim().isEmpty()) {
      SettingsManager.updateSetting(this, "cloudflare_worker_status", "not configured");
      SettingsManager.updateSetting(this, "cloudflare_website_status", "unavailable");
      return;
    }
    HttpsURLConnection connection = null;
    try {
      String endpoint = base.replaceAll("/+$", "") + "/__relay_status";
      connection = (HttpsURLConnection) new URL(endpoint).openConnection();
      connection.setRequestMethod("GET");
      connection.setConnectTimeout(7_000);
      connection.setReadTimeout(7_000);
      connection.setUseCaches(false);
      connection.setRequestProperty("Cache-Control", "no-store");
      int code = connection.getResponseCode();
      InputStream stream =
          code >= 200 && code < 400 ? connection.getInputStream() : connection.getErrorStream();
      byte[] bytes = readBounded(stream, 8 * 1024);
      JSONObject result =
          new JSONObject(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
      SettingsManager.updateSetting(
          this,
          "cloudflare_worker_status",
          result.optString("worker", code >= 500 ? "available" : "unavailable"));
      SettingsManager.updateSetting(
          this, "cloudflare_connector_status", result.optString("androidConnector", "unknown"));
      SettingsManager.updateSetting(
          this, "cloudflare_website_status", result.optString("website", "unavailable"));
      SettingsManager.updateSetting(
          this, "cloudflare_last_health_check", System.currentTimeMillis());
      String websiteState = result.optString("website", "unavailable");
      if (!websiteState.equals(settings.optString("cloudflare_website_status", ""))) {
        logEvent(this, "Public website state: " + websiteState);
      }
      if (code >= 200 && code < 300 && "ready".equals(websiteState)) {
        SettingsManager.updateSetting(this, "cloudflare_last_error", "");
        notifyStatus("Cloudflare and Android website origin are reachable", true);
      } else {
        SettingsManager.updateSetting(
            this, "cloudflare_last_error", "Public health check returned HTTP " + code);
        notifyStatus("Cloudflare Worker is deployed; Android website origin is unavailable", false);
      }
    } catch (Exception e) {
      SettingsManager.updateSetting(this, "cloudflare_worker_status", "unreachable");
      SettingsManager.updateSetting(this, "cloudflare_connector_status", "unknown");
      SettingsManager.updateSetting(this, "cloudflare_website_status", "unavailable");
      SettingsManager.updateSetting(this, "cloudflare_last_error", safeMessage(e));
      logEvent(this, "Public connection verification failed: " + safeMessage(e));
      notifyStatus("Could not verify the public Cloudflare website endpoint", false);
    } finally {
      if (connection != null) connection.disconnect();
    }
  }

  private static byte[] readBounded(InputStream stream, int maxBytes) throws Exception {
    if (stream == null) return new byte[0];
    try (InputStream in = stream;
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[2048];
      int count;
      while ((count = in.read(buffer)) != -1) {
        if (out.size() + count > maxBytes)
          throw new java.io.IOException("Cloudflare health response exceeded the size limit");
        out.write(buffer, 0, count);
      }
      return out.toByteArray();
    }
  }

  private void stopHosting() {
    stopRequested.set(true);
    statusPolling.set(false);
    Thread poller = statusThread;
    if (poller != null) poller.interrupt();
    Thread starter = starterThread;
    if (starter != null) starter.interrupt();
    CloudflareConnector active = connector;
    connector = null;
    if (active != null) active.stop();
    stopOwnedServerServiceIfNeeded();
    SettingsManager.updateSetting(
        this, "cloudflare_hosting_phase", startupFailed ? "error" : "stopped");
    SettingsManager.updateSetting(
        this, "cloudflare_hosting_phase_updated_at", System.currentTimeMillis());
    SettingsManager.updateSetting(
        this, "cloudflare_connector_state", startupFailed ? "error" : "stopped");
    SettingsManager.updateSetting(
        this, "cloudflare_connector_status", startupFailed ? "error" : "stopped");
    SettingsManager.updateSetting(this, "cloudflare_worker_status", "unknown");
    SettingsManager.updateSetting(this, "cloudflare_website_status", "unavailable");
    notifyStatus("Cloudflare hosting stopped", false);
  }

  private static void logEvent(Context context, String message) {
    if (context == null || message == null || message.trim().isEmpty()) return;
    CloudflareLogger.log(context, "Hosting", message);
  }

  private void stopOwnedServerServiceIfNeeded() {
    if (!startedServerServiceForHosting) return;
    startedServerServiceForHosting = false;
    SettingsManager.updateSetting(this, "server_running", false);
    stopService(new Intent(this, ServerService.class));
  }

  private void createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= 26) {
      NotificationChannel channel =
          new NotificationChannel(
              CHANNEL_ID, "Cloudflare website hosting", NotificationManager.IMPORTANCE_LOW);
      channel.setDescription("Shows the status of the Android-to-Cloudflare hosting connection");
      NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
      if (manager != null) manager.createNotificationChannel(channel);
    }
  }

  private void startForegroundCompat(String text, boolean connected) {
    Notification notification = buildNotification(text, connected);
    if (Build.VERSION.SDK_INT >= 34) {
      startForeground(
          NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
    } else {
      startForeground(NOTIFICATION_ID, notification);
    }
  }

  private void notifyStatus(String text, boolean connected) {
    Notification notification = buildNotification(text, connected);
    NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    if (manager != null) manager.notify(NOTIFICATION_ID, notification);
    if (Build.VERSION.SDK_INT >= 26) startForegroundCompat(text, connected);
  }

  private Notification buildNotification(String text, boolean connected) {
    Notification.Builder builder =
        Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
    return builder
        .setSmallIcon(R.drawable.ic_internet_icon)
        .setContentTitle(
            connected ? "Website online through Cloudflare" : "Cloudflare website hosting")
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .build();
  }

  private static String safeMessage(Throwable e) {
    String value = e == null ? null : e.getMessage();
    if (value == null || value.trim().isEmpty()) return "Unknown error";
    return value.replaceAll("(?i)Bearer\\s+\\S+", "Bearer [redacted]");
  }

  @Override
  public void onDestroy() {
    stopHosting();
    if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
    else stopForeground(true);
    super.onDestroy();
  }

  @Override
  public IBinder onBind(Intent intent) {
    return null;
  }
}
