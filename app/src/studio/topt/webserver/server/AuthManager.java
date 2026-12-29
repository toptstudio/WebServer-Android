package studio.topt.webserver.server;

import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONObject;

public final class AuthManager {
  private static final int PASSWORD_ITERATIONS = 210_000;
  private static final int HASH_BYTES = 32;
  private static final int SALT_BYTES = 16;
  private static final int MIN_PASSWORD_LENGTH = 12;
  private static final int MAX_PASSWORD_LENGTH = 128;
  private static final long ATTEMPT_WINDOW_MS = 5L * 60L * 1000L;
  private static final int MAX_FAILURES = 5;
  private static final long BASE_LOCKOUT_MS = 60L * 1000L;
  private static final long MAX_LOCKOUT_MS = 15L * 60L * 1000L;
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final ConcurrentHashMap<String, AttemptState> ATTEMPTS = new ConcurrentHashMap<>();
  private static volatile CredentialRecord credential = CredentialRecord.disabled();
  private static volatile boolean legacyMigrationRequired;

  private AuthManager() {}

  public static synchronized void loadFromJson(JSONObject json) {
    if (json == null) {
      credential = CredentialRecord.disabled();
      legacyMigrationRequired = false;
      return;
    }
    String user = json.optString("username", "");
    if (json.optBoolean("secure_mode_corrupt", false)) {
      credential = new CredentialRecord(user, "", "", 0, true);
      legacyMigrationRequired = false;
      return;
    }
    String hash = json.optString("password_hash", "");
    String salt = json.optString("password_salt", "");
    int iterations = json.optInt("password_iterations", 0);
    boolean hasHashMetadata =
        json.has("password_hash") || json.has("password_salt") || json.has("password_iterations");
    if (!hash.isEmpty() && !salt.isEmpty() && iterations >= 100_000 && iterations <= 1_000_000) {
      credential = new CredentialRecord(user, hash, salt, iterations, true);
      legacyMigrationRequired = json.has("password");
      return;
    }
    String legacyPassword = json.optString("password", "");
    if (!user.isEmpty() && !legacyPassword.isEmpty() && !hasHashMetadata) {
      credential = createRecord(user, legacyPassword);
      legacyMigrationRequired = true;
      return;
    }
    if (hasHashMetadata) {
      credential = new CredentialRecord(user, hash, salt, iterations, true);
      legacyMigrationRequired = false;
    } else {
      credential = CredentialRecord.disabled();
      legacyMigrationRequired = json.has("password");
    }
  }

  public static boolean consumeLegacyMigrationFlag() {
    boolean value = legacyMigrationRequired;
    legacyMigrationRequired = false;
    return value;
  }

  public static synchronized void saveToJson(JSONObject json) {
    if (json == null) return;
    CredentialRecord current = credential;
    try {
      if (current.enabled) {
        json.put("username", current.username == null ? "" : current.username);
        json.put("password_hash", current.hashEncoded == null ? "" : current.hashEncoded);
        json.put("password_salt", current.saltEncoded == null ? "" : current.saltEncoded);
        json.put("password_iterations", current.iterations);
        if (current.hashEncoded != null
            && !current.hashEncoded.isEmpty()
            && current.saltEncoded != null
            && !current.saltEncoded.isEmpty()
            && current.iterations >= 100_000) {
          json.remove("secure_mode_corrupt");
        } else {
          json.put("secure_mode_corrupt", true);
        }
      } else {
        json.put("username", "");
        json.remove("password_hash");
        json.remove("password_salt");
        json.remove("password_iterations");
        json.remove("secure_mode_corrupt");
      }
      json.remove("password");
    } catch (Exception ignored) {
    }
  }

  public static synchronized void failClosed() {
    credential = new CredentialRecord("", "", "", 0, true);
    legacyMigrationRequired = false;
    ATTEMPTS.clear();
    WebAuthSessionManager.revokeAll();
  }

  public static boolean isAuthRequired() {
    return credential.enabled;
  }

  public static String getUsername() {
    String user = credential.username;
    return user == null ? "" : user;
  }

  public static synchronized void saveCredentials(String user, String pass) {
    validateUsername(user);
    validateNewPassword(pass);
    credential = createRecord(user, pass);
    ATTEMPTS.clear();
    WebAuthSessionManager.revokeAll();
  }

  public static synchronized void updateUsername(String user) {
    validateUsername(user);
    CredentialRecord current = credential;
    if (!current.enabled) throw new IllegalStateException("Secure Mode is not configured");
    credential =
        new CredentialRecord(
            user, current.hashEncoded, current.saltEncoded, current.iterations, true);
    ATTEMPTS.clear();
    WebAuthSessionManager.revokeAll();
  }

