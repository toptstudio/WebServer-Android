package studio.topt.webserver.server;

import studio.topt.webserver.util.AppLogger;

import com.jcraft.jsch.*;

import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SshTunnelManager {
    private static final String TAG = "SshTunnel";
    // The domain a relay is reached at over SSH and the domain its assigned tunnel URL
    // actually lands on aren't the same thing. serveo.net's URLs do use serveo.net, but
    // localhost.run's use lhr.life, and Pinggy's free tier has used both a.pinggy.link and
    // run.pinggy-free.link across different versions - confirmed against real connection
    // logs, not assumed from the SSH hostname.
    private static final Pattern URL_PATTERN = Pattern.compile(
            "https?://[a-zA-Z0-9](?:[a-zA-Z0-9.-]*[a-zA-Z0-9])?\\.(?:serveo\\.net|localhost\\.run|lhr\\.life|pinggy\\.link|pinggy-free\\.link)(?::[0-9]{1,5})?",
            Pattern.CASE_INSENSITIVE);

    // These relays mention their own account/docs/status pages in the same banner text as
    // the actual assigned tunnel address, and the pattern above can't tell them apart by
    // shape alone - "admin.localhost.run" matches just as cleanly as the real, randomly
    // generated subdomain does. Filtering by the subdomain label catches known cases like
    // that; a real assigned subdomain is essentially never one of these plain words.
    private static final Set<String> NON_TUNNEL_SUBDOMAINS = new HashSet<>(Arrays.asList(
            "admin", "www", "help", "docs", "support", "status", "blog", "api", "app",
            "console", "dashboard", "account", "login", "signup", "pricing", "mail", "my"));

    private static final String KEY_FILE_NAME = "tunnel_identity";
    private static final String PUB_KEY_FILE_NAME = "tunnel_identity.pub";
    private static final int KEY_BITS = 2048;
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int JSON_DISCOVERY_TIMEOUT_MS = 6500;
    private static final int BANNER_DISCOVERY_TIMEOUT_MS = 7000;
    private static final int BANNER_CHANNEL_CONNECT_TIMEOUT_MS = 4500;

    /**
     * Algorithms restricted to those implemented directly by this jar (no Bouncy Castle
     * on the classpath). Ed25519/X25519/ChaCha20-Poly1305 support in the upstream library
     * requires Bouncy Castle or a Java 11+/15+ runtime; neither is guaranteed on API 21+
     * Android, so those are intentionally left out of the advertised list rather than risk
     * a mid-handshake ClassNotFoundException if a server happens to prefer them. Everything
     * kept here is post-2018, satisfies servers that disabled SHA-1 signatures and legacy KEX,
     * and needs nothing beyond the standard JCE.
     */
    private static final String KEX_ALGORITHMS =
            "diffie-hellman-group14-sha256,diffie-hellman-group16-sha512,diffie-hellman-group18-sha512," +
            "diffie-hellman-group-exchange-sha256,ecdh-sha2-nistp256,ecdh-sha2-nistp384,ecdh-sha2-nistp521";
    private static final String HOST_KEY_ALGORITHMS =
            "rsa-sha2-512,rsa-sha2-256,ecdsa-sha2-nistp256,ecdsa-sha2-nistp384,ecdsa-sha2-nistp521,ssh-rsa";
    private static final String PUBKEY_ALGORITHMS = "rsa-sha2-512,rsa-sha2-256,ssh-rsa";
    private static final String CIPHERS =
            "aes128-ctr,aes192-ctr,aes256-ctr,aes128-gcm@openssh.com,aes256-gcm@openssh.com,aes128-cbc,aes256-cbc";
    private static final String MACS = "hmac-sha2-256,hmac-sha2-512,hmac-sha1";

    public interface Listener {
        void onConnected(String info, String publicUrl);
        void onStopped(String reason);
        void onStatus(String status);
    }

    public static final class Config {
        public final String host;
        public final int sshPort;
        public final String user;
        public final int remotePort;
        // True only for relays confirmed to understand a "--output json" remote command,
        // emitting structured status lines instead of free-form banner text (documented for
        // localhost.run specifically: https://localhost.run/docs/cli). Not assumed for
        // providers this hasn't been verified against - an unsupported command there would
        // just be interpreted literally, which is its own failure mode worth avoiding.
        public final boolean supportsJsonStatus;
        public Config(String host, int sshPort, String user, int remotePort, boolean supportsJsonStatus) {
            this.host = host;
            this.sshPort = sshPort;
            this.user = user;
            this.remotePort = remotePort;
            this.supportsJsonStatus = supportsJsonStatus;
        }
    }

    /** Carries an already-user-facing failure reason for a single candidate host. */
    private static final class AttemptFailedException extends Exception {
        AttemptFailedException(String friendlyReason) { super(friendlyReason); }
    }

    private volatile Session session;
    private volatile Channel bannerChannel;
    private volatile boolean stopping = false;
    private volatile String discoveredPublicUrl;
    private Listener listener;

    /**
     * Deliberately not synchronized: stop() below needs to be callable, and take effect,
     * while startWithFallback() is still in progress on another thread - which it can be
     * for several seconds while trying multiple hosts. Sharing a lock with that method
     * would make an in-progress connection attempt un-interruptible, and worse, would risk
     * blocking whichever thread calls this (the main thread does, on a re-tap of Connect)
     * for as long as that attempt takes. session is volatile, so this stays a safe,
     * consistent read without needing one.
     */
    public boolean isRunning() {
        return session != null && session.isConnected();
    }

    private static void generateIdentity(File keyDir) throws JSchException, java.io.IOException {
        if (!keyDir.exists()) keyDir.mkdirs();
        JSch jsch = new JSch();
        KeyPair kp = KeyPair.genKeyPair(jsch, KeyPair.RSA, KEY_BITS);
        File priv = new File(keyDir, KEY_FILE_NAME);
        File pub = new File(keyDir, PUB_KEY_FILE_NAME);
        kp.writePrivateKey(priv.getAbsolutePath());
        kp.writePublicKey(pub.getAbsolutePath(), "webserver-tunnel");
        kp.dispose();
        priv.setReadable(false, false);
        priv.setReadable(true, true);
        priv.setWritable(false, false);
        priv.setWritable(true, true);
    }

    /**
     * Tries each candidate host in order, stopping at the first one that connects. Meant for
     * the built-in quick-start providers: a person who just wants "a tunnel" shouldn't be
     * stuck because the one free relay they happened to be pointed at is having a bad day.
     * Only the final, exhausted-every-candidate failure is reported back through
     * listener.onStopped(); a candidate that fails mid-list is reported via onStatus() so the
     * UI can show progress ("serveo.net didn't respond - trying localhost.run...") without it
     * reading as a terminal failure.
     */
    public synchronized boolean startWithFallback(List<Config> candidates, int localPort, File keyDir, Listener listener) {
        this.listener = listener;
        if (isRunning() && discoveredPublicUrl != null) return true;
        if (candidates == null || candidates.isEmpty()) {
            if (listener != null) listener.onStopped("No public tunnel providers are configured.");
            return false;
        }
        stopping = false;
        StringBuilder failures = new StringBuilder();
        for (int i = 0; i < candidates.size(); i++) {
            if (stopping) return false;
            Config config = candidates.get(i);
            try {
                connectOnce(config, localPort, keyDir);
                return true;
            } catch (AttemptFailedException e) {
                disconnectQuietly(session);
                if (failures.length() > 0) failures.append(" | ");
                failures.append(config.host).append(": ").append(e.getMessage());
                boolean hasNext = i < candidates.size() - 1;
                if (listener != null && hasNext && !stopping) {
                    listener.onStatus(config.host + " did not provide a public link. Trying "
                            + candidates.get(i + 1).host + "...");
                }
            }
        }
        if (!stopping && listener != null) {
            listener.onStopped("A tunnel connection could not produce a public URL. " + failures);
        }
        return false;
    }

    /**
     * A provider is only considered successful after it has both accepted the remote
     * forwarding request and announced the public hostname. Merely completing SSH
     * authentication is not enough: that was the previous bug which left the UI saying
     * "finding your public link" forever and prevented the next provider from being tried.
     */
    private void connectOnce(Config config, int localPort, File keyDir) throws AttemptFailedException {
        Session s = null;
        try {
            JSch jsch = new JSch();
            jsch.setKnownHosts("/dev/null");

            try {
                if (keyDir != null) {
                    File priv = new File(keyDir, KEY_FILE_NAME);
                    if (!priv.exists()) generateIdentity(keyDir);
                    if (priv.exists()) jsch.addIdentity(priv.getAbsolutePath());
                }
            } catch (Exception e) {
                AppLogger.log(TAG, "Could not prepare SSH identity; continuing without one", e);
            }

            discoveredPublicUrl = null;
            if (session != null) {
                try { session.disconnect(); } catch (Exception ignored) {}
            }
            s = jsch.getSession(config.user, config.host, config.sshPort);
            s.setConfig("kex", KEX_ALGORITHMS);
            s.setConfig("server_host_key", HOST_KEY_ALGORITHMS);
            s.setConfig("PubkeyAcceptedAlgorithms", PUBKEY_ALGORITHMS);
            s.setConfig("cipher.s2c", CIPHERS);
            s.setConfig("cipher.c2s", CIPHERS);
            s.setConfig("mac.s2c", MACS);
            s.setConfig("mac.c2s", MACS);
            s.setUserInfo(new ServeoUserInfo(s));
            s.setConfig("StrictHostKeyChecking", "no");
            s.setConfig("BatchMode", "yes");
            s.setConfig("ServerAliveInterval", "30");
            session = s;

            if (listener != null) listener.onStatus("Connecting securely to " + config.host + "...");
            s.connect(CONNECT_TIMEOUT_MS);
            if (stopping) throw new AttemptFailedException("Connection cancelled.");

            int remotePort;
            if (config.remotePort == 0) {
                // JSch's string overload supports remote port 0 and returns the actual
                // allocated port; the int overload silently has no way to report it.
                remotePort = s.setPortForwardingR("0:127.0.0.1:" + localPort);
            } else {
                s.setPortForwardingR(config.remotePort, "127.0.0.1", localPort);
                remotePort = config.remotePort;
            }
            AppLogger.log(TAG, "Remote forwarding accepted by " + config.host
                    + " (remote port " + remotePort + " -> 127.0.0.1:" + localPort + ")");
            if (listener != null) listener.onStatus("SSH connected. Waiting for the public address from " + config.host + "...");

            String publicUrl = discoveredPublicUrl;
            if (publicUrl == null && config.supportsJsonStatus) {
                publicUrl = tryJsonStatusChannel(s, config);
            }
            for (int attempt = 1; publicUrl == null && attempt <= 2 && !stopping && session == s; attempt++) {
                Channel channel = openBannerChannel(s);
                if (channel == null) continue;
                bannerChannel = channel;
                publicUrl = readChannelForUrl(channel, config, s, attempt);
            }
            if (publicUrl == null || publicUrl.trim().isEmpty()) {
                throw new AttemptFailedException("SSH and forwarding succeeded, but the provider did not announce a supported public URL.");
            }
            if (stopping || session != s || !s.isConnected()) {
                throw new AttemptFailedException("Tunnel was disconnected before the public URL was ready.");
            }

            discoveredPublicUrl = publicUrl;
            AppLogger.log(TAG, "Public URL ready from " + config.host + ": " + publicUrl);
            if (listener != null) listener.onConnected("Connected via " + config.host, publicUrl);
        } catch (AttemptFailedException e) {
            disconnectQuietly(s);
            throw e;
        } catch (JSchException e) {
            AppLogger.log(TAG, "SSH connection failed (" + config.host + ")", e);
            disconnectQuietly(s);
            throw new AttemptFailedException(explain(e));
        } catch (Exception e) {
            AppLogger.log(TAG, "Unexpected error (" + config.host + ")", e);
            disconnectQuietly(s);
            throw new AttemptFailedException("Unexpected error: " + e.getMessage());
        }
    }

    /** OpenSSH-style login banner output for providers that print the assigned URL. */
    private Channel openBannerChannel(Session s) {
        try {
            ChannelShell shell = (ChannelShell) s.openChannel("shell");
            shell.setPty(false);
            shell.connect(BANNER_CHANNEL_CONNECT_TIMEOUT_MS);
            AppLogger.log(TAG, "Banner channel opened without a PTY (" + s.getHost() + ")");
            return shell;
        } catch (Exception e) {
            AppLogger.log(TAG, "Could not open banner channel (" + s.getHost() + ")", e);
            return null;
        }
    }

    /** Read structured localhost.run events. Channel output is drained even if the remote
     * command closes immediately after writing its final event. */
    private String tryJsonStatusChannel(Session s, Config config) {
        Channel channel = null;
        try {
            ChannelExec exec = (ChannelExec) s.openChannel("exec");
            exec.setCommand("--output json");
            InputStream in = exec.getInputStream();
            channel = exec;
            bannerChannel = channel;
            exec.connect(BANNER_CHANNEL_CONNECT_TIMEOUT_MS);
            StringBuilder buffer = new StringBuilder();
            byte[] buf = new byte[1024];
            long deadline = System.currentTimeMillis() + JSON_DISCOVERY_TIMEOUT_MS;
            while (!stopping && System.currentTimeMillis() < deadline && session == s) {
                int available = in.available();
                if (available > 0) {
                    int n = in.read(buf, 0, Math.min(buf.length, available));
                    if (n < 0) break;
                    buffer.append(new String(buf, 0, n, "UTF-8"));
                    String found = extractUrlFromJsonEvents(buffer);
                    if (found != null) return found;
                } else if (channel.isClosed()) {
                    break;
                } else {
                    Thread.sleep(120);
                }
            }
            AppLogger.log(TAG, "JSON URL discovery from " + config.host + " ended without a URL. Output: " + buffer);
        } catch (Exception e) {
            AppLogger.log(TAG, "JSON status channel failed (" + config.host + ")", e);
        } finally {
            if (channel != null) {
                try { channel.disconnect(); } catch (Exception ignored) {}
            }
            if (bannerChannel == channel) bannerChannel = null;
        }
        return null;
    }

    private static String extractUrlFromJsonEvents(CharSequence buffer) {
        for (String line : buffer.toString().split("\\n")) {
            line = line.trim();
            if (line.isEmpty() || line.charAt(0) != '{') continue;
            try {
                JSONObject obj = new JSONObject(line);
                if ("tcpip-forward".equals(obj.optString("event", null))) {
                    String address = obj.optString("address", null);
                    if (address != null && !address.isEmpty()) {
                        String candidate = address.matches("(?i)^https?://.*") ? address : "https://" + address;
                        String found = extractTunnelUrl(candidate);
                        if (found != null) return found;
                    }
                }
            } catch (Exception incompleteOrNotJson) {
                // Ignore partial lines until the rest of the JSON event arrives.
            }
        }
        return null;
    }

    /** Reads pending bytes before testing channel closure, so a provider cannot close its
     * banner channel and take the just-written URL with it. Prefer HTTPS when both schemes
     * are announced together; retain HTTP only when no HTTPS address is supplied. */
    private String readChannelForUrl(Channel channel, Config config, Session forSession, int attempt) {
        StringBuilder buffer = new StringBuilder();
        byte[] buf = new byte[1024];
        String firstMatch = null;
        long preferSecureUntil = 0L;
        try {
            InputStream in = channel.getInputStream();
            long deadline = System.currentTimeMillis() + BANNER_DISCOVERY_TIMEOUT_MS;
            while (!stopping && System.currentTimeMillis() < deadline && session == forSession) {
                int available = in.available();
                if (available > 0) {
                    int n = in.read(buf, 0, Math.min(buf.length, available));
                    if (n < 0) break;
                    buffer.append(new String(buf, 0, n, "UTF-8"));
                    String found = extractTunnelUrl(buffer);
                    if (found != null) {
                        if (found.startsWith("https://")) {
                            AppLogger.log(TAG, "Secure public URL found from " + config.host + ": " + found);
                            return found;
                        }
                        if (firstMatch == null) {
                            firstMatch = found;
                            preferSecureUntil = System.currentTimeMillis() + 650L;
                        }
                    }
                } else if (channel.isClosed()) {
                    break;
                } else if (firstMatch != null && System.currentTimeMillis() >= preferSecureUntil) {
                    return firstMatch;
                } else {
                    Thread.sleep(120);
                }
            }
            String finalMatch = extractTunnelUrl(buffer);
            if (finalMatch != null) return finalMatch;
            if (firstMatch != null) return firstMatch;
            AppLogger.log(TAG, "Banner attempt " + attempt + " from " + config.host
                    + " contained no supported URL. Output: " + buffer);
        } catch (Exception e) {
            AppLogger.log(TAG, "Banner URL discovery failed (" + config.host + ")", e);
        } finally {
            try { channel.disconnect(); } catch (Exception ignored) {}
            if (bannerChannel == channel) bannerChannel = null;
        }
        return null;
    }

    private static String extractTunnelUrl(CharSequence text) {
        Matcher m = URL_PATTERN.matcher(text);
        String firstMatch = null;
        while (m.find()) {
            String candidate = m.group();
            String host = candidate.substring(candidate.indexOf("://") + 3);
            int colon = host.indexOf(':');
            if (colon >= 0) host = host.substring(0, colon);
            String[] labels = host.split("\\.");
            String firstLabel = labels.length > 0 ? labels[0] : host;
            if (NON_TUNNEL_SUBDOMAINS.contains(firstLabel.toLowerCase(java.util.Locale.US))) continue;
            if (candidate.toLowerCase(java.util.Locale.US).startsWith("https://")) return candidate;
            if (firstMatch == null) firstMatch = candidate;
        }
        return firstMatch;
    }

    private void disconnectQuietly(Session s) {
        if (bannerChannel != null) {
            try { bannerChannel.disconnect(); } catch (Exception ignored) {}
            bannerChannel = null;
        }
        if (s != null) {
            try { s.disconnect(); } catch (Exception ignored) {}
        }
        if (session == s) session = null;
    }

    /** Turns common JSch failure messages into something a non-technical person can act on. */
    private static String explain(JSchException e) {
        String msg = e.getMessage() == null ? "" : e.getMessage();
        String lower = msg.toLowerCase(java.util.Locale.US);
        if (lower.contains("timeout") || lower.contains("connection refused") || lower.contains("unreachable")) {
            return "Couldn't reach the host on this network (port may be blocked, or the host may be down). " + msg;
        }
        if (lower.contains("auth fail") || lower.contains("userauth")) {
            return "Server rejected the connection (authentication). " + msg;
        }
        if (lower.contains("algorithm negotiation")) {
            return "Couldn't agree on a compatible connection method with this server. " + msg;
        }
        return msg;
    }

    /** Captures the public URL directly from the SSH banner/message, for hosts that announce one. */
    private class ServeoUserInfo implements UserInfo {
        private final Session forSession;
        ServeoUserInfo(Session forSession) { this.forSession = forSession; }
        @Override public String getPassphrase() { return null; }
        @Override public String getPassword() { return ""; }
        @Override public boolean promptPassword(String message) { return true; }
        @Override public boolean promptPassphrase(String message) { return false; }
        @Override public boolean promptYesNo(String message) { return false; }
        @Override public void showMessage(String message) {
            AppLogger.log(TAG, "SSH message: " + message);
            String found = extractTunnelUrl(message);
            if (found != null) {
                discoveredPublicUrl = found;
            }
        }
    }

    public void stop() {
        stopping = true;
        if (bannerChannel != null) {
            try { bannerChannel.disconnect(); } catch (Exception ignored) {}
            bannerChannel = null;
        }
        if (session != null) {
            try { session.disconnect(); } catch (Exception ignored) {}
            session = null;
        }
    }
}
