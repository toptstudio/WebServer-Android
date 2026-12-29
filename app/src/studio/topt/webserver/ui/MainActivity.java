package studio.topt.webserver.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.documentfile.provider.DocumentFile;
import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONException;
import org.json.JSONObject;
import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.R;
import studio.topt.webserver.SettingsManager;
import studio.topt.webserver.receiver.NotificationActionReceiver;
import studio.topt.webserver.server.AuthManager;
import studio.topt.webserver.server.DiscoveryService;
import studio.topt.webserver.server.KeystoreProvider;
import studio.topt.webserver.server.ProbeHelper;
import studio.topt.webserver.server.ServerService;
import studio.topt.webserver.util.AppLogger;
import studio.topt.webserver.util.RootChecker;

public class MainActivity extends Activity
    implements LegacyFolderPicker.OnFolderSelectedListener, SafFolderPicker.Callback {
  private static final int PERMISSION_REQUEST_NOTIFICATION = 101;
  private static final int PERMISSION_REQUEST_STORAGE = 100;
  private static final int PERMISSION_REQUEST_LOCATION = 105;
  private static final int REQUEST_MANAGE_ALL_FILES_ACCESS = 104;
  private TextView ipTextView;
  private Activity activity;
  private Context context;
  private TextView pathTextView;
  private EditText portEditText;
  private TextView statusTextView;
  private View statusDotView;
  private Button secureButton;
  private Button findServersButton;
  private SharedPreferences prefs;
  private JSONObject safLabelCache = new JSONObject();
  private LegacyFolderPicker legacyFolderPicker;

  private static final class UiHandler extends Handler {
    private final WeakReference<MainActivity> mActivityRef;

    UiHandler(Looper looper, MainActivity activity) {
      super(looper);
      mActivityRef = new WeakReference<>(activity);
    }

    MainActivity getActivity() {
      return mActivityRef.get();
    }
  }

  private UiHandler uiHandler;
  private boolean batteryOptimizationRequested = false;
  private boolean serverStartedOnce = false;
  private boolean storagePermissionDenied = false;
  private boolean pendingLegacyPickerAfterStoragePermission = false;
  private boolean notificationPermissionDenied = false;
  private boolean locationPermissionDenied = false;
  private JSONObject settingsJson = new JSONObject();
  private int savedPort = 9999;
  private String savedLegacyPath = null;
  private boolean savedHttpsEnabled = false;
  private String savedUsername = "";
  private boolean serverRunning = false;
  private boolean savedDiscoveryActive = false;
  private AlertDialog discoveryDialog;
  private DiscoveryServerAdapter discoveryAdapter;
  private TextView discoveryStatusText;
  private View discoveryEmptyState;
  private View discoveryProgress;
  private android.widget.ListView discoveryListView;
  private boolean discoveryDialogShown = false;
  private Runnable cancelReappearRunnable = null;
  private Runnable refreshTimerRunnable;
  private static final int REFRESH_INTERVAL_MS = 1000;
  private final AtomicBoolean serverStartInProgress = new AtomicBoolean(false);
  private final BroadcastReceiver ipUpdateReceiver = new IpUpdateReceiver();
  private final BroadcastReceiver serverStopReceiver = new ServerStopReceiver();
  private final BroadcastReceiver bindResultReceiver = new BindResultReceiver();
  private Button cloudflareHostingInterfaceButton;

  private class IpUpdateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
      String ip = intent.getStringExtra("ip");
      if (ip != null && !ip.isEmpty() && ipTextView != null) {
        ipTextView.setText(ip);
        updateServerIndicator(true);
        GlobalVars.started = true;
        serverRunning = true;
        saveSettings();
      }
    }
  }

  private class ServerStopReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
      runOnUiThread(
          () -> {
            serverRunning = ServerService.isRunning();
            GlobalVars.started = serverRunning;
            loadData();
          });
    }
  }

  private class BindResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
      serverRunning = false;
      saveSettings();
      runOnUiThread(
          () -> {
            Toast.makeText(
                    MainActivity.this,
                    "Server failed to start – port may be in use.",
                    Toast.LENGTH_LONG)
                .show();
            Button startStopButton = (Button) findViewById(R.id.startStopButton);
            if (startStopButton != null) {
              startStopButton.setText(R.string.start_server_button);
              startStopButton.setEnabled(true);
            }
            secureButton.setEnabled(true);
            portEditText.setEnabled(true);
            pathTextView.setEnabled(true);
            findViewById(R.id.changePathButton).setEnabled(true);
            updateServerIndicator(false);
          });
    }
  }

  private class DiscoveryServerAdapter extends ArrayAdapter<ProbeHelper.DiscoveredServer> {
    DiscoveryServerAdapter() {
      super(
          MainActivity.this,
          R.layout.row_discovered_server,
          new ArrayList<ProbeHelper.DiscoveredServer>());
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
      View row = convertView;
      if (row == null) {
        row =
            LayoutInflater.from(MainActivity.this)
                .inflate(R.layout.row_discovered_server, parent, false);
      }
      ProbeHelper.DiscoveredServer server = getItem(position);
      if (server == null) return row;
      TextView name = row.findViewById(R.id.discoveredServerName);
      TextView address = row.findViewById(R.id.discoveredServerAddress);
      TextView protocol = row.findViewById(R.id.discoveredServerProtocol);
      String displayName = server.name != null ? server.name.trim() : "";
      name.setText(displayName.isEmpty() ? "Web Server" : displayName);
      String host = server.host != null ? server.host : "Unknown address";
      address.setText(host + ":" + server.port);
      String detected = server.probedProtocol;
      if (detected == null
          || detected.trim().isEmpty()
          || "Detecting…".equalsIgnoreCase(detected)) {
        protocol.setText("CHECKING");
        protocol.setBackgroundResource(R.drawable.bg_protocol_pending);
        protocol.setTextColor(getResources().getColor(R.color.text_secondary));
      } else if ("HTTPS".equalsIgnoreCase(detected)) {
        protocol.setText("HTTPS");
        protocol.setBackgroundResource(R.drawable.bg_protocol_secure);
        protocol.setTextColor(getResources().getColor(R.color.toggle_on_text));
      } else if ("HTTP".equalsIgnoreCase(detected)) {
        protocol.setText("HTTP");
        protocol.setBackgroundResource(R.drawable.bg_protocol_plain);
        protocol.setTextColor(getResources().getColor(R.color.accent_foreground));
      } else {
        protocol.setText(detected.toUpperCase(java.util.Locale.ROOT));
        protocol.setBackgroundResource(R.drawable.bg_protocol_pending);
        protocol.setTextColor(getResources().getColor(R.color.text_secondary));
      }
      return row;
    }
  }

  private class RefreshTimerTask implements Runnable {
    @Override
    public void run() {
      MainActivity act = uiHandler.getActivity();
      if (act != null
          && act.discoveryDialogShown
          && act.discoveryDialog != null
          && act.discoveryDialog.isShowing()) {
        act.refreshDiscoveryDialog();
        uiHandler.postDelayed(this, REFRESH_INTERVAL_MS);
      }
    }
  }

  @Override
  public void onCreate(Bundle bundle) {
    super.onCreate(bundle);
    setContentView(R.layout.main);
    setupEdgeToEdge();
    GlobalVars.appContext = getApplicationContext();
    this.activity = this;
    prefs = getSharedPreferences("webserver_prefs", MODE_PRIVATE);
    storagePermissionDenied = prefs.getBoolean("storage_perm_denied", false);
    notificationPermissionDenied = prefs.getBoolean("notification_perm_denied", false);
    locationPermissionDenied = prefs.getBoolean("location_perm_denied", false);
    this.ipTextView = (TextView) findViewById(R.id.ipAddress);
    this.portEditText = (EditText) findViewById(R.id.portInput);
    this.statusTextView = (TextView) findViewById(R.id.statusText);
    this.statusDotView = findViewById(R.id.statusDot);
    this.pathTextView = (TextView) findViewById(R.id.pathValue);
    this.secureButton = (Button) findViewById(R.id.secureButton);
    this.findServersButton = (Button) findViewById(R.id.findServersButton);
    IconTextButton startStopIconButton = (IconTextButton) findViewById(R.id.startStopButton);
    if (startStopIconButton != null) {
      startStopIconButton.setIconResource(R.drawable.ic_power, 18, 8);
    }
    IconTextButton changePathIconButton = (IconTextButton) findViewById(R.id.changePathButton);
    if (changePathIconButton != null) {
      changePathIconButton.setIconResource(R.drawable.ic_edit, 16, 2);
    }
    if (this.secureButton instanceof IconTextButton) {
      ((IconTextButton) this.secureButton).setIconResource(R.drawable.ic_shield, 16, 8);
    }
    if (this.findServersButton instanceof IconTextButton) {
      ((IconTextButton) this.findServersButton).setIconResource(R.drawable.ic_search, 16, 8);
    }
    View settingsConfigureButton = findViewById(R.id.settingsConfigureButton);
    if (settingsConfigureButton != null) {
      settingsConfigureButton.setOnClickListener(
          v -> startActivity(new Intent(MainActivity.this, SettingsActivity.class)));
    }
    this.cloudflareHostingInterfaceButton =
        (Button) findViewById(R.id.cloudflareHostingInterfaceButton);
    if (this.cloudflareHostingInterfaceButton != null) {
      this.cloudflareHostingInterfaceButton.setOnClickListener(
          v -> {
            try {
              startActivity(
                  new Intent(
                      MainActivity.this,
                      studio.topt.webserver.cloudflare.CloudflareSetupActivity.class));
            } catch (RuntimeException e) {
              AppLogger.log("CloudflareSetup", "Failed to open Cloudflare configuration", e);
              Toast.makeText(
                      MainActivity.this,
                      "Could not open Cloudflare configuration. Check the app log for details.",
                      Toast.LENGTH_LONG)
                  .show();
            }
          });
    }
    updateStatusBar();
    this.portEditText.setBackgroundTintList(
        ColorStateList.valueOf(getResources().getColor(R.color.text_primary)));
    KeystoreProvider.ensureKeystore(this);
    loadSettings();
    portEditText.setText(String.valueOf(savedPort));
    String savedMode = settingsJson.optString("mode", "normal");
    if ("saf".equals(savedMode)) {
      String uriStr = settingsJson.optString("root_uri", "");
      if (!uriStr.isEmpty()) {
        GlobalVars.rootUri = Uri.parse(uriStr);
        GlobalVars.legacyPath = null;
      } else {
        GlobalVars.rootUri = null;
        GlobalVars.legacyPath = null;
      }
    } else {
      GlobalVars.rootUri = null;
      GlobalVars.legacyPath =
          (savedLegacyPath != null && !savedLegacyPath.isEmpty()) ? savedLegacyPath : null;
    }
    updatePathDisplay();
    loadData();
    serverStartedOnce = prefs.getBoolean("server_started_once", false);
    batteryOptimizationRequested = prefs.getBoolean("battery_optimization_requested", false);
    if (serverStartedOnce
        && !batteryOptimizationRequested
        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) requestBatteryOptimization();
    this.portEditText.setOnFocusChangeListener(
        (v, hasFocus) -> {
          if (!hasFocus) {
            String portStr = portEditText.getText().toString().trim();
            if (!portStr.isEmpty()) {
              try {
                int port = Integer.parseInt(portStr);
                if (port >= 1 && port <= 65535) {
                  savedPort = port;
                  GlobalVars.port = port;
                  saveSettings();
                }
              } catch (NumberFormatException ignored) {
              }
            }
          }
        });
    IntentFilter ipFilter = new IntentFilter("studio.topt.webserver.IP_UPDATED");
    if (Build.VERSION.SDK_INT >= 33)
      registerReceiver(ipUpdateReceiver, ipFilter, Context.RECEIVER_NOT_EXPORTED);
    else registerReceiver(ipUpdateReceiver, ipFilter);
    IntentFilter stopFilter = new IntentFilter(NotificationActionReceiver.ACTION_SERVER_STOPPED);
    stopFilter.addAction(ServerService.ACTION_SERVER_STOPPED);
    if (Build.VERSION.SDK_INT >= 33)
      registerReceiver(serverStopReceiver, stopFilter, Context.RECEIVER_NOT_EXPORTED);
    else registerReceiver(serverStopReceiver, stopFilter);
    IntentFilter bindFilter = new IntentFilter(ServerService.ACTION_BIND_FAILED);
    if (Build.VERSION.SDK_INT >= 33)
      registerReceiver(bindResultReceiver, bindFilter, Context.RECEIVER_NOT_EXPORTED);
    else registerReceiver(bindResultReceiver, bindFilter);
    uiHandler = new UiHandler(Looper.getMainLooper(), this);
  }

  @Override
  protected void onResume() {
    super.onResume();
    boolean serviceAlive = ServerService.isRunning();
    GlobalVars.started = serviceAlive;
    loadSettings();
    loadData();
    if (serverRunning && !serviceAlive && !serverStartInProgress.get()) {
      performServerStart();
    }
    if (savedDiscoveryActive && !DiscoveryService.isActive()) {
      DiscoveryService.start(this);
      findServersButton.setText("Stop Discovery");
    } else {
      syncDiscoveryButton();
    }
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.help_menu, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    if (item.getItemId() == R.id.action_help) {
      HelpDialogHelper.show(this);
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  @Override
  public void onFolderSelected(String absolutePath) {
    savedLegacyPath = absolutePath;
    GlobalVars.legacyPath = absolutePath;
    GlobalVars.rootUri = null;
    try {
      settingsJson.put("mode", "normal");
    } catch (JSONException ignored) {
    }
    saveSettings();
    updatePathDisplay();
  }

  @Override
  public void onSafFolderSelected(Uri treeUri) {
    try {
      getContentResolver()
          .takePersistableUriPermission(
              treeUri,
              Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    } catch (SecurityException e) {
      Toast.makeText(this, "Failed to get persistent permission.", Toast.LENGTH_SHORT).show();
      return;
    }
    GlobalVars.rootUri = treeUri;
    GlobalVars.legacyPath = null;
    savedLegacyPath = null;
    try {
      settingsJson.put("mode", "saf");
      settingsJson.put("root_uri", treeUri.toString());
    } catch (JSONException ignored) {
    }
    saveSettings();
    updatePathDisplay();
    Toast.makeText(this, "Folder selected via SAF", Toast.LENGTH_SHORT).show();
  }

  private void showLegacyPicker() {
    if (isFinishing() || isDestroyed()) return;
    if (!hasLegacyStoragePermission()) {
      pendingLegacyPickerAfterStoragePermission = true;
      requestStoragePermission();
      return;
    }
    openLegacyPickerNow();
  }

  private void openLegacyPickerNow() {
    if (isFinishing() || isDestroyed()) return;
    pendingLegacyPickerAfterStoragePermission = false;
    legacyFolderPicker = new LegacyFolderPicker(this, this);
    legacyFolderPicker.show();
  }

  private void openSafPicker() {
    SafFolderPicker.open(this);
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode == REQUEST_MANAGE_ALL_FILES_ACCESS) {
      boolean granted = hasLegacyStoragePermission();
      storagePermissionDenied = !granted;
      prefs.edit().putBoolean("storage_perm_denied", storagePermissionDenied).apply();
      if (pendingLegacyPickerAfterStoragePermission) {
        if (granted) {
          openLegacyPickerNow();
        } else {
          pendingLegacyPickerAfterStoragePermission = false;
          Toast.makeText(
                  this,
                  "Allow file access to use the Legacy File Picker. You can also choose SAF without"
                      + " this permission.",
                  Toast.LENGTH_LONG)
              .show();
        }
      }
      return;
    }
    SafFolderPicker.handleResult(requestCode, resultCode, data, this);
  }

  private void loadSettings() {
    settingsJson = SettingsManager.loadSettings(this);
    savedPort = settingsJson.optInt("port", 9999);
    savedHttpsEnabled = settingsJson.optBoolean("https_enabled", false);
    savedLegacyPath = settingsJson.optString("storage_path", "");
    if (savedLegacyPath.isEmpty()) savedLegacyPath = null;
    savedUsername = settingsJson.optString("username", "");
    serverRunning = settingsJson.optBoolean("server_running", false);
    savedDiscoveryActive = settingsJson.optBoolean("discovery_active", false);
    GlobalVars.highSpeedMode = settingsJson.optBoolean("high_speed", false);
    GlobalVars.hostHtmlEnabled = settingsJson.optBoolean("host_html", false);
    GlobalVars.hostPhpEnabled = settingsJson.optBoolean("host_php", false);
    GlobalVars.localDnsEnabled = settingsJson.optBoolean("local_dns_enabled", false);
    GlobalVars.dnsUpstream = settingsJson.optString("dns_upstream", "8.8.8.8");
    GlobalVars.port = savedPort;
    GlobalVars.httpsEnabled = savedHttpsEnabled;
    if (savedLegacyPath != null) {
      GlobalVars.legacyPath = savedLegacyPath;
      GlobalVars.rootUri = null;
    }
    AuthManager.loadFromJson(settingsJson);
    savedUsername = AuthManager.getUsername();
    if (AuthManager.consumeLegacyMigrationFlag()) {
      AuthManager.saveToJson(settingsJson);
      SettingsManager.saveSettings(this, settingsJson);
    }
  }

  private void saveSettings() {
    try {
      settingsJson = SettingsManager.loadSettings(this);
      settingsJson.put("port", savedPort);
      settingsJson.put("ip", GlobalVars.ip != null ? GlobalVars.ip : "");
      settingsJson.put("https_enabled", savedHttpsEnabled);
      settingsJson.put("storage_path", savedLegacyPath != null ? savedLegacyPath : "");
      settingsJson.put("server_running", serverRunning);
      AuthManager.saveToJson(settingsJson);
      settingsJson.put("discovery_active", DiscoveryService.isActive());
      settingsJson.put("high_speed", GlobalVars.highSpeedMode);
      settingsJson.put("host_html", GlobalVars.hostHtmlEnabled);
      settingsJson.put("host_php", GlobalVars.hostPhpEnabled);
      settingsJson.put("local_dns_enabled", GlobalVars.localDnsEnabled);
      settingsJson.put("dns_upstream", GlobalVars.dnsUpstream);
      if (GlobalVars.rootUri != null) {
        settingsJson.put("mode", "saf");
        settingsJson.put("root_uri", GlobalVars.rootUri.toString());
      } else if (savedLegacyPath != null) {
        settingsJson.put("mode", "normal");
      }
      SettingsManager.saveSettings(this, settingsJson);
    } catch (JSONException e) {
      AppLogger.log("MainActivity", "Failed to save settings", e);
    }
  }

  private void updateServerIndicator(boolean running) {
    if (statusDotView != null) {
      statusDotView.setBackgroundResource(
          running ? R.drawable.bg_status_dot_running : R.drawable.bg_status_dot_stopped);
    }
    if (statusTextView != null) {
      statusTextView.setText(
          running ? R.string.server_state_running : R.string.server_state_stopped);
      statusTextView.setTextColor(
          getResources().getColor(running ? R.color.status_running : R.color.status_stopped));
      statusTextView.setBackgroundResource(
          running ? R.drawable.bg_home_status_running : R.drawable.bg_home_status_stopped);
    }
    Button startStopButton = (Button) findViewById(R.id.startStopButton);
    if (startStopButton != null) {
      startStopButton.setBackgroundResource(
          running ? R.drawable.bg_action_danger : R.drawable.bg_action_primary);
    }
  }

  private void updateStatusBar() {
    Window window = getWindow();
    int surfaceColor = getResources().getColor(R.color.background);
    window.setStatusBarColor(surfaceColor);
    window.setNavigationBarColor(surfaceColor);
    if (Build.VERSION.SDK_INT >= 29) {
      window.setStatusBarContrastEnforced(false);
      window.setNavigationBarContrastEnforced(false);
    }
    boolean isNight =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    if (Build.VERSION.SDK_INT >= 30) {
      WindowInsetsController controller = window.getInsetsController();
      if (controller != null) {
        int mask =
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        int appearance = isNight ? 0 : mask;
        controller.setSystemBarsAppearance(appearance, mask);
      }
    } else {
      View decor = window.getDecorView();
      int flags = decor.getSystemUiVisibility();
      if (Build.VERSION.SDK_INT >= 23) {
        if (isNight) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
      }
      if (Build.VERSION.SDK_INT >= 26) {
        if (isNight) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
      }
      decor.setSystemUiVisibility(flags);
    }
  }

  private void setupEdgeToEdge() {
    Window window = getWindow();
    window.clearFlags(
        WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
            | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
    window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
    updateStatusBar();
    if (Build.VERSION.SDK_INT >= 30) {
      setupEdgeToEdgeApi30();
    } else {
      setupEdgeToEdgeLegacy();
    }
  }

  private void setupEdgeToEdgeApi30() {
    getWindow().setDecorFitsSystemWindows(false);
    final View root = findViewById(R.id.edgeRoot);
    final int baseLeft = root.getPaddingLeft();
    final int baseTop = root.getPaddingTop();
    final int baseRight = root.getPaddingRight();
    final int baseBottom = root.getPaddingBottom();
    root.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          Insets safe =
              insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
          v.setPadding(
              baseLeft + safe.left,
              baseTop + safe.top,
              baseRight + safe.right,
              baseBottom + safe.bottom);
          return insets;
        });
    root.requestApplyInsets();
  }

  private void setupEdgeToEdgeLegacy() {
    View decor = getWindow().getDecorView();
    int flags = decor.getSystemUiVisibility();
    flags &=
        ~(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    decor.setSystemUiVisibility(flags);
  }

  @Override
  public void onConfigurationChanged(Configuration newConfig) {
    super.onConfigurationChanged(newConfig);
    updateStatusBar();
    loadData();
    if (portEditText != null)
      portEditText.setBackgroundTintList(
          ColorStateList.valueOf(getResources().getColor(R.color.text_primary)));
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    try {
      unregisterReceiver(ipUpdateReceiver);
    } catch (Exception ignored) {
    }
    try {
      unregisterReceiver(serverStopReceiver);
    } catch (Exception ignored) {
    }
    try {
      unregisterReceiver(bindResultReceiver);
    } catch (Exception ignored) {
    }
    if (discoveryDialog != null && discoveryDialog.isShowing()) discoveryDialog.dismiss();
    if (legacyFolderPicker != null) legacyFolderPicker.dismiss();
    stopRefreshTimer();
    if (cancelReappearRunnable != null) {
      uiHandler.removeCallbacks(cancelReappearRunnable);
      cancelReappearRunnable = null;
    }
    saveSettings();
  }

  private boolean hasLegacyStoragePermission() {
    if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
    return Build.VERSION.SDK_INT < 23
        || checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")
            == PackageManager.PERMISSION_GRANTED;
  }

  private boolean hasStoragePermission() {
    if (GlobalVars.rootUri != null) return true;
    return hasLegacyStoragePermission();
  }

  private boolean hasNotificationPermission() {
    return Build.VERSION.SDK_INT < 33
        || checkSelfPermission("android.permission.POST_NOTIFICATIONS")
            == PackageManager.PERMISSION_GRANTED;
  }

  private boolean hasLocationPermissionForDiscovery() {
    if (Build.VERSION.SDK_INT >= 31) {
      if (checkSelfPermission("android.permission.NEARBY_WIFI_DEVICES")
          == PackageManager.PERMISSION_GRANTED) return true;
      return checkSelfPermission("android.permission.ACCESS_COARSE_LOCATION")
              == PackageManager.PERMISSION_GRANTED
          || checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")
              == PackageManager.PERMISSION_GRANTED;
    } else if (Build.VERSION.SDK_INT >= 23)
      return checkSelfPermission("android.permission.ACCESS_COARSE_LOCATION")
              == PackageManager.PERMISSION_GRANTED
          || checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")
              == PackageManager.PERMISSION_GRANTED;
    return true;
  }

  private void requestStoragePermission() {
    if (Build.VERSION.SDK_INT >= 30) {
      Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
      intent.setData(Uri.parse("package:" + getPackageName()));
      try {
        startActivityForResult(intent, REQUEST_MANAGE_ALL_FILES_ACCESS);
      } catch (Exception e) {
        pendingLegacyPickerAfterStoragePermission = false;
        Toast.makeText(this, "Unable to open the file-access permission screen.", Toast.LENGTH_LONG)
            .show();
      }
      return;
    }
    if (Build.VERSION.SDK_INT >= 23) {
      requestPermissions(
          new String[] {"android.permission.WRITE_EXTERNAL_STORAGE"}, PERMISSION_REQUEST_STORAGE);
    } else if (pendingLegacyPickerAfterStoragePermission) {
      openLegacyPickerNow();
    }
  }

  private void requestNotificationPermission() {
    if (Build.VERSION.SDK_INT >= 33)
      requestPermissions(
          new String[] {"android.permission.POST_NOTIFICATIONS"}, PERMISSION_REQUEST_NOTIFICATION);
  }

  private void requestLocationPermission() {
    if (Build.VERSION.SDK_INT >= 31)
      requestPermissions(
          new String[] {"android.permission.NEARBY_WIFI_DEVICES"}, PERMISSION_REQUEST_LOCATION);
    else if (Build.VERSION.SDK_INT >= 23)
      requestPermissions(
          new String[] {"android.permission.ACCESS_COARSE_LOCATION"}, PERMISSION_REQUEST_LOCATION);
  }

  private void requestBatteryOptimization() {
    if (batteryOptimizationRequested) return;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
      if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
        batteryOptimizationRequested = true;
        prefs.edit().putBoolean("battery_optimization_requested", true).commit();
        return;
      }
    }
    batteryOptimizationRequested = true;
    prefs.edit().putBoolean("battery_optimization_requested", true).commit();
    Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
    intent.setData(Uri.parse("package:" + getPackageName()));
    try {
      startActivity(intent);
    } catch (Exception ignored) {
    }
  }

  @Override
  public void onRequestPermissionsResult(
      int requestCode, String[] permissions, int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == PERMISSION_REQUEST_STORAGE) {
      boolean granted =
          grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
      storagePermissionDenied = !granted;
      prefs.edit().putBoolean("storage_perm_denied", storagePermissionDenied).apply();
      if (pendingLegacyPickerAfterStoragePermission) {
        if (granted) {
          openLegacyPickerNow();
        } else {
          pendingLegacyPickerAfterStoragePermission = false;
          Toast.makeText(
                  this,
                  "Storage permission is needed for the Legacy File Picker. SAF does not need it.",
                  Toast.LENGTH_LONG)
              .show();
        }
      }
    } else if (requestCode == PERMISSION_REQUEST_NOTIFICATION) {
      if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
        notificationPermissionDenied = false;
        prefs.edit().putBoolean("notification_perm_denied", false).apply();
      } else {
        notificationPermissionDenied = true;
        prefs.edit().putBoolean("notification_perm_denied", true).apply();
      }
    } else if (requestCode == PERMISSION_REQUEST_LOCATION) {
      locationPermissionDenied =
          (grantResults.length > 0 && grantResults[0] != PackageManager.PERMISSION_GRANTED);
      prefs.edit().putBoolean("location_perm_denied", locationPermissionDenied).apply();
    }
  }

  public void onStartServerClick() {
    final String portStr = portEditText.getText().toString().trim();
    final String defaultPort = String.valueOf(savedPort > 0 ? savedPort : 9999);
    new Thread(
            () -> {
              final WeakReference<MainActivity> activityRef =
                  new WeakReference<>(MainActivity.this);
              boolean needDefault = portStr.isEmpty() && !RootChecker.isDeviceRooted();
              runOnUiThread(
                  () -> {
                    MainActivity act = activityRef.get();
                    if (act == null || act.isFinishing() || act.isDestroyed()) return;
                    final String effectivePort = needDefault ? defaultPort : portStr;
                    if (!effectivePort.isEmpty()) {
                      try {
                        int port = Integer.parseInt(effectivePort);
                        if (port >= 1 && port <= 65535) {
                          savedPort = port;
                          GlobalVars.port = port;
                        } else {
                          Toast.makeText(act, R.string.error_invalid_port, Toast.LENGTH_LONG)
                              .show();
                          return;
                        }
                      } catch (NumberFormatException e) {
                        Toast.makeText(act, R.string.error_invalid_port, Toast.LENGTH_LONG).show();
                        return;
                      }
                    }
                    if (GlobalVars.rootUri == null
                        && (GlobalVars.legacyPath == null
                            || GlobalVars.legacyPath.trim().isEmpty())) {
                      Toast.makeText(act, "Please choose a folder first.", Toast.LENGTH_LONG)
                          .show();
                      return;
                    }
                    if (!hasStoragePermission()) {
                      Toast.makeText(
                              act,
                              "Open Change and choose Legacy File Picker to grant storage access,"
                                  + " or choose SAF.",
                              Toast.LENGTH_LONG)
                          .show();
                      return;
                    }
                    if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission()) {
                      if (!notificationPermissionDenied) requestNotificationPermission();
                      else
                        Toast.makeText(
                                act, "Notification permission is required.", Toast.LENGTH_LONG)
                            .show();
                      return;
                    }
                    if (saveAll()) {
                      if (GlobalVars.rootUri == null
                          && (GlobalVars.legacyPath == null
                              || !new File(GlobalVars.legacyPath).exists())) {
                        Toast.makeText(
                                getBaseContext(),
                                "Please select a folder first.",
                                Toast.LENGTH_LONG)
                            .show();
                        return;
                      }
                      if (serverStartInProgress.compareAndSet(false, true)) {
                        performServerStart();
                      }
                    }
                  });
            })
        .start();
  }

  private void performServerStart() {
    Button startStopButton = (Button) findViewById(R.id.startStopButton);
    startStopButton.setEnabled(false);
    startStopButton.setText("Starting…");
    new Thread(
            () -> {
              boolean valid = true;
              if (savedHttpsEnabled) {
                try {
                  KeystoreProvider.getKeyStore(MainActivity.this);
                } catch (Exception e) {
                  valid = false;
                }
              }
              final boolean keystoreValid = valid;
              runOnUiThread(
                  () -> {
                    if (!keystoreValid) {
                      Toast.makeText(
                              MainActivity.this, "HTTPS keystore missing.", Toast.LENGTH_LONG)
                          .show();
                      startStopButton.setText(R.string.start_server_button);
                      startStopButton.setEnabled(true);
                      serverStartInProgress.set(false);
                      return;
                    }
                    continueServerStart(startStopButton);
                  });
            })
        .start();
  }

  private void continueServerStart(Button startStopButton) {
    serverRunning = true;
    saveSettings();
    startStopButton.setEnabled(true);
    startStopButton.setText(R.string.stop_server_button);
    ipTextView.setText("Detecting…");
    stopService(new Intent(this, ServerService.class));
    clearAppInternalData();
    GlobalVars.port = savedPort;
    GlobalVars.rootUri = GlobalVars.rootUri;
    GlobalVars.legacyPath = savedLegacyPath;
    GlobalVars.httpsEnabled = savedHttpsEnabled;
    try {
      if (GlobalVars.port < 1024)
        Toast.makeText(getBaseContext(), R.string.port_below_1024_warning, Toast.LENGTH_LONG)
            .show();
      updateServerIndicator(true);
      pathTextView.setEnabled(false);
      pathTextView.setTextColor(getResources().getColor(R.color.text_secondary));
      portEditText.setEnabled(false);
      portEditText.setTextColor(getResources().getColor(R.color.text_secondary));
      findViewById(R.id.changePathButton).setEnabled(false);
      secureButton.setEnabled(false);
      startService(new Intent(MainActivity.this, ServerService.class));
    } catch (Exception e) {
      AppLogger.log("MainActivity", "Error starting server", e);
      Toast.makeText(
              MainActivity.this, "Error starting server: " + e.getMessage(), Toast.LENGTH_LONG)
          .show();
      startStopButton.setText(R.string.start_server_button);
      secureButton.setEnabled(true);
    } finally {
      serverStartInProgress.set(false);
    }
  }

  private void clearAppInternalData() {
    GlobalVars.started = false;
    GlobalVars.ip = null;
  }

  public void onStopServerClick() {
    serverRunning = false;
    saveSettings();
    GlobalVars.started = false;
    serverStartedOnce = true;
    prefs.edit().putBoolean("server_started_once", true).apply();
    TextView tvIp = (TextView) findViewById(R.id.ipAddress);
    TextView tvPath = (TextView) findViewById(R.id.pathValue);
    EditText etPort = (EditText) findViewById(R.id.portInput);
    Button btnStartStop = (Button) findViewById(R.id.startStopButton);
    Button btnChange = (Button) findViewById(R.id.changePathButton);
    updateServerIndicator(false);
    tvIp.setText("0.0.0.0");
    tvPath.setEnabled(true);
    tvPath.setTextColor(getResources().getColor(R.color.text_primary));
    etPort.setEnabled(true);
    etPort.setTextColor(getResources().getColor(R.color.text_primary));
    btnChange.setEnabled(true);
    secureButton.setEnabled(true);
    btnStartStop.setText(R.string.start_server_button);
    stopService(new Intent(this, ServerService.class));
    GlobalVars.ip = "0.0.0.0";
    serverStartInProgress.set(false);
  }

  public boolean saveAll() {
    if (portEditText.getText().length() > 0) {
      try {
        int i = Integer.parseInt(portEditText.getText().toString());
        if (i >= 1 && i <= 65535) {
          saveAllSettings();
          return true;
        }
        Toast.makeText(
                this, getResources().getString(R.string.error_invalid_port), Toast.LENGTH_LONG)
            .show();
        return false;
      } catch (NumberFormatException e) {
        Toast.makeText(this, R.string.error_invalid_port, Toast.LENGTH_LONG).show();
        return false;
      }
    }
    saveAllSettings();
    return true;
  }

  public void saveAllSettings() {
    saveSettings();
  }

  public void onChangePathClick(View view) {
    showPickerChoiceDialog();
  }

  public void onStartStopClick(View view) {
    String btnText = ((Button) findViewById(R.id.startStopButton)).getText().toString();
    if (btnText.equals(getResources().getString(R.string.start_server_button)))
      onStartServerClick();
    else onStopServerClick();
  }

  public void onSecureClick(View view) {
    View layout = LayoutInflater.from(this).inflate(R.layout.dialog_credentials, null, false);
    EditText userEdit = layout.findViewById(R.id.credUsernameInput);
    EditText passEdit = layout.findViewById(R.id.credPasswordInput);
    EditText confirmEdit = layout.findViewById(R.id.credPasswordConfirmInput);
    Button removeButton = layout.findViewById(R.id.credRemoveProtectionButton);
    Button saveButton = layout.findViewById(R.id.credSaveSecureModeButton);
    Button cancelButton = layout.findViewById(R.id.credCancelButton);
    ImageButton passwordToggle = layout.findViewById(R.id.credPasswordToggle);
    ImageButton confirmPasswordToggle = layout.findViewById(R.id.credConfirmPasswordToggle);
    final boolean protectionEnabled = AuthManager.isAuthRequired();
    final String previousUsername = AuthManager.getUsername();
    if (userEdit != null) {
      userEdit.setText(previousUsername);
      if (android.os.Build.VERSION.SDK_INT >= 26) userEdit.setAutofillHints("username");
    }
    if (passEdit != null) {
      passEdit.setText("");
      passEdit.setHint(protectionEnabled ? "New password" : "Create a password");
      if (android.os.Build.VERSION.SDK_INT >= 26) passEdit.setAutofillHints("newPassword");
    }
    if (confirmEdit != null) {
      confirmEdit.setText("");
      if (android.os.Build.VERSION.SDK_INT >= 26) confirmEdit.setAutofillHints("newPassword");
    }
    bindPasswordVisibility(passEdit, passwordToggle);
    bindPasswordVisibility(confirmEdit, confirmPasswordToggle);
    AlertDialog dialog = new AlertDialog.Builder(this).setView(layout).create();
    dialog.show();
    applyDialogColors(dialog);
    if (removeButton != null)
      removeButton.setVisibility(protectionEnabled ? View.VISIBLE : View.GONE);
    if (saveButton != null) saveButton.setVisibility(protectionEnabled ? View.GONE : View.VISIBLE);
    Runnable refreshSaveVisibility =
        () -> {
          if (saveButton == null) return;
          if (!protectionEnabled) {
            saveButton.setVisibility(View.VISIBLE);
            updateSecureActionButtonLayout(removeButton, saveButton, cancelButton);
            return;
          }
          String user = userEdit == null ? "" : userEdit.getText().toString().trim();
          String pass = passEdit == null ? "" : passEdit.getText().toString();
          String confirmation = confirmEdit == null ? "" : confirmEdit.getText().toString();
          boolean changed =
              !user.equals(previousUsername) || !pass.isEmpty() || !confirmation.isEmpty();
          saveButton.setVisibility(changed ? View.VISIBLE : View.GONE);
          updateSecureActionButtonLayout(removeButton, saveButton, cancelButton);
        };
    TextWatcher actionWatcher =
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence value, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence value, int start, int before, int count) {
            refreshSaveVisibility.run();
          }

          @Override
          public void afterTextChanged(Editable value) {}
        };
    if (userEdit != null) userEdit.addTextChangedListener(actionWatcher);
    if (passEdit != null) passEdit.addTextChangedListener(actionWatcher);
    if (confirmEdit != null) confirmEdit.addTextChangedListener(actionWatcher);
    refreshSaveVisibility.run();
    dialog.setOnDismissListener(
        ignored -> {
          if (passEdit != null) passEdit.setText("");
          if (confirmEdit != null) confirmEdit.setText("");
        });
    if (dialog.getWindow() != null) {
      dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
    }
    if (cancelButton != null) cancelButton.setOnClickListener(v -> dialog.dismiss());
    if (saveButton != null)
      saveButton.setOnClickListener(
          v -> {
            String user = userEdit != null ? userEdit.getText().toString().trim() : "";
            String pass = passEdit != null ? passEdit.getText().toString() : "";
            String confirmation = confirmEdit != null ? confirmEdit.getText().toString() : "";
            if (!user.matches("[A-Za-z0-9._-]{3,64}")) {
              Toast.makeText(
                      MainActivity.this,
                      "Username must be 3–64 characters using letters, numbers, dot, underscore or"
                          + " hyphen.",
                      Toast.LENGTH_LONG)
                  .show();
              return;
            }
            if (pass.isEmpty() != confirmation.isEmpty()) {
              Toast.makeText(
                      MainActivity.this,
                      "Enter and confirm the new password in both fields.",
                      Toast.LENGTH_LONG)
                  .show();
              return;
            }
            if (pass.isEmpty()) {
              if (!protectionEnabled) {
                Toast.makeText(
                        MainActivity.this,
                        "Create a password to enable Secure Mode.",
                        Toast.LENGTH_LONG)
                    .show();
                return;
              }
              if (!user.equals(previousUsername)) {
                AuthManager.updateUsername(user);
                savedUsername = user;
                saveSettings();
                Toast.makeText(
                        MainActivity.this,
                        "Secure Mode username updated. Existing sessions were locked.",
                        Toast.LENGTH_LONG)
                    .show();
              } else {
                Toast.makeText(
                        MainActivity.this, "No Secure Mode changes to save.", Toast.LENGTH_SHORT)
                    .show();
              }
              dialog.dismiss();
              return;
            }
            if (pass.length() < 12 || pass.length() > 128) {
              Toast.makeText(
                      MainActivity.this, "Password must be 12–128 characters.", Toast.LENGTH_LONG)
                  .show();
              return;
            }
            if (!pass.equals(confirmation)) {
              Toast.makeText(
                      MainActivity.this,
                      "The password confirmation does not match.",
                      Toast.LENGTH_LONG)
                  .show();
              return;
            }
            try {
              AuthManager.saveCredentials(user, pass);
              savedUsername = user;
              saveSettings();
              Toast.makeText(
                      MainActivity.this,
                      "Secure Mode credentials saved. Existing browser sessions were locked.",
                      Toast.LENGTH_LONG)
                  .show();
              dialog.dismiss();
            } catch (IllegalArgumentException | IllegalStateException e) {
              Toast.makeText(MainActivity.this, e.getMessage(), Toast.LENGTH_LONG).show();
            }
          });
    if (removeButton != null && protectionEnabled) {
      removeButton.setOnClickListener(
          v ->
              new AlertDialog.Builder(MainActivity.this)
                  .setTitle("Remove Secure Mode?")
                  .setMessage(
                      "Protected file changes will no longer require a username and password."
                          + " Existing sessions will be locked.")
                  .setNegativeButton("Keep protection", null)
                  .setPositiveButton(
                      "Remove protection",
                      (confirmDialog, which) -> {
                        AuthManager.clearCredentials();
                        savedUsername = "";
                        saveSettings();
                        Toast.makeText(
                                MainActivity.this,
                                "Secure Mode protection removed.",
                                Toast.LENGTH_LONG)
                            .show();
                        dialog.dismiss();
                      })
                  .show());
    }
  }

  private void bindPasswordVisibility(EditText field, ImageButton toggle) {
    if (field == null || toggle == null) return;
    final boolean[] visible = {false};
    toggle.setImageResource(R.drawable.ic_visibility);
    toggle.setContentDescription("Show password");
    toggle.setOnClickListener(
        view -> {
          int selection = field.getSelectionStart();
          visible[0] = !visible[0];
          field.setTransformationMethod(
              visible[0]
                  ? android.text.method.HideReturnsTransformationMethod.getInstance()
                  : android.text.method.PasswordTransformationMethod.getInstance());
          toggle.setImageResource(
              visible[0] ? R.drawable.ic_visibility_off : R.drawable.ic_visibility);
          toggle.setContentDescription(visible[0] ? "Hide password" : "Show password");
          if (selection >= 0) field.setSelection(Math.min(selection, field.length()));
        });
  }

  private void updateSecureActionButtonLayout(
      Button removeButton, Button saveButton, Button cancelButton) {
    Button[] ordered = new Button[] {removeButton, saveButton, cancelButton};
    int visibleIndex = 0;
    for (Button button : ordered) {
      if (button == null || button.getVisibility() != View.VISIBLE) continue;
      ViewGroup.LayoutParams raw = button.getLayoutParams();
      LinearLayout.LayoutParams params;
      if (raw instanceof LinearLayout.LayoutParams) {
        params = (LinearLayout.LayoutParams) raw;
      } else {
        params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
      }
      params.width = ViewGroup.LayoutParams.MATCH_PARENT;
      params.height = dp(50);
      params.weight = 0f;
      params.leftMargin = 0;
      params.rightMargin = 0;
      params.topMargin = visibleIndex == 0 ? 0 : dp(9);
      button.setLayoutParams(params);
      button.setTextSize(14f);
      button.setSingleLine(true);
      button.setGravity(android.view.Gravity.CENTER);
      visibleIndex++;
    }
  }

  private void showPickerChoiceDialog() {
    View view = LayoutInflater.from(this).inflate(R.layout.dialog_storage_picker, null, false);
    View btnSAF = view.findViewById(R.id.storagePickerSafButton);
    View btnLegacy = view.findViewById(R.id.storagePickerLegacyButton);
    Button btnCancel = view.findViewById(R.id.storagePickerCancelButton);
    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setView(view);
    AlertDialog dlg = builder.create();
    if (btnSAF != null)
      btnSAF.setOnClickListener(
          v -> {
            dlg.dismiss();
            openSafPicker();
          });
    if (btnLegacy != null)
      btnLegacy.setOnClickListener(
          v -> {
            dlg.dismiss();
            showLegacyPicker();
          });
    if (btnCancel != null) btnCancel.setOnClickListener(v -> dlg.dismiss());
    dlg.show();
    applyDialogColors(dlg);
  }

  private String[] getLegacyDisplayInfo(String fullPath) {
    if (fullPath == null) return new String[] {"Unknown", ""};
    String cleanPath = fullPath;
    if (cleanPath.endsWith("/") && cleanPath.length() > 1)
      cleanPath = cleanPath.substring(0, cleanPath.length() - 1);
    if (cleanPath.equals("/")) return new String[] {"Root", ""};
    else if (cleanPath.startsWith("/storage/emulated")) {
      String base = "/storage/emulated";
      String rest = cleanPath.substring(base.length());
      if (rest.matches("/\\d+.*")) {
        rest = rest.replaceFirst("/\\d+", "");
        if (rest.isEmpty()) return new String[] {"Internal Storage", ""};
        if (rest.startsWith("/")) rest = rest.substring(1);
        return new String[] {"Internal Storage", rest};
      }
      return new String[] {"Internal Storage", rest.startsWith("/") ? rest.substring(1) : rest};
    } else if (cleanPath.startsWith("/storage/")) {
      String after = cleanPath.substring("/storage/".length());
      int slash = after.indexOf("/");
      if (slash != -1) {
        String volName = after.substring(0, slash);
        String type = volName.toLowerCase().contains("usb") ? "USB" : "SD CARD";
        String rel = after.substring(slash + 1);
        return new String[] {type, rel};
      } else return new String[] {after, ""};
    } else if (cleanPath.startsWith("/mnt/media_rw/")) {
      String after = cleanPath.substring("/mnt/media_rw/".length());
      int slash = after.indexOf("/");
      if (slash != -1) {
        String volName = after.substring(0, slash);
        String type = volName.toLowerCase().contains("usb") ? "USB" : "SD CARD";
        String rel = after.substring(slash + 1);
        return new String[] {type, rel};
      } else return new String[] {after, ""};
    } else {
      return new String[] {cleanPath, ""};
    }
  }

  private void updatePathDisplay() {
    if (GlobalVars.rootUri != null) {
      String[] info = getSafDisplayInfo(GlobalVars.rootUri);
      String label = info[0];
      String rel = info[1];
      if (rel.isEmpty()) pathTextView.setText(label);
      else {
        if (!rel.startsWith("/")) rel = "/" + rel;
        pathTextView.setText(label + rel);
      }
    } else if (GlobalVars.legacyPath != null) {
      String[] info = getLegacyDisplayInfo(GlobalVars.legacyPath);
      String label = info[0];
      String rel = info[1];
      if (rel.isEmpty()) pathTextView.setText(label);
      else {
        if (!rel.startsWith("/")) rel = "/" + rel;
        pathTextView.setText(label + rel);
      }
    } else {
      pathTextView.setText("No folder selected");
    }
  }

  private String getSafProviderLabel(Uri treeUri) {
    if (treeUri == null) return "SAF";
    String authority = treeUri.getAuthority();
    if (authority == null) return "SAF";
    String cached = safLabelCache.optString(authority, null);
    if (cached != null && !cached.equals("SAF")) return cached;
    String label = null;
    try {
      DocumentFile rootDir = DocumentFile.fromTreeUri(this, treeUri);
      if (rootDir != null) {
        String name = rootDir.getName();
        if (name != null && !name.isEmpty()) label = name;
      }
    } catch (Exception ignored) {
    }
    if (label == null) {
      Cursor cursor = null;
      try {
        Uri rootsUri = DocumentsContract.buildRootsUri(authority);
        cursor =
            getContentResolver()
                .query(
                    rootsUri, new String[] {DocumentsContract.Root.COLUMN_TITLE}, null, null, null);
        if (cursor != null && cursor.moveToFirst()) {
          int idx = cursor.getColumnIndex(DocumentsContract.Root.COLUMN_TITLE);
          if (idx >= 0) label = cursor.getString(idx);
        }
      } catch (Exception ignored) {
      } finally {
        if (cursor != null) {
          try {
            cursor.close();
          } catch (Exception ignored) {
          }
        }
      }
    }
    if (label != null && !label.isEmpty()) {
      try {
        safLabelCache.put(authority, label);
      } catch (JSONException ignored) {
      }
      return label;
    }
    return "SAF";
  }

  private String[] getSafDisplayInfo(Uri treeUri) {
    if (treeUri == null) return new String[] {"SAF", ""};
    try {
      String path = getPathFromTreeUri(treeUri);
      if (path != null && !path.isEmpty()) return getLegacyDisplayInfo(path);
    } catch (Exception e) {
    }
    if (Build.VERSION.SDK_INT >= 24) {
      try {
        StorageManager sm = (StorageManager) getSystemService(Context.STORAGE_SERVICE);
        if (sm != null) {
          StorageVolume volume = sm.getStorageVolume(treeUri);
          if (volume != null) {
            String desc = volume.getDescription(this);
            if (desc != null) {
              String relPath = extractRelativePath(treeUri);
              return relPath.isEmpty() ? new String[] {desc, ""} : new String[] {desc, relPath};
            }
          }
        }
      } catch (Exception e) {
      }
    }
    String appLabel = getSafProviderLabel(treeUri);
    String relPath = extractRelativePath(treeUri);
    if (relPath.isEmpty()) return new String[] {appLabel, ""};
    else return new String[] {appLabel, relPath};
  }

  private String extractRelativePath(Uri treeUri) {
    try {
      String docId = DocumentsContract.getTreeDocumentId(treeUri);
      if (docId == null) return "";
      int colon = docId.indexOf(':');
      if (colon >= 0) return docId.substring(colon + 1);
      else return docId;
    } catch (Exception e) {
      return "";
    }
  }

  private String getPathFromTreeUri(Uri treeUri) {
    if (Build.VERSION.SDK_INT < 21
        || treeUri == null
        || !"com.android.externalstorage.documents".equals(treeUri.getAuthority())) {
      return null;
    }
    try {
      String docId = DocumentsContract.getTreeDocumentId(treeUri);
      if (docId == null) return null;
      int separator = docId.indexOf(':');
      if (separator <= 0) return null;
      String volumeId = docId.substring(0, separator);
      String relativePath = docId.substring(separator + 1);
      File volumeRoot = null;
      if ("primary".equalsIgnoreCase(volumeId)) {
        volumeRoot = Environment.getExternalStorageDirectory();
      } else {
        File[] externalDirs = getExternalFilesDirs(null);
        for (File dir : externalDirs) {
          if (dir == null) continue;
          String absolute = dir.getAbsolutePath();
          int marker = absolute.indexOf("/Android/data/");
          if (marker < 0) marker = absolute.indexOf("/Android/data");
          if (marker <= 0) continue;
          File candidateRoot = new File(absolute.substring(0, marker)).getCanonicalFile();
          if (candidateRoot.getName().equalsIgnoreCase(volumeId)) {
            volumeRoot = candidateRoot;
            break;
          }
        }
        if (volumeRoot == null) volumeRoot = new File("/storage", volumeId);
      }
      File canonicalRoot = volumeRoot.getCanonicalFile();
      File candidate = new File(canonicalRoot, relativePath).getCanonicalFile();
      if (!candidate.toPath().startsWith(canonicalRoot.toPath()) || !candidate.isDirectory())
        return null;
      return candidate.getAbsolutePath();
    } catch (Exception e) {
      AppLogger.log("MainActivity", "Could not resolve selected SAF display path", e);
      return null;
    }
  }

  public void loadData() {
    Button startStopButton = (Button) findViewById(R.id.startStopButton);
    Button changePathButton = (Button) findViewById(R.id.changePathButton);
    boolean actuallyRunning = ServerService.isRunning();
    GlobalVars.started = actuallyRunning;
    if (actuallyRunning) {
      updateServerIndicator(true);
      ipTextView.setText(GlobalVars.ip != null ? GlobalVars.ip : "Detecting…");
      portEditText.setEnabled(false);
      portEditText.setTextColor(getResources().getColor(R.color.text_secondary));
      changePathButton.setEnabled(false);
      pathTextView.setEnabled(false);
      pathTextView.setTextColor(getResources().getColor(R.color.text_secondary));
      secureButton.setEnabled(false);
      startStopButton.setText(R.string.stop_server_button);
    } else {
      updateServerIndicator(false);
      ipTextView.setText("0.0.0.0");
      startStopButton.setText(R.string.start_server_button);
      secureButton.setEnabled(true);
      portEditText.setEnabled(true);
      portEditText.setTextColor(getResources().getColor(R.color.text_primary));
      pathTextView.setEnabled(true);
      pathTextView.setTextColor(getResources().getColor(R.color.text_primary));
      changePathButton.setEnabled(true);
    }
    syncDiscoveryButton();
  }

  private void syncDiscoveryButton() {
    if (findServersButton == null) return;
    findServersButton.setText(DiscoveryService.isActive() ? "Stop Discovery" : "Find Servers");
  }

  public void onFindServersClick(View view) {
    if (DiscoveryService.isActive()) {
      DiscoveryService.stop(this);
      findServersButton.setText("Find Servers");
      savedDiscoveryActive = false;
      saveSettings();
      if (cancelReappearRunnable != null) {
        uiHandler.removeCallbacks(cancelReappearRunnable);
        cancelReappearRunnable = null;
      }
      if (discoveryDialog != null && discoveryDialog.isShowing()) discoveryDialog.dismiss();
      Toast.makeText(this, "Discovery stopped.", Toast.LENGTH_SHORT).show();
      return;
    }
    if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission()) {
      if (!notificationPermissionDenied) {
        requestNotificationPermission();
      } else {
        Toast.makeText(
                this, "Notification permission is required for discovery.", Toast.LENGTH_LONG)
            .show();
      }
      return;
    }
    if (!hasLocationPermissionForDiscovery()) {
      if (!locationPermissionDenied) {
        requestLocationPermission();
      } else {
        Toast.makeText(
                this,
                "Nearby devices/location permission is required to find servers.",
                Toast.LENGTH_LONG)
            .show();
      }
      return;
    }
    DiscoveryService.start(this);
    savedDiscoveryActive = true;
    saveSettings();
    showDiscoveryDialog();
  }

  private void showDiscoveryDialog() {
    if (discoveryDialog != null && discoveryDialog.isShowing()) {
      discoveryDialog.dismiss();
    }
    View content = LayoutInflater.from(this).inflate(R.layout.dialog_discovery, null, false);
    discoveryStatusText = content.findViewById(R.id.discoveryStatusText);
    discoveryEmptyState = content.findViewById(R.id.discoveryEmptyState);
    discoveryProgress = content.findViewById(R.id.discoveryProgress);
    discoveryListView = content.findViewById(R.id.discoveryListView);
    Button closeButton = content.findViewById(R.id.discoveryCloseButton);
    discoveryAdapter = new DiscoveryServerAdapter();
    discoveryListView.setAdapter(discoveryAdapter);
    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setView(content);
    builder.setCancelable(true);
    discoveryDialog = builder.create();
    discoveryDialog.setOnDismissListener(
        d -> {
          discoveryDialogShown = false;
          stopRefreshTimer();
          discoveryDialog = null;
          discoveryAdapter = null;
          discoveryStatusText = null;
          discoveryEmptyState = null;
          discoveryProgress = null;
          discoveryListView = null;
        });
    discoveryListView.setOnItemClickListener(
        (parent, row, pos, id) -> {
          ProbeHelper.DiscoveredServer server =
              discoveryAdapter != null ? discoveryAdapter.getItem(pos) : null;
          if (server == null) return;
          String proto = server.probedProtocol;
          if (proto == null
              || proto.equalsIgnoreCase("OFFLINE")
              || proto.equalsIgnoreCase("Detecting…")) return;
          String url =
              proto.toLowerCase(java.util.Locale.ROOT) + "://" + server.host + ":" + server.port;
          try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
          } catch (Exception e) {
            Toast.makeText(
                    MainActivity.this,
                    "No browser is available to open this server.",
                    Toast.LENGTH_LONG)
                .show();
          }
        });
    if (closeButton != null) {
      closeButton.setOnClickListener(
          v -> {
            discoveryDialogShown = false;
            stopRefreshTimer();
            if (discoveryDialog != null) discoveryDialog.dismiss();
          });
    }
    discoveryDialog.show();
    applyDialogColors(discoveryDialog);
    discoveryDialogShown = true;
    findServersButton.setText("Stop Discovery");
    refreshDiscoveryDialog();
    startRefreshTimer();
  }

  private void refreshDiscoveryDialog() {
    if (discoveryDialog == null || !discoveryDialog.isShowing() || discoveryAdapter == null) return;
    List<ProbeHelper.DiscoveredServer> list = DiscoveryService.getDiscoveredServers();
    discoveryAdapter.clear();
    discoveryAdapter.addAll(list);
    discoveryAdapter.notifyDataSetChanged();
    boolean empty = list.isEmpty();
    if (discoveryEmptyState != null) {
      discoveryEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
    }
    if (discoveryProgress != null) {
      discoveryProgress.setVisibility(empty ? View.VISIBLE : View.GONE);
    }
    if (discoveryListView != null) {
      discoveryListView.setVisibility(empty ? View.GONE : View.VISIBLE);
    }
    if (discoveryStatusText != null) {
      if (empty) {
        discoveryStatusText.setText("Scanning your local network…");
      } else {
        discoveryStatusText.setText(
            list.size() == 1
                ? "1 server found · Tap a row to open"
                : list.size() + " servers found · Tap a row to open");
      }
    }
  }

  private void startRefreshTimer() {
    if (refreshTimerRunnable == null) {
      refreshTimerRunnable = new RefreshTimerTask();
    }
    uiHandler.removeCallbacks(refreshTimerRunnable);
    uiHandler.postDelayed(refreshTimerRunnable, REFRESH_INTERVAL_MS);
  }

  private void stopRefreshTimer() {
    if (refreshTimerRunnable != null) uiHandler.removeCallbacks(refreshTimerRunnable);
  }

  private void applyDialogColors(AlertDialog dialog) {
    if (dialog == null) return;
    int tc = getResources().getColor(R.color.text_primary);
    int sc = getResources().getColor(R.color.text_secondary);
    int accent = getResources().getColor(R.color.accent_foreground);
    TextView title = dialog.findViewById(android.R.id.title);
    if (title != null) title.setTextColor(tc);
    TextView message = dialog.findViewById(android.R.id.message);
    if (message != null) message.setTextColor(sc);
    Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
    Button neg = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
    Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
    if (pos != null) pos.setTextColor(accent);
    if (neg != null) neg.setTextColor(tc);
    if (neutral != null) neutral.setTextColor(sc);
    Window window = dialog.getWindow();
    if (window != null) {
      window.setBackgroundDrawableResource(R.drawable.bg_dialog_surface);
      android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
      int width = Math.min(metrics.widthPixels - dp(32), dp(520));
      window.setLayout(Math.max(dp(280), width), WindowManager.LayoutParams.WRAP_CONTENT);
      window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
  }

  private int dp(float value) {
    return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
  }

  private void setAllTextViewColors(View parent, int tc, int hc) {
    if (parent instanceof ViewGroup) {
      for (int i = 0; i < ((ViewGroup) parent).getChildCount(); i++) {
        View child = ((ViewGroup) parent).getChildAt(i);
        if (child instanceof TextView) {
          ((TextView) child).setTextColor(tc);
          if (((TextView) child).getHint() != null) ((TextView) child).setHintTextColor(hc);
        }
        if (child instanceof ViewGroup) setAllTextViewColors(child, tc, hc);
      }
    }
  }
}
