package studio.topt.webserver.server;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.R;
import studio.topt.webserver.SettingsManager;
import studio.topt.webserver.receiver.NotificationActionReceiver;
import studio.topt.webserver.ui.MainActivity;
import studio.topt.webserver.util.AppLogger;
import studio.topt.webserver.util.RootChecker;
import studio.topt.webserver.util.RootHelper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.*;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.*;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class ServerService extends Service implements NetworkMonitor.Listener {
    private static final String TAG = "WebServer";
    private static final String CHANNEL_ID = "webserver_channel";
    private static final int NOTIFICATION_ID = 1;
    public static final String ACTION_BIND_FAILED = "studio.topt.webserver.BIND_FAILED";
    public static final String ACTION_SERVER_STOPPED = "studio.topt.webserver.SERVER_STOPPED";

    public static final String ACTION_START_SSH_TUNNEL = "studio.topt.webserver.START_SSH_TUNNEL";
    public static final String ACTION_STOP_SSH_TUNNEL = "studio.topt.webserver.STOP_SSH_TUNNEL";
    public static final String ACTION_SSH_TUNNEL_READY = "studio.topt.webserver.SSH_TUNNEL_READY";
    public static final String ACTION_SSH_TUNNEL_STOPPED = "studio.topt.webserver.SSH_TUNNEL_STOPPED";
    public static final String ACTION_SSH_TUNNEL_STATUS = "studio.topt.webserver.SSH_TUNNEL_STATUS";
    public static final String EXTRA_SSH_TUNNEL_INFO = "ssh_info";
    public static final String EXTRA_SSH_TUNNEL_REASON = "ssh_reason";
    public static final String EXTRA_SSH_TUNNEL_STATUS = "ssh_status";
    public static final String EXTRA_SSH_TUNNEL_URL = "ssh_url";

    private static final AtomicBoolean sIsRunning = new AtomicBoolean(false);
    public static boolean isRunning() { return sIsRunning.get(); }

    private static Context context;
    private volatile boolean stopped = false;
    private volatile Server mainServer;
    private Runnable mainServerHealthCheckRunnable;
    private static final long MAIN_SERVER_HEALTH_CHECK_INTERVAL_MS = 30000;
    private Server localhostServer;
    private String currentIp = null;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;
    private final Object serverLock = new Object();
    // Main-server/NSD callbacks and SSH tunnel retry/health callbacks must be
    // isolated: restarting the LAN listener must not cancel tunnel monitoring.
    private final Handler retryHandler = new Handler(Looper.getMainLooper());
    private final Handler sshHandler = new Handler(Looper.getMainLooper());
    private static final int MAX_RETRIES = 3;

    private NsdManager nsdManager;
    private NsdManager.RegistrationListener registrationListener;
    private String mServiceName = "WebServer";
    private boolean registrationInProgress = false;
    private Runnable registerRunnable;
    private String registrationInstanceSuffix = "";
    private volatile LocalDnsServer localDnsServer;
    private boolean dnsForwardingActive = false;
    private final SshTunnelManager sshTunnelManager = new SshTunnelManager();
    private volatile boolean sshTunnelRetryActive = false;
    private volatile boolean sshTunnelStopRequested = false;
    private volatile boolean sshTunnelAttemptInFlight = false;
    private final AtomicBoolean sshTunnelStopInProgress = new AtomicBoolean(false);
    private volatile int sshTunnelRetryAttempt = 0;
    private Runnable sshTunnelRetryRunnable;
    private Runnable sshTunnelHealthCheckRunnable;
    private static final long[] SSH_TUNNEL_RETRY_DELAYS_MS = {5000, 10000, 20000};
    private static final int SSH_TUNNEL_MAX_RETRIES = SSH_TUNNEL_RETRY_DELAYS_MS.length;
    private static final long SSH_TUNNEL_HEALTH_CHECK_INTERVAL_MS = 20000;

    private final BroadcastReceiver screenReceiver = new ScreenReceiver();
    private NetworkMonitor networkMonitor;
    private final AtomicBoolean localhostStarting = new AtomicBoolean(false);
    private final AtomicBoolean restartInProgress = new AtomicBoolean(false);

    private class ScreenReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent intent) {
            refreshNotification();
        }
    }

    @Override public void onNetworkAvailable() {
        if (stopped) return;
        AppLogger.log(TAG, "Network available");
        if (mainServer == null || !mainServer.isAlive()) {
            restartServer(false);
        }
        if (sshTunnelRetryActive && !sshTunnelManager.isRunning()) {
            if (sshTunnelRetryRunnable != null) {
                sshHandler.removeCallbacks(sshTunnelRetryRunnable);
                sshTunnelRetryRunnable = null;
            }
            if (sshTunnelHealthCheckRunnable != null) {
                sshHandler.removeCallbacks(sshTunnelHealthCheckRunnable);
                sshTunnelHealthCheckRunnable = null;
            }
            sshTunnelRetryAttempt = 0;
            attemptSshTunnelConnect();
        }
    }

    @Override public void onNetworkLost() {
        if (stopped) return;
        AppLogger.log(TAG, "Network lost");
        stopMainServer();
    }

    @Override public void onIpChanged(String newIp) {
        if (stopped) return;
        AppLogger.log(TAG, "Display IP changed to " + newIp);
        if (!newIp.equals(currentIp)) {
            currentIp = newIp;
            GlobalVars.ip = newIp;
            updateIpInSettings(newIp);
            broadcastIp(newIp);
            restartServer(false);
        } else {
            currentIp = newIp;
            GlobalVars.ip = newIp;
            updateIpInSettings(newIp);
            broadcastIp(newIp);
        }
    }

    private void restartServer(boolean determineIp) {
        if (!restartInProgress.compareAndSet(false, true)) {
            return;
        }
        try {
            retryHandler.removeCallbacksAndMessages(null);
            stopMainServer();
            teardownLocalDnsServer();
            if (determineIp) {
                currentIp = determineBestIp();
            }
            if (currentIp == null || "127.0.0.1".equals(currentIp)) {
                currentIp = "127.0.0.1";
                GlobalVars.ip = "127.0.0.1";
                updateIpInSettings("127.0.0.1");
                broadcastIp("127.0.0.1");
                return;
            }
            GlobalVars.ip = currentIp;
            updateIpInSettings(currentIp);
            broadcastIp(currentIp);
            startMainServer();
            setupLocalDnsServer();
            retryHandler.post(() -> registerNsdService(GlobalVars.port));
        } finally {
            restartInProgress.set(false);
        }
    }

    private class NsdRegistrationListener implements NsdManager.RegistrationListener {
        @Override public void onRegistrationFailed(NsdServiceInfo si, int errorCode) {
            registrationInProgress = false;
        }
        @Override public void onUnregistrationFailed(NsdServiceInfo si, int errorCode) {}
        @Override public void onServiceRegistered(NsdServiceInfo si) {
            registrationInProgress = false;
        }
        @Override public void onServiceUnregistered(NsdServiceInfo si) {}
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        context = this;
        stopped = false;

        KeystoreProvider.ensureKeystore(this);

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            stopSelf(); return;
        }

        createNotificationChannel();
        startForegroundWithType();

        WifiManager wm = (WifiManager) getSystemService(WIFI_SERVICE);
        if (wm != null) {
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL, "WebServer::WifiLock");
            wifiLock.setReferenceCounted(false);
            wifiLock.acquire();
        }

        IntentFilter screenFilter = new IntentFilter();
        screenFilter.addAction(Intent.ACTION_SCREEN_OFF);
        screenFilter.addAction(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 34) {
            registerReceiver(screenReceiver, screenFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenReceiver, screenFilter);
        }

        sIsRunning.set(true);
    }

    private void refreshNotification() {
        if (!hasNotificationPermission()) { stopSelf(); return; }
        Notification notification = buildNotification();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIFICATION_ID, notification);
        startForegroundWithType();
    }

    private void startForegroundWithType() {
        if (!hasNotificationPermission()) { stopSelf(); return; }
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE | ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private boolean hasNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33)
            return checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        return true;
    }

    public void onTimeout(int startId, int fgsType) {}

    @Override public void onDestroy() {
        stopped = true;
        sIsRunning.set(false);
        GlobalVars.started = false;
        boolean tunnelWasActive = sshTunnelRetryActive || sshTunnelAttemptInFlight || sshTunnelManager.isRunning();
        sshTunnelRetryActive = false;
        sshTunnelStopRequested = true;
        if (networkMonitor != null) {
            networkMonitor.stop();
            networkMonitor = null;
        }
        stopMainServer();
        stopLocalhostServer();
        unregisterNsdService();
        teardownLocalDnsServer();
        try {
            if (tunnelWasActive) sshTunnelManager.stop();
            persistSshTunnelState(false, "", "");
        } catch (Exception e) {
            AppLogger.log(TAG, "Failed to clean up SSH tunnel state", e);
        }
        releaseWakeLock();
        if (wifiLock != null) {
            try { wifiLock.release(); } catch (Exception ignored) {}
            wifiLock = null;
        }
        try { unregisterReceiver(screenReceiver); } catch (Exception ignored) {}
        retryHandler.removeCallbacksAndMessages(null);
        sshHandler.removeCallbacksAndMessages(null);
        if (Build.VERSION.SDK_INT >= 34) {
            stopForeground(Service.STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        broadcastServerStopped();
        context = null;
        super.onDestroy();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        context = this;
        if (intent != null && ACTION_START_SSH_TUNNEL.equals(intent.getAction())) {
            handleStartSshTunnel();
            return START_STICKY;
        }
        if (intent != null && ACTION_STOP_SSH_TUNNEL.equals(intent.getAction())) {
            handleStopSshTunnel("Stopped");
            return START_STICKY;
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            stopSelf();
            return START_NOT_STICKY;
        }

        stopped = false;

        JSONObject settings = SettingsManager.loadSettings(context);
        if (!settings.optBoolean("server_running", false)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        loadData();

        if (intent != null) {
            startForegroundWithType();
        } else {
            refreshNotification();
        }

        GlobalVars.started = true;

        ensureLocalhostServerRunning();

        restartServer(true);

        if (networkMonitor == null) {
            networkMonitor = new NetworkMonitor(this, this);
            networkMonitor.start();
        }

        if (settings.optBoolean("discovery_active", false) && !DiscoveryService.isActive()) {
            DiscoveryService.start(this);
        }

        return START_NOT_STICKY;
    }

    @Override public void onTaskRemoved(Intent rootIntent) {
        Intent restartIntent = new Intent(getApplicationContext(), ServerService.class);
        restartIntent.setPackage(getPackageName());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(restartIntent);
        else startService(restartIntent);
        super.onTaskRemoved(rootIntent);
    }

    private String determineBestIp() {
        String wifiIp = getWifiClientIp(); if (wifiIp != null) return wifiIp;
        String apIp = findInterfaceIp("ap0","wlan1","swlan0"); if (apIp != null) return apIp;
        String cellIp = getCellularIp(); if (cellIp != null) return cellIp;
        String v6Ip = getFirstIpv6(); if (v6Ip != null) return v6Ip;
        return null;
    }

    private String getWifiClientIp() {
        if (Build.VERSION.SDK_INT >= 21) {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network network = cm.getActiveNetwork();
                if (network != null && cm.getNetworkCapabilities(network) != null &&
                    cm.getNetworkCapabilities(network).hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    LinkProperties lp = cm.getLinkProperties(network);
                    if (lp != null) for (LinkAddress addr : lp.getLinkAddresses()) {
                        InetAddress ia = addr.getAddress();
                        if (ia instanceof Inet4Address && !ia.isLoopbackAddress()) {
                            String ip = ia.getHostAddress();
                            if (isIpValid(ip)) return ip;
                        }
                    }
                }
            }
        }
        try {
            WifiManager wm = (WifiManager) getSystemService(WIFI_SERVICE);
            if (wm != null && wm.isWifiEnabled()) {
                android.net.wifi.WifiInfo info = wm.getConnectionInfo();
                if (info != null) { int ipInt = info.getIpAddress(); if (ipInt != 0) { String ip = GlobalVars.intAIp(ipInt); if (isIpValid(ip)) return ip; } }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String getCellularIp() {
        if (Build.VERSION.SDK_INT >= 21) {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) for (Network network : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                    LinkProperties lp = cm.getLinkProperties(network);
                    if (lp != null) for (LinkAddress addr : lp.getLinkAddresses()) {
                        InetAddress ia = addr.getAddress();
                        if (ia instanceof Inet4Address && !ia.isLoopbackAddress()) {
                            String ip = ia.getHostAddress();
                            if (isIpValid(ip)) return ip;
                        }
                    }
                }
            }
        }
        return findInterfaceIp("rmnet0","rmnet1","rmnet2","rmnet_data0","rmnet_data1","wwan0","pdp0","ccmni0","usb0","rndis0");
    }

    private String findInterfaceIp(String... preferred) {
        try {
            for (String p : preferred) {
                Enumeration<NetworkInterface> ifEnum = NetworkInterface.getNetworkInterfaces();
                while (ifEnum.hasMoreElements()) {
                    NetworkInterface ni = ifEnum.nextElement();
                    if (ni.getName().equalsIgnoreCase(p) && ni.isUp()) { String ip = getFirstIpv4(ni); if (ip != null) return ip; }
                }
            }
            Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
            while (all.hasMoreElements()) {
                NetworkInterface ni = all.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String ip = getFirstIpv4(ni); if (ip != null) return ip;
            }
        } catch (SocketException ignored) {}
        return null;
    }

    private String getFirstIpv4(NetworkInterface ni) {
        Enumeration<InetAddress> addrs = ni.getInetAddresses();
        while (addrs.hasMoreElements()) {
            InetAddress ia = addrs.nextElement();
            if (ia instanceof Inet4Address && !ia.isLoopbackAddress()) { String ip = ia.getHostAddress(); if (isIpValid(ip)) return ip; }
        }
        return null;
    }

    private String getFirstIpv6() {
        try {
            Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
            while (all.hasMoreElements()) {
                NetworkInterface ni = all.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress ia = addrs.nextElement();
                    if (ia instanceof Inet6Address && !ia.isLoopbackAddress() && !ia.isLinkLocalAddress() && !ia.isMulticastAddress()) {
                        String ip = ia.getHostAddress();
                        if (ip != null && !ip.contains("::1")) return ip;
                    }
                }
            }
        } catch (SocketException ignored) {}
        return null;
    }

    private void broadcastIp(String ipv4) {
        Intent intent = new Intent("studio.topt.webserver.IP_UPDATED");
        intent.putExtra("ip", ipv4 != null ? ipv4 : "");
        intent.setPackage(getPackageName());
        sendBroadcast(intent);
    }

    private void setupLocalDnsServer() {
        JSONObject settings = SettingsManager.loadSettings(context);
        boolean dnsEnabled = settings.optBoolean("local_dns_enabled", false);
        GlobalVars.localDnsEnabled = dnsEnabled;
        if (!dnsEnabled || !RootChecker.isDeviceRooted() || stopped) {
            GlobalVars.localDnsActive = false;
            return;
        }
        final String bindIp = currentIp;
        new Thread(() -> {
            try {
                synchronized (serverLock) {
                    if (stopped || localDnsServer != null) return;
                    localDnsServer = new LocalDnsServer(bindIp);
                    localDnsServer.start();
                }
                dnsForwardingActive = true;
                boolean ok = RootHelper.setupDnsPortForwarding(LocalDnsServer.INTERNAL_PORT).get();
                GlobalVars.localDnsActive = ok;
                if (!ok && !stopped) {
                    retryHandler.post(() -> Toast.makeText(context, "Local DNS port redirect failed", Toast.LENGTH_SHORT).show());
                }
            } catch (Exception e) {
                AppLogger.log(TAG, "Failed to start local DNS server", e);
                GlobalVars.localDnsActive = false;
            }
        }).start();
    }

    private void teardownLocalDnsServer() {
        synchronized (serverLock) {
            if (localDnsServer != null) {
                localDnsServer.stopServer();
                localDnsServer = null;
            }
        }
        if (dnsForwardingActive) {
            RootHelper.removeDnsPortForwarding(LocalDnsServer.INTERNAL_PORT);
            dnsForwardingActive = false;
        }
        GlobalVars.localDnsActive = false;
    }

    private void handleStartSshTunnel() {
        if (stopped) {
            persistSshTunnelState(false, "", "");
            broadcastSshTunnelStopped("Server is stopped");
            return;
        }

        // Always reconcile the local listeners before returning for an already-active SSH
        // session. This is intentionally idempotent: healthy listeners are reused, while a
        // listener that died independently is recreated on the same address/port.
        try {
            ensureLocalServersStartedForTunnel();
        } catch (Exception e) {
            AppLogger.log(TAG, "Could not prepare local servers for Go Online", e);
            persistSshTunnelState(false, "", "");
            broadcastSshTunnelStopped("Could not start the local server");
            return;
        }

        if (sshTunnelManager.isRunning()) {
            sshTunnelRetryActive = true;
            scheduleSshTunnelHealthCheck();
            return;
        }
        if (sshTunnelRetryActive || sshTunnelAttemptInFlight) return;

        sshTunnelStopInProgress.set(false);
        sshTunnelStopRequested = false;
        sshTunnelRetryActive = true;
        sshTunnelRetryAttempt = 0;
        persistSshTunnelProgress("Preparing a public connection...");
        attemptSshTunnelConnect();
    }

    /**
     * Starts the LAN-facing server and SSH loopback backend as one Go Online session.
     * Existing live listeners are reused; only missing or dead listeners are started.
     */
    private void ensureLocalServersStartedForTunnel() {
        stopped = false;
        loadData();
        GlobalVars.started = true;
        SettingsManager.updateSetting(this, "server_running", true);

        ensureLocalhostServerRunning();

        if (isMainServerRunning()) {
            if (currentIp != null) {
                GlobalVars.ip = currentIp;
                broadcastIp(currentIp);
            }
            scheduleMainServerHealthCheck();
            if (localDnsServer == null) setupLocalDnsServer();
        } else {
            String detectedIp = determineBestIp();
            if (isIpValid(detectedIp)) {
                currentIp = detectedIp;
                GlobalVars.ip = detectedIp;
                updateIpInSettings(detectedIp);
                broadcastIp(detectedIp);
                startMainServer();
                setupLocalDnsServer();
            } else {
                AppLogger.log(TAG, "No LAN address is available; Go Online will use the loopback backend only");
                currentIp = detectedIp;
            }
        }

        if (networkMonitor == null) {
            networkMonitor = new NetworkMonitor(this, this);
            networkMonitor.start();
        }

        JSONObject settings = SettingsManager.loadSettings(this);
        if (settings.optBoolean("discovery_active", false) && !DiscoveryService.isActive()) {
            DiscoveryService.start(this);
        }
    }

    private boolean isMainServerRunning() {
        synchronized (serverLock) {
            return mainServer != null && mainServer.isAlive();
        }
    }

    private void ensureLocalhostServerRunning() {
        synchronized (serverLock) {
            if (localhostServer != null && !localhostServer.isAlive()) {
                localhostServer = null;
            }
            if (localhostServer == null && localhostStarting.compareAndSet(false, true)) {
                startLocalhostServer(GlobalVars.port);
            }
        }
    }

    /**
     * Makes one connection attempt, trying every built-in candidate host in turn. On total
     * failure this schedules a backed-off retry via scheduleSshTunnelRetry() rather than
     * giving up outright: free relay hosts are known to have unannounced outages, and a
     * person who switched the tunnel on almost always wants it to keep trying quietly
     * rather than silently stop the first time one host doesn't answer.
     */
    private void attemptSshTunnelConnect() {
        if (!sshTunnelRetryActive || stopped || sshTunnelAttemptInFlight) return;
        ensureLocalhostServerRunning();
        List<SshTunnelManager.Config> candidates = new ArrayList<>();
        // Pinggy's current free SSH endpoint is free.pinggy.io:443 and its documented
        // HTTP-tunnel syntax uses remote port 0. JSch's string overload handles that
        // allocation and returns the assigned port. The "qr" username requests its
        // human-readable QR/banner output, which also includes the public URLs.
        candidates.add(new SshTunnelManager.Config("free.pinggy.io", 443, "qr", 0, false));
        // localhost.run uses an allocated HTTP hostname on remote port 80 and supports
        // structured JSON status output. Use SSH port 22 as documented; failures fall
        // through to the next provider rather than being treated as a ready tunnel.
        candidates.add(new SshTunnelManager.Config("localhost.run", 22, "nokey", 80, true));
        // Serveo remains a final fallback; port 443 helps on networks that block port 22.
        candidates.add(new SshTunnelManager.Config("serveo.net", 443, "serveo", 80, false));
        final int port = GlobalVars.port;
        final AtomicBoolean stoppedCallbackFired = new AtomicBoolean(false);
        sshTunnelAttemptInFlight = true;
        new Thread(() -> {
          try {
            boolean ready = false;
            for (int i = 0; i < 20; i++) {
                synchronized (serverLock) {
                    if (localhostServer != null && localhostServer.isAlive()) { ready = true; break; }
                }
                try { Thread.sleep(100); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
            }
            if (!ready) {
                sshTunnelRetryActive = false;
                persistSshTunnelState(false, "", "");
                broadcastSshTunnelStopped("Local server didn't start in time");
                return;
            }
            boolean launched;
            try {
                SshTunnelManager.Listener sshListener = new SshTunnelManager.Listener() {
                    @Override public void onConnected(String info, String publicUrl) {
                        sshTunnelRetryAttempt = 0;
                        persistSshTunnelState(true, info, publicUrl);
                        Intent intent = new Intent(ACTION_SSH_TUNNEL_READY);
                        intent.setPackage(getPackageName());
                        intent.putExtra(EXTRA_SSH_TUNNEL_INFO, info);
                        intent.putExtra(EXTRA_SSH_TUNNEL_URL, publicUrl);
                        sendBroadcast(intent);
                        scheduleSshTunnelHealthCheck();
                    }
                    @Override public void onStopped(String reason) {
                        stoppedCallbackFired.set(true);
                        persistSshTunnelState(false, "", "");
                        if (sshTunnelRetryActive) {
                            scheduleSshTunnelRetry(reason);
                        } else {
                            broadcastSshTunnelStopped(reason);
                        }
                    }
                    @Override public void onStatus(String status) {
                        persistSshTunnelProgress(status);
                        Intent intent = new Intent(ACTION_SSH_TUNNEL_STATUS);
                        intent.setPackage(getPackageName());
                        intent.putExtra(EXTRA_SSH_TUNNEL_STATUS, status);
                        sendBroadcast(intent);
                    }
                };
                launched = sshTunnelManager.startWithFallback(candidates, port, getFilesDir(), sshListener);
            } catch (Exception e) {
                AppLogger.log(TAG, "Failed to start SSH tunnel", e);
                launched = false;
            }
            if (!launched && !stoppedCallbackFired.get() && !sshTunnelStopRequested && !stopped) {
                // A genuine unexpected failure (e.g. an exception startWithFallback didn't
                // wrap itself) - not the same as being stopped mid-attempt, which
                // handleStopSshTunnel() already reports with its own, correct reason.
                sshTunnelRetryActive = false;
                persistSshTunnelState(false, "", "");
                broadcastSshTunnelStopped("Could not start the SSH tunnel");
            }
          } finally {
            sshTunnelAttemptInFlight = false;
          }
        }, "SshTunnelStarter").start();
    }

    /**
     * Re-queues attemptSshTunnelConnect() with a capped, increasing delay (5s, 10s, then 20s)
     * so a still-down relay isn't hammered, while recovery after a brief outage stays
     * reasonably quick. After SSH_TUNNEL_MAX_RETRIES failures (roughly two minutes total,
     * once the fallback candidates' own shorter per-host timeout is factored in) this stops
     * and reports a clear, final failure instead of retrying forever in the background - a
     * person watching the toggle deserves a definite answer, not indefinite silent spinning.
     * A fresh tap of Start resets the count and tries again. Also cancelled outright by
     * handleStopSshTunnel(), onDestroy(), and - early, once a network change looks promising -
     * onNetworkAvailable().
     */
    private void scheduleSshTunnelRetry(String lastReason) {
        if (!sshTunnelRetryActive || stopped) return;
        if (sshTunnelRetryAttempt >= SSH_TUNNEL_MAX_RETRIES) {
            sshTunnelRetryActive = false;
            broadcastSshTunnelStopped("Couldn't connect after several tries. " + lastReason);
            return;
        }
        long delay = SSH_TUNNEL_RETRY_DELAYS_MS[sshTunnelRetryAttempt];
        sshTunnelRetryAttempt++;
        int attemptNumber = sshTunnelRetryAttempt;
        String retryStatus = "Retrying (" + attemptNumber + "/" + SSH_TUNNEL_MAX_RETRIES
                + ") in " + (delay / 1000) + "s...";
        persistSshTunnelProgress(retryStatus);
        Intent intent = new Intent(ACTION_SSH_TUNNEL_STATUS);
        intent.setPackage(getPackageName());
        intent.putExtra(EXTRA_SSH_TUNNEL_STATUS, retryStatus);
        sendBroadcast(intent);
        if (sshTunnelRetryRunnable != null) sshHandler.removeCallbacks(sshTunnelRetryRunnable);
        sshTunnelRetryRunnable = this::attemptSshTunnelConnect;
        sshHandler.postDelayed(sshTunnelRetryRunnable, delay);
    }

    /**
     * Watches an already-established tunnel for the session silently dying - a dropped Wi-Fi
     * connection or the relay closing things on its own end produces no exception anywhere,
     * so nothing previously noticed when this happened; the tunnel just quietly stopped
     * working until a person reopened the screen and restarted it by hand. Re-checks every
     * SSH_TUNNEL_HEALTH_CHECK_INTERVAL_MS for as long as the tunnel is meant to be up, and
     * reconnects from scratch (fresh backoff, same candidate order) the moment it notices a
     * drop, rather than waiting for the person to notice first.
     */
    private void scheduleSshTunnelHealthCheck() {
        if (!sshTunnelRetryActive || stopped) return;
        if (sshTunnelHealthCheckRunnable != null) sshHandler.removeCallbacks(sshTunnelHealthCheckRunnable);
        sshTunnelHealthCheckRunnable = () -> {
            if (!sshTunnelRetryActive || stopped) return;
            if (sshTunnelManager.isRunning()) {
                scheduleSshTunnelHealthCheck();
                return;
            }
            AppLogger.log(TAG, "SSH tunnel dropped silently - reconnecting");
            sshTunnelRetryAttempt = 0;
            attemptSshTunnelConnect();
        };
        sshHandler.postDelayed(sshTunnelHealthCheckRunnable, SSH_TUNNEL_HEALTH_CHECK_INTERVAL_MS);
    }

    private void handleStopSshTunnel(String reason) {
        if (!sshTunnelStopInProgress.compareAndSet(false, true)) return;
        stopped = true;
        sshTunnelRetryActive = false;
        sshTunnelStopRequested = true;
        if (sshTunnelRetryRunnable != null) {
            sshHandler.removeCallbacks(sshTunnelRetryRunnable);
            sshTunnelRetryRunnable = null;
        }
        if (sshTunnelHealthCheckRunnable != null) {
            sshHandler.removeCallbacks(sshTunnelHealthCheckRunnable);
            sshTunnelHealthCheckRunnable = null;
        }
        new Thread(() -> {
            try {
                if (sshTunnelManager.isRunning() || sshTunnelAttemptInFlight) {
                    sshTunnelManager.stop();
                }
            } catch (Exception e) {
                AppLogger.log(TAG, "Failed to stop SSH tunnel", e);
            }

            // stopMainServer/stopLocalhostServer are idempotent and only close a
            // listener thread that is actually alive. This keeps the paired Go Online
            // lifecycle safe when one endpoint has already stopped unexpectedly.
            stopMainServer();
            stopLocalhostServer();
            teardownLocalDnsServer();
            if (networkMonitor != null) {
                networkMonitor.stop();
                networkMonitor = null;
            }
            GlobalVars.started = false;
            GlobalVars.ip = "0.0.0.0";
            JSONObject settings = SettingsManager.loadSettings(this);
            try {
                settings.put("server_running", false);
                settings.put("ip", "0.0.0.0");
                SettingsManager.saveSettings(this, settings);
            } catch (Exception e) {
                AppLogger.log(TAG, "Could not persist local server stop state", e);
            }
            persistSshTunnelState(false, "", "");
            broadcastSshTunnelStopped(reason);
            stopSelf();
        }, "SshTunnelStopper").start();
    }

    private void persistSshTunnelState(boolean running, String info, String url) {
        try {
            if (context == null) return;
            JSONObject settings = SettingsManager.loadSettings(context);
            settings.put("ssh_tunnel_running", running);
            settings.put("ssh_tunnel_connecting", false);
            settings.put("ssh_tunnel_status", info == null ? "" : info);
            settings.put("ssh_tunnel_url", url == null ? "" : url);
            SettingsManager.saveSettings(context, settings);
        } catch (Exception e) {
            AppLogger.log(TAG, "Failed to persist SSH tunnel state", e);
        }
    }

    private void persistSshTunnelProgress(String status) {
        try {
            if (context == null) return;
            JSONObject settings = SettingsManager.loadSettings(context);
            settings.put("ssh_tunnel_running", false);
            settings.put("ssh_tunnel_connecting", true);
            settings.put("ssh_tunnel_status", status == null ? "" : status);
            settings.put("ssh_tunnel_url", "");
            SettingsManager.saveSettings(context, settings);
        } catch (Exception e) {
            AppLogger.log(TAG, "Failed to persist SSH tunnel progress", e);
        }
    }

    private void broadcastSshTunnelStopped(String reason) {
        Intent intent = new Intent(ACTION_SSH_TUNNEL_STOPPED);
        intent.setPackage(getPackageName());
        intent.putExtra(EXTRA_SSH_TUNNEL_REASON, reason);
        sendBroadcast(intent);
    }

    private void registerNsdService(int port) {
        if (registerRunnable != null) retryHandler.removeCallbacks(registerRunnable);
        registrationInProgress = false;
        unregisterNsdService();
        registrationInstanceSuffix = String.valueOf(System.currentTimeMillis());
        final int servicePort = port;
        registerRunnable = () -> {
            registrationInProgress = true;
            nsdManager = (NsdManager) getSystemService(NSD_SERVICE);
            if (nsdManager == null) { registrationInProgress = false; return; }
            NsdServiceInfo serviceInfo = new NsdServiceInfo();
            serviceInfo.setServiceName(mServiceName + "_" + registrationInstanceSuffix);
            serviceInfo.setServiceType("_webserver._tcp");
            serviceInfo.setPort(servicePort);
            registrationListener = new NsdRegistrationListener();
            try {
                nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener);
            } catch (Exception e) {
                registrationInProgress = false;
            }
        };
        retryHandler.postDelayed(registerRunnable, 600);
    }

    private void unregisterNsdService() {
        if (nsdManager != null && registrationListener != null) {
            try { nsdManager.unregisterService(registrationListener); } catch (Exception e) {}
        }
        registrationListener = null;
    }

    private void startLocalhostServer(int port) {
        synchronized (serverLock) {
            if (stopped) { localhostStarting.set(false); return; }
            try {
                if (localhostServer != null && localhostServer.isAlive()) {
                    localhostStarting.set(false);
                    return;
                }
                if (localhostServer != null) localhostServer = null;
                // Public HTTP tunnel providers terminate HTTPS at their edge and forward
                // plain HTTP through SSH to this loopback listener. The LAN-facing server
                // may still use HTTPS; this dedicated backend must remain HTTP.
                localhostServer = new Server("127.0.0.1", port, false);
                localhostServer.start();
            } catch (Exception e) {
                if (!stopped) AppLogger.log(TAG, "Localhost server failed", e);
            } finally {
                localhostStarting.set(false);
            }
        }
    }

    private void stopLocalhostServer() {
        synchronized (serverLock) {
            if (localhostServer != null) {
                if (localhostServer.isAlive()) localhostServer.stopServer();
                localhostServer = null;
            }
        }
        localhostStarting.set(false);
    }

    private void startMainServer() {
        if (stopped || currentIp == null || "127.0.0.1".equals(currentIp)) return;
        if (isMainServerRunning()) {
            broadcastIp(currentIp);
            scheduleMainServerHealthCheck();
            return;
        }
        acquireWakeLock();
        new Thread(() -> {
            int attempt = 0;
            while (attempt < MAX_RETRIES && !stopped) {
                try {
                    boolean alreadyRunning = false;
                    synchronized (serverLock) {
                        if (stopped) {
                            releaseWakeLock();
                            return;
                        }
                        if (mainServer != null && mainServer.isAlive()) {
                            alreadyRunning = true;
                        } else {
                            if (mainServer != null) mainServer = null;
                            mainServer = new Server(currentIp, GlobalVars.port, GlobalVars.httpsEnabled);
                            mainServer.start();
                        }
                    }
                    if (alreadyRunning) {
                        broadcastIp(currentIp);
                        scheduleMainServerHealthCheck();
                        return;
                    }
                    broadcastIp(currentIp);
                    retryHandler.post(() -> registerNsdService(GlobalVars.port));
                    scheduleMainServerHealthCheck();
                    return;
                } catch (java.security.KeyStoreException | java.security.NoSuchAlgorithmException | java.security.cert.CertificateException | java.security.UnrecoverableKeyException e) {
                    retryHandler.post(() -> Toast.makeText(context, "SSL certificate error – check keystore.", Toast.LENGTH_LONG).show());
                    sendBindFailure(); stopSelf(); releaseWakeLock(); return;
                } catch (IOException e) {
                    if (stopped) { releaseWakeLock(); return; }
                    synchronized (serverLock) {
                        if (mainServer != null) {
                            if (mainServer.isAlive()) mainServer.stopServer();
                            mainServer = null;
                        }
                    }
                    try { Thread.sleep(500); } catch (InterruptedException ie) { releaseWakeLock(); return; }
                    attempt++;
                } catch (Exception e) {
                    AppLogger.log(TAG, "Unexpected error starting main server", e);
                    break;
                }
            }
            if (!stopped) {
                retryHandler.post(() -> {
                    Toast.makeText(context, "Port " + GlobalVars.port + " is busy – please wait and try again.", Toast.LENGTH_LONG).show();
                    sendBindFailure(); stopSelf();
                });
                releaseWakeLock();
            }
        }).start();
    }

    /**
     * Watches the main server thread for having silently ended on its own - the broken-socket
     * case Server.java now recognizes and exits from, rather than spinning on forever, plus
     * any other way the thread could die without stopMainServer() having been called.
     * onNetworkAvailable() already catches this reactively, but only if a network change
     * happens to fire again afterward; without one, a dead server would otherwise just stay
     * dead. Re-checks every MAIN_SERVER_HEALTH_CHECK_INTERVAL_MS for as long as the service
     * itself is running - implicitly cancelled by onDestroy()'s removeCallbacksAndMessages().
     */
    private void scheduleMainServerHealthCheck() {
        if (stopped) return;
        if (mainServerHealthCheckRunnable != null) retryHandler.removeCallbacks(mainServerHealthCheckRunnable);
        mainServerHealthCheckRunnable = () -> {
            if (stopped) return;
            if (mainServer == null || !mainServer.isAlive()) {
                AppLogger.log(TAG, "Main server found dead on periodic check - restarting");
                restartServer(false);
                return;
            }
            scheduleMainServerHealthCheck();
        };
        retryHandler.postDelayed(mainServerHealthCheckRunnable, MAIN_SERVER_HEALTH_CHECK_INTERVAL_MS);
    }

    private void stopMainServer() {
        synchronized (serverLock) {
            if (mainServer != null) {
                if (mainServer.isAlive()) mainServer.stopServer();
                mainServer = null;
            }
        }
        unregisterNsdService();
        if (registerRunnable != null) retryHandler.removeCallbacks(registerRunnable);
        releaseWakeLock();
    }

    private void sendBindFailure() {
        Intent intent = new Intent(ACTION_BIND_FAILED); intent.setPackage(getPackageName()); sendBroadcast(intent);
    }

    private void broadcastServerStopped() {
        Intent intent = new Intent(ACTION_SERVER_STOPPED); intent.setPackage(getPackageName()); sendBroadcast(intent);
    }

    private void updateIpInSettings(String ip) {
        JSONObject settings = SettingsManager.loadSettings(context);
        try { settings.put("ip", ip); } catch (Exception ignored) {}
        SettingsManager.saveSettings(context, settings);
    }

    private void acquireWakeLock() {
        if (wakeLock == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WebServer::WakeLock");
        }
        if (!wakeLock.isHeld()) {
            wakeLock.acquire();
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (Exception ignored) {}
        }
    }

    private void loadData() {
        JSONObject settings = SettingsManager.loadSettings(context);
        GlobalVars.port = settings.optInt("port", 9999);
        GlobalVars.httpsEnabled = settings.optBoolean("https_enabled", false);
        GlobalVars.hostHtmlEnabled = settings.optBoolean("host_html", false);
        GlobalVars.highSpeedMode = settings.optBoolean("high_speed", false);
        GlobalVars.localDnsEnabled = settings.optBoolean("local_dns_enabled", false);
        GlobalVars.dnsUpstream = settings.optString("dns_upstream", "8.8.8.8");
        String savedIp = settings.optString("ip", "");
        if (currentIp == null && isIpValid(savedIp)) currentIp = savedIp;

        String mode = settings.optString("mode", "normal");
        if ("saf".equals(mode)) {
            String uriStr = settings.optString("root_uri", "");
            if (!uriStr.isEmpty()) {
                Uri uri = Uri.parse(uriStr);
                try {
                    context.getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    GlobalVars.rootUri = uri;
                    GlobalVars.legacyPath = null;
                } catch (SecurityException e) {
                    GlobalVars.rootUri = null;
                }
            } else {
                GlobalVars.rootUri = null;
            }
        } else {
            String path = settings.optString("storage_path", "");
            if (path.isEmpty()) {
                path = Environment.getExternalStorageDirectory().getAbsolutePath();
                if (!path.endsWith("/")) path += "/";
            }
            GlobalVars.legacyPath = path;
            GlobalVars.rootUri = null;
        }
    }

    private boolean isIpValid(String ip) {
        if (ip == null || ip.isEmpty()) return false;
        if (ip.equals("0.0.0.0") || ip.equals("127.0.0.1")) return false;
        if (ip.startsWith("169.254.")) return false;
        return true;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Web Server Service", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Keeps web server running");
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    private static final int PENDING_FLAGS = Build.VERSION.SDK_INT >= 23 ?
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT :
            PendingIntent.FLAG_UPDATE_CURRENT;

    private Notification buildNotification() {
        Intent stopIntent = new Intent(this, NotificationActionReceiver.class);
        stopIntent.setAction(NotificationActionReceiver.ACTION_STOP_SERVER);
        stopIntent.setPackage(getPackageName());
        PendingIntent stopPendingIntent = PendingIntent.getBroadcast(this, 1, stopIntent, PENDING_FLAGS);

        Intent contentIntent = new Intent(this, MainActivity.class);
        contentIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentPendingIntent = PendingIntent.getActivity(this, 0, contentIntent, PENDING_FLAGS);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) builder = new Notification.Builder(this, CHANNEL_ID);
        else builder = new Notification.Builder(this);
        String proto = GlobalVars.httpsEnabled ? "HTTPS" : "HTTP";

        return builder
            .setContentTitle("Web Server " + proto)
            .setContentText("Serving on port " + GlobalVars.port)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(contentPendingIntent)
            .addAction(R.drawable.ic_notification, "Stop Server", stopPendingIntent)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .build();
    }
}