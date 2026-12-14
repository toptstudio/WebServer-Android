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
                                        
        }
    }
}