package studio.topt.webserver.server;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;

import studio.topt.webserver.util.AppLogger;

import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class NetworkMonitor {

    public interface Listener {
        void onNetworkAvailable();
        void onNetworkLost();
        void onIpChanged(String newIp);
    }

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ConnectivityManager.NetworkCallback networkCallback;
    private final AtomicBoolean currentNetworkAvailable = new AtomicBoolean(false);
    private final Set<Network> availableNetworks = new HashSet<>();
    private String lastKnownIp = null;
    // Lower values are preferred. Remembering the priority alongside the address
    // prevents interface-enumeration order from bouncing the server between Wi-Fi
    // and cellular addresses while the preferred interface is still available.
    private int lastKnownPriority = Integer.MAX_VALUE;
    private volatile boolean started = false;
    private Runnable pendingNetworkLost;

    private static final long DEBOUNCE_MS = 1000;
    private long lastAvailableTime = 0;
    private long lastIpChangeTime = 0;

    public NetworkMonitor(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void start() {
        if (started) return;
        started = true;

        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            started = false;
            return;
        }

        NetworkRequest request = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build();

        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                synchronized (availableNetworks) {
                    availableNetworks.add(network);
                    currentNetworkAvailable.set(!availableNetworks.isEmpty());
                }
                if (pendingNetworkLost != null) {
                    handler.removeCallbacks(pendingNetworkLost);
                    pendingNetworkLost = null;
                }

                // Record every matching network before debouncing notifications. A
                // fast Wi-Fi/cellular handover must not make the first onAvailable
                // callback hide the second transport from onLost bookkeeping.
                long now = System.currentTimeMillis();
                if (now - lastAvailableTime >= DEBOUNCE_MS) {
                    lastAvailableTime = now;
                    listener.onNetworkAvailable();
                }
                handler.postDelayed(NetworkMonitor.this::checkIpChange, 250);
            }

            @Override
            public void onLost(Network network) {
                final boolean anyRemaining;
                synchronized (availableNetworks) {
                    availableNetworks.remove(network);
                    anyRemaining = !availableNetworks.isEmpty();
                    currentNetworkAvailable.set(anyRemaining);
                }
                if (anyRemaining) {
                    handler.postDelayed(NetworkMonitor.this::checkIpChange, 250);
                    return;
                }

                // Android may report the old network lost just before the new one
                // becomes available. Delay the final loss notification briefly and
                // re-check the set so a normal handover does not stop the server.
                if (pendingNetworkLost != null) handler.removeCallbacks(pendingNetworkLost);
                pendingNetworkLost = () -> {
                    boolean stillDisconnected;
                    synchronized (availableNetworks) {
                        stillDisconnected = availableNetworks.isEmpty();
                        currentNetworkAvailable.set(!stillDisconnected);
                    }
                    if (stillDisconnected && started) listener.onNetworkLost();
                    pendingNetworkLost = null;
                };
                handler.postDelayed(pendingNetworkLost, DEBOUNCE_MS);
            }

            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    synchronized (availableNetworks) {
                        availableNetworks.add(network);
                        currentNetworkAvailable.set(!availableNetworks.isEmpty());
                    }
                }
                handler.post(NetworkMonitor.this::checkIpChange);
            }

            @Override
            public void onLinkPropertiesChanged(Network network, android.net.LinkProperties lp) {
                handler.post(NetworkMonitor.this::checkIpChange);
            }
        };

        try {
            cm.registerNetworkCallback(request, networkCallback);
            handler.post(this::checkIpChange);
        } catch (RuntimeException e) {
            started = false;
            networkCallback = null;
            synchronized (availableNetworks) {
                availableNetworks.clear();
                currentNetworkAvailable.set(false);
            }
            throw e;
        }
    }

    public void stop() {
        started = false;
        synchronized (availableNetworks) {
            availableNetworks.clear();
            currentNetworkAvailable.set(false);
        }
        if (networkCallback != null) {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                cm.unregisterNetworkCallback(networkCallback);
            }
            networkCallback = null;
        }
        handler.removeCallbacksAndMessages(null);
        pendingNetworkLost = null;
    }

    public boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network activeNetwork = cm.getActiveNetwork();
        if (activeNetwork == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void checkIpChange() {
        if (!started) return;

        IpCandidate candidate = determineBestCandidate();
        // onAvailable can arrive before DHCP/link properties settle, and some
        // connections may expose only an address the current scan cannot use.
        // Never tell the service to rebind to loopback in that case; keep the last
        // working listener until a real interface address becomes available.
        if (candidate == null || candidate.ip == null || candidate.ip.isEmpty()
                || "127.0.0.1".equals(candidate.ip)) return;

        if (candidate.ip.equals(lastKnownIp)) {
            // Keep the best priority we've ever observed for this address. Interface
            // enumeration can temporarily classify the same address less accurately.
            lastKnownPriority = Math.min(lastKnownPriority, candidate.priority);
            return;
        }

        // NetworkInterface enumeration is not guaranteed to return interfaces in a
        // stable order. In particular, transient cellular addresses can appear in
        // front of Wi-Fi addresses even while Wi-Fi remains configured. Do not tear
        // down the active HTTP listener for a same/worse-priority candidate while
        // its current address is still assigned to an active interface.
        boolean previousAddressStillAssigned = lastKnownIp != null && isAddressAssigned(lastKnownIp);
        if (previousAddressStillAssigned && candidate.priority >= lastKnownPriority) {
            AppLogger.log("NetworkMonitor", "Ignoring lower-priority IP candidate " + candidate.ip
                    + " while preferred address " + lastKnownIp + " remains assigned");
            return;
        }

        long now = System.currentTimeMillis();
        long elapsed = now - lastIpChangeTime;
        if (elapsed < DEBOUNCE_MS) {
            // Do not lose a real change just because two Android callbacks arrived
            // close together; re-evaluate after the remaining debounce interval.
            handler.postDelayed(this::checkIpChange, DEBOUNCE_MS - elapsed);
            return;
        }

        lastIpChangeTime = now;
        lastKnownIp = candidate.ip;
        lastKnownPriority = candidate.priority;
        listener.onIpChanged(candidate.ip);
    }

    private String determineBestIp() {
        IpCandidate candidate = determineBestCandidate();
        return candidate == null ? null : candidate.ip;
    }

    private IpCandidate determineBestCandidate() {
        try {
            String wifiIp = getWifiClientIp();
            if (wifiIp != null) return new IpCandidate(wifiIp, 0);
            String apIp = findInterfaceIp("ap0", "wlan1", "swlan0");
            if (apIp != null) return new IpCandidate(apIp, 1);
            String cellIp = getCellularIp();
            if (cellIp != null) return new IpCandidate(cellIp, 2);
            String anyIpv4 = getAnyIpv4();
            if (anyIpv4 != null) return new IpCandidate(anyIpv4, 3);
            String anyIpv6 = getFirstIpv6();
            if (anyIpv6 != null) return new IpCandidate(anyIpv6, 4);
        } catch (Exception ignored) {}
        return null;
    }

    private boolean isAddressAssigned(String address) {
        if (address == null || address.isEmpty()) return false;
        String expected = stripAddressZone(address);
        try {
            Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
            if (all == null) return false;
            while (all.hasMoreElements()) {
                NetworkInterface ni = all.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress current = addresses.nextElement();
                    if (!current.isLoopbackAddress()
                            && expected.equals(stripAddressZone(current.getHostAddress()))) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private String stripAddressZone(String address) {
        if (address == null) return "";
        int zone = address.indexOf('%');
        return zone >= 0 ? address.substring(0, zone) : address;
    }

    private static final class IpCandidate {
        final String ip;
        final int priority;
        IpCandidate(String ip, int priority) {
            this.ip = ip;
            this.priority = priority;
        }
    }

    private String getWifiClientIp() {
        try {
            for (Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces(); en.hasMoreElements();) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String name = ni.getName();
                if (name.startsWith("wlan") && !name.contains("p2p") && !name.contains("ap")) {
                    for (InterfaceAddress addr : ni.getInterfaceAddresses()) {
                        InetAddress ia = addr.getAddress();
                        if (ia instanceof java.net.Inet4Address && !ia.isLoopbackAddress()) {
                            String ip = ia.getHostAddress();
                            if (isValidIp(ip)) return ip;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String getCellularIp() {
        try {
            for (Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces(); en.hasMoreElements();) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String name = ni.getName();
                if (name.startsWith("rmnet") || name.startsWith("wwan") || name.startsWith("ccmni")) {
                    for (InterfaceAddress addr : ni.getInterfaceAddresses()) {
                        InetAddress ia = addr.getAddress();
                        if (ia instanceof java.net.Inet4Address && !ia.isLoopbackAddress()) {
                            String ip = ia.getHostAddress();
                            if (isValidIp(ip)) return ip;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String findInterfaceIp(String... names) {
        try {
            for (String name : names) {
                NetworkInterface ni = NetworkInterface.getByName(name);
                if (ni != null && ni.isUp()) {
                    for (InterfaceAddress addr : ni.getInterfaceAddresses()) {
                        InetAddress ia = addr.getAddress();
                        if (ia instanceof java.net.Inet4Address && !ia.isLoopbackAddress()) {
                            String ip = ia.getHostAddress();
                            if (isValidIp(ip)) return ip;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }


    private String getAnyIpv4() {
        try {
            Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
            while (all.hasMoreElements()) {
                NetworkInterface ni = all.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String ip = getFirstIpv4(ni);
                if (ip != null) return ip;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String getFirstIpv4(NetworkInterface ni) {
        try {
            Enumeration<InetAddress> addresses = ni.getInetAddresses();
            while (addresses.hasMoreElements()) {
                InetAddress address = addresses.nextElement();
                if (address instanceof java.net.Inet4Address && !address.isLoopbackAddress()
                        && !address.isLinkLocalAddress() && !address.isMulticastAddress()) {
                    String ip = address.getHostAddress();
                    if (isValidIp(ip)) return ip;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String getFirstIpv6() {
        try {
            Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
            while (all.hasMoreElements()) {
                NetworkInterface ni = all.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (address instanceof java.net.Inet6Address
                            && !address.isLoopbackAddress()
                            && !address.isLinkLocalAddress()
                            && !address.isMulticastAddress()) {
                        String ip = address.getHostAddress();
                        if (ip != null && !ip.isEmpty() && !ip.equals("::1")) return ip;
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private boolean isValidIp(String ip) {
        if (ip == null || ip.isEmpty()) return false;
        if (ip.equals("0.0.0.0") || ip.equals("127.0.0.1")) return false;
        if (ip.startsWith("169.254.")) return false;
        return true;
    }
}