  public static synchronized void clearCredentials() {
    credential = CredentialRecord.disabled();
    ATTEMPTS.clear();
    WebAuthSessionManager.revokeAll();
  }

  public static boolean authenticate(String user, String pass) {
    return authenticate(user, pass, "unknown");
  }

  public static boolean authenticate(String user, String pass, String clientKey) {
    return authenticateInternal(user, pass, clientKey, true);
  }

  private static boolean authenticateInternal(
      String user, String pass, String clientKey, boolean countFailure) {
    CredentialRecord current = credential;
    if (!current.enabled || current.hashEncoded == null || current.saltEncoded == null)
      return false;
    String key = normalizeClientKey(clientKey);
    if (getLockoutRemainingSeconds(key) > 0) return false;
    boolean match = false;
    char[] passwordChars = pass == null ? new char[0] : pass.toCharArray();
    byte[] salt = null;
    byte[] expected = null;
    byte[] actual = null;
    try {
      boolean usernameMatches = constantTimeEquals(current.username, user == null ? "" : user);
      salt = Base64.decode(current.saltEncoded, Base64.NO_WRAP);
      expected = Base64.decode(current.hashEncoded, Base64.NO_WRAP);
      if (salt.length == SALT_BYTES
          && expected.length == HASH_BYTES
          && current.iterations >= 100_000
          && current.iterations <= 1_000_000) {
        actual = pbkdf2HmacSha256(passwordChars, salt, current.iterations, HASH_BYTES);
        boolean passwordMatches = MessageDigest.isEqual(expected, actual);
        match = usernameMatches & passwordMatches;
      }
    } catch (Exception ignored) {
      match = false;
    } finally {
      Arrays.fill(passwordChars, '\0');
      if (salt != null) Arrays.fill(salt, (byte) 0);
      if (expected != null) Arrays.fill(expected, (byte) 0);
      if (actual != null) Arrays.fill(actual, (byte) 0);
    }
    if (match) {
      ATTEMPTS.remove(key);
      return true;
    }
    if (countFailure) recordFailure(key);
    return false;
  }

  public static boolean checkAuthorization(String authHeader) {
    return checkAuthorization(authHeader, "unknown");
  }

  public static boolean checkAuthorization(String authHeader, String clientKey) {
    String decoded = "";
    byte[] decodedBytes = null;
    boolean basicAttempt = authHeader != null && authHeader.regionMatches(true, 0, "Basic ", 0, 6);
    try {
      if (basicAttempt) {
        decodedBytes = Base64.decode(authHeader.substring(6).trim(), Base64.NO_WRAP);
        decoded = new String(decodedBytes, StandardCharsets.UTF_8);
      }
    } catch (Exception invalidHeader) {
      // Malformed Basic credentials are still failed authentication attempts.
      decoded = "";
    } finally {
      if (decodedBytes != null) Arrays.fill(decodedBytes, (byte) 0);
    }
    int colon = decoded.indexOf(':');
    String reqUser = colon >= 0 ? decoded.substring(0, colon) : decoded;
    String reqPass = colon >= 0 ? decoded.substring(colon + 1) : "";
    boolean accepted = authenticateInternal(reqUser, reqPass, clientKey, basicAttempt);
    decoded = "";
    reqPass = "";
    return accepted;
  }

  public static long getLockoutRemainingSeconds(String clientKey) {
    AttemptState state = ATTEMPTS.get(normalizeClientKey(clientKey));
    if (state == null) return 0L;
    synchronized (state) {
      long remaining = state.blockedUntilElapsed - android.os.SystemClock.elapsedRealtime();
      return remaining > 0 ? (remaining + 999L) / 1000L : 0L;
    }
  }

  private static void recordFailure(String key) {
    long now = android.os.SystemClock.elapsedRealtime();
    AttemptState state = ATTEMPTS.computeIfAbsent(key, ignored -> new AttemptState());
    synchronized (state) {
      if (state.blockedUntilElapsed > now) return;
      state.blockedUntilElapsed = 0L;
      while (!state.failedAt.isEmpty() && now - state.failedAt.peekFirst() > ATTEMPT_WINDOW_MS) {
        state.failedAt.removeFirst();
      }
      state.failedAt.addLast(now);
      if (state.failedAt.size() >= MAX_FAILURES) {
        int shift = Math.min(state.lockoutLevel, 4);
        long duration = Math.min(MAX_LOCKOUT_MS, BASE_LOCKOUT_MS << shift);
        state.lockoutLevel = Math.min(5, state.lockoutLevel + 1);
        state.blockedUntilElapsed = now + duration;
        state.failedAt.clear();
      }
    }
    if (ATTEMPTS.size() > 256) {
      for (Map.Entry<String, AttemptState> entry : ATTEMPTS.entrySet()) {
        AttemptState candidate = entry.getValue();
        synchronized (candidate) {
          long age =
              candidate.failedAt.isEmpty() ? Long.MAX_VALUE : now - candidate.failedAt.peekLast();
          if (candidate.blockedUntilElapsed <= now && age > ATTEMPT_WINDOW_MS) {
            ATTEMPTS.remove(entry.getKey(), candidate);
          }
        }
        if (ATTEMPTS.size() <= 192) break;
      }
    }
  }

