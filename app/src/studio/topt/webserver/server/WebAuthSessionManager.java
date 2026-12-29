package studio.topt.webserver.server;

import java.security.SecureRandom;
import java.util.concurrent.ConcurrentHashMap;

public final class WebAuthSessionManager {
  public static final String COOKIE_NAME = "WS_AUTH";
  public static final long SESSION_TTL_MILLIS = 60L * 60L * 1000L;
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final ConcurrentHashMap<String, SessionRecord> SESSIONS =
      new ConcurrentHashMap<>();

  private WebAuthSessionManager() {}

  public static String createSession() {
    return createSession("unknown");
  }

  public static String createSession(String clientAddress) {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    StringBuilder token = new StringBuilder(64);
    for (byte value : bytes)
      token.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
    java.util.Arrays.fill(bytes, (byte) 0);
    long now = android.os.SystemClock.elapsedRealtime();
    purgeExpired(now);
    SESSIONS.put(
        token.toString(),
        new SessionRecord(now + SESSION_TTL_MILLIS, normalizeClient(clientAddress)));
    return token.toString();
  }

  public static boolean isValid(String token) {
    return isValid(token, "unknown");
  }

  public static boolean isValid(String token, String clientAddress) {
    if (token == null || token.length() != 64) return false;
    SessionRecord record = SESSIONS.get(token);
    if (record == null) return false;
    if (record.expiresAtElapsed <= android.os.SystemClock.elapsedRealtime()) {
      SESSIONS.remove(token, record);
      return false;
    }
    return constantTimeEquals(record.clientAddress, normalizeClient(clientAddress));
  }

  public static long remainingMillis(String token) {
    SessionRecord record = SESSIONS.get(token);
    if (record == null || !isValid(token, record.clientAddress)) return 0L;
    return Math.max(0L, record.expiresAtElapsed - android.os.SystemClock.elapsedRealtime());
  }

  public static void revoke(String token, String clientAddress) {
    if (token == null) return;
    SessionRecord record = SESSIONS.get(token);
    if (record == null) return;
    if (!constantTimeEquals(record.clientAddress, normalizeClient(clientAddress))) return;
    SESSIONS.remove(token, record);
  }

  public static void revokeAll() {
    SESSIONS.clear();
  }

  private static void purgeExpired(long now) {
    for (java.util.Map.Entry<String, SessionRecord> entry : SESSIONS.entrySet()) {
      SessionRecord record = entry.getValue();
      if (record == null || record.expiresAtElapsed <= now) {
        SESSIONS.remove(entry.getKey(), record);
      }
    }
  }

  private static String normalizeClient(String value) {
    return value == null || value.trim().isEmpty() ? "unknown" : value.trim();
  }

  private static boolean constantTimeEquals(String a, String b) {
    byte[] aa = a.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    byte[] bb = b.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    try {
      return java.security.MessageDigest.isEqual(aa, bb);
    } finally {
      java.util.Arrays.fill(aa, (byte) 0);
      java.util.Arrays.fill(bb, (byte) 0);
    }
  }

  private static final class SessionRecord {
    final long expiresAtElapsed;
    final String clientAddress;

    SessionRecord(long expiresAtElapsed, String clientAddress) {
      this.expiresAtElapsed = expiresAtElapsed;
      this.clientAddress = clientAddress;
    }
  }
}
