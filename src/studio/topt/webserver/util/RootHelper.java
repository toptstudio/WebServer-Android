package studio.topt.webserver.util;

import java.io.Closeable;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class RootHelper {
    private static final String TAG = "WebServer";
    private static final ExecutorService iptablesExecutor = Executors.newSingleThreadExecutor();

    public static boolean isDeviceRooted() {
        return RootChecker.isDeviceRooted();
    }

    // NOTE: the old root+iptables TCP 80/443 -> app-port REDIRECT ("root mode" clean-URL
    // forwarding) has been removed. It only ever helped rooted devices, it's the one thing
    // in this class whose entire job was to shape the *shared* URL, and it's superseded by
    // SshTunnelManager, which gets a clean public URL without needing root at all. DNS
    // forwarding below is a distinct feature (local custom-domain resolution) and is kept.

    // Same REDIRECT trick the old TCP forwarding used, but for UDP/53 -> LocalDnsServer's
    // unprivileged internal port. DNS-over-TCP isn't handled by LocalDnsServer (plain
    // A-record answers always fit in a single UDP packet), so only the UDP rule is
    // added - redirecting TCP/53 as well would just point it at a port nothing is
    // listening on.
    public static Future<Boolean> setupDnsPortForwarding(int targetPort) {
        return iptablesExecutor.submit(() -> {
            if (!isDeviceRooted()) return false;
            try {
                execSuWithTimeout("iptables -t nat -D PREROUTING -p udp --dport 53 -j REDIRECT --to-port " + targetPort + " 2>/dev/null", 5);
                int result = execSuWithTimeout("iptables -t nat -A PREROUTING -p udp --dport 53 -j REDIRECT --to-port " + targetPort, 5);
                if (result == 0) {
                    return true;
                } else {
                    AppLogger.log(TAG, "DNS port forwarding command failed");
                    return false;
                }
            } catch (Exception e) {
                AppLogger.log(TAG, "Failed to set up DNS port forwarding", e);
                return false;
            }
        });
    }

    public static void removeDnsPortForwarding(int targetPort) {
        iptablesExecutor.submit(() -> {
            try {
                execSuWithTimeout("iptables -t nat -D PREROUTING -p udp --dport 53 -j REDIRECT --to-port " + targetPort + " 2>/dev/null", 5);
            } catch (Exception e) {
                AppLogger.log(TAG, "Failed to remove DNS port forwarding", e);
            }
        });
    }

    private static int execSuWithTimeout(String command, int timeoutSeconds) throws Exception {
        Process process = new ProcessBuilder("su", "-c", command).start();
        final boolean[] finished = {false};
        Thread watcher = new Thread(() -> {
            try { process.waitFor(); } catch (InterruptedException ignored) {}
            finished[0] = true;
        });
        watcher.start();
        try {
            watcher.join(timeoutSeconds * 1000L);
            if (!finished[0]) {
                throw new Exception("Root command timed out: " + command);
            }
            return process.exitValue();
        } finally {
            if (!finished[0]) {
                // Timed out (or watcher.join was interrupted): make sure the process
                // and its pipes are torn down so we don't leak file descriptors.
                process.destroyForcibly();
                watcher.interrupt();
                closeQuietly(process.getInputStream());
                closeQuietly(process.getErrorStream());
                closeQuietly(process.getOutputStream());
            }
        }
    }

    private static void closeQuietly(Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (IOException ignored) {
            // Best-effort cleanup only.
        }
    }
}