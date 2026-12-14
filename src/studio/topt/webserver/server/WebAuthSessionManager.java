package studio.topt.webserver.server;

import java.security.SecureRandom;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Short-lived browser sessions for WebServer Secure Mode.
 * The token is an authentication credential only; it is never used as an
 * upload identity, storage folder name, or content fingerprint.
 */
public final class WebAuthSessionManager {
    public static final String COOKIE_NAME = "WS_AUTH";
    public static final long SESSION_TTL_MILLIS = 60L * 60L * 1000L;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ConcurrentHashMap<String, Long> SESSIONS = new ConcurrentHashMap<>();

    private WebAuthSessionManager() {}

    public static String createSession() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        StringBuilder token = new StringBuilder(64);
        for (byte value : bytes) token.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        long now = System.currentTimeMillis();
        purgeExpired(now);
        SESSIONS.put(token.toString(), now + SESSION_TTL_MILLIS);
        return token.toString();
    }

    public static boolean isValid(String token) {
        if (token == null || token.length() != 64) return false;
        Long expires = SESSIONS.get(token);
        if (expires == null) return false;
        if (expires <= System.currentTimeMillis()) {
            SESSIONS.remove(token, expires);
            return false;
        }
        return true;
    }

    public static long remainingMillis(String token) {
        if (!isValid(token)) return 0L;
        Long expires = SESSIONS.get(token);
        return expires == null ? 0L : Math.max(0L, expires - System.currentTimeMillis());
    }

    public static void revoke(String token) {
        if (token != null) SESSIONS.remove(token);
    }

    public static void revokeAll() {
        SESSIONS.clear();
    }

    private static void purgeExpired(long now) {
        for (java.util.Map.Entry<String, Long> entry : SESSIONS.entrySet()) {
            if (entry.getValue() == null || entry.getValue() <= now) {
                SESSIONS.remove(entry.getKey(), entry.getValue());
            }
        }
    }
}