  private static CredentialRecord createRecord(String user, String pass) {
    byte[] salt = new byte[SALT_BYTES];
    RANDOM.nextBytes(salt);
    char[] chars = pass.toCharArray();
    byte[] hash = null;
    try {
      hash = pbkdf2HmacSha256(chars, salt, PASSWORD_ITERATIONS, HASH_BYTES);
      return new CredentialRecord(
          user,
          Base64.encodeToString(hash, Base64.NO_WRAP),
          Base64.encodeToString(salt, Base64.NO_WRAP),
          PASSWORD_ITERATIONS,
          true);
    } catch (Exception e) {
      throw new IllegalStateException("Could not securely hash the Secure Mode password", e);
    } finally {
      Arrays.fill(chars, '\0');
      Arrays.fill(salt, (byte) 0);
      if (hash != null) Arrays.fill(hash, (byte) 0);
    }
  }

  private static byte[] pbkdf2HmacSha256(char[] password, byte[] salt, int iterations, int length)
      throws Exception {
    byte[] passwordBytes = new String(password).getBytes(StandardCharsets.UTF_8);
    byte[] blockInput = Arrays.copyOf(salt, salt.length + 4);
    byte[] derived = new byte[length];
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(passwordBytes, "HmacSHA256"));
    try {
      int blocks = (length + 31) / 32;
      for (int block = 1; block <= blocks; block++) {
        int offset = salt.length;
        blockInput[offset] = (byte) (block >>> 24);
        blockInput[offset + 1] = (byte) (block >>> 16);
        blockInput[offset + 2] = (byte) (block >>> 8);
        blockInput[offset + 3] = (byte) block;
        byte[] u = mac.doFinal(blockInput);
        byte[] next = new byte[u.length];
        byte[] t = u.clone();
        for (int i = 1; i < iterations; i++) {
          mac.update(u);
          mac.doFinal(next, 0);
          for (int j = 0; j < t.length; j++) t[j] ^= next[j];
          byte[] swap = u;
          u = next;
          next = swap;
        }
        int copy = Math.min(t.length, length - ((block - 1) * t.length));
        System.arraycopy(t, 0, derived, (block - 1) * t.length, copy);
        Arrays.fill(u, (byte) 0);
        Arrays.fill(next, (byte) 0);
        Arrays.fill(t, (byte) 0);
      }
      return derived;
    } finally {
      Arrays.fill(passwordBytes, (byte) 0);
      Arrays.fill(blockInput, (byte) 0);
    }
  }

  private static void validateUsername(String user) {
    if (user == null || !user.matches("[A-Za-z0-9._-]{3,64}")) {
      throw new IllegalArgumentException(
          "Username must be 3–64 characters using letters, numbers, dot, underscore or hyphen.");
    }
  }

  private static void validateNewPassword(String pass) {
    if (pass == null
        || pass.length() < MIN_PASSWORD_LENGTH
        || pass.length() > MAX_PASSWORD_LENGTH) {
      throw new IllegalArgumentException("Password must be 12–128 characters.");
    }
  }

  private static String normalizeClientKey(String key) {
    return key == null || key.trim().isEmpty() ? "unknown" : key.trim();
  }

  private static boolean constantTimeEquals(String a, String b) {
    byte[] aBytes = (a == null ? "" : a).getBytes(StandardCharsets.UTF_8);
    byte[] bBytes = (b == null ? "" : b).getBytes(StandardCharsets.UTF_8);
    try {
      return MessageDigest.isEqual(aBytes, bBytes);
    } finally {
      Arrays.fill(aBytes, (byte) 0);
      Arrays.fill(bBytes, (byte) 0);
    }
  }

  private static final class CredentialRecord {
    final String username;
    final String hashEncoded;
    final String saltEncoded;
    final int iterations;
    final boolean enabled;

    CredentialRecord(
        String username, String hashEncoded, String saltEncoded, int iterations, boolean enabled) {
      this.username = username == null ? "" : username;
      this.hashEncoded = hashEncoded;
      this.saltEncoded = saltEncoded;
      this.iterations = iterations;
      this.enabled = enabled;
    }

    static CredentialRecord disabled() {
      return new CredentialRecord("", null, null, 0, false);
    }
  }

  private static final class AttemptState {
    final ArrayDeque<Long> failedAt = new ArrayDeque<>();
    long blockedUntilElapsed;
    int lockoutLevel;
  }
}
