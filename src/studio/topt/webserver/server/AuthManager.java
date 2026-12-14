package studio.topt.webserver.server;

import android.util.Base64;
import org.json.JSONObject;

public class AuthManager {
    private static volatile String[] credentials = new String[]{"", ""};

    public static void loadFromJson(JSONObject json) {
        String user = json.optString("username", "");
        String pass = json.optString("password", "");
        credentials = new String[]{user, pass};                                                           
    }

    public static void saveToJson(JSONObject json) {
        try {
            json.put("username", credentials[0]);
            json.put("password", credentials[1]);
        } catch (Exception ignored) {}
    }

    public static boolean isAuthRequired() {
        return !credentials[0].isEmpty() && !credentials[1].isEmpty();
    }

    public static void saveCredentials(String user, String pass) {
        credentials = new String[]{user != null ? user : "", pass != null ? pass : ""};
                                                                                    
        WebAuthSessionManager.revokeAll();
    }

    public static boolean authenticate(String user, String pass) {
        final String[] creds = credentials;
        if (creds[0].isEmpty() || creds[1].isEmpty()) return false;
        return constantTimeEquals(creds[0], user != null ? user : "")
                && constantTimeEquals(creds[1], pass != null ? pass : "");
    }

    public static String getUsername() { return credentials[0]; }
    public static String getPassword() { return credentials[1]; }

    public static boolean checkAuthorization(String authHeader) {
                                                                               
        final String[] creds = credentials;
        if (creds[0].isEmpty() || creds[1].isEmpty()) return true;

        if (authHeader == null || !authHeader.toLowerCase().startsWith("basic ")) return false;
        String base64 = authHeader.substring(6).trim();
        String decoded;
        try {
                                                                                       
            decoded = new String(Base64.decode(base64, Base64.NO_WRAP), "UTF-8");
        } catch (Exception e) { return false; }
        int colon = decoded.indexOf(':');
        String reqUser = colon >= 0 ? decoded.substring(0, colon) : decoded;
        String reqPass = colon >= 0 ? decoded.substring(colon + 1) : "";
                                                                                         
        return constantTimeEquals(creds[0], reqUser) && constantTimeEquals(creds[1], reqPass);
    }

    private static boolean constantTimeEquals(String a, String b) {
        byte[] aBytes = a.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] bBytes = b.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int result = aBytes.length ^ bBytes.length;
        int maxLen = Math.max(aBytes.length, bBytes.length);
        for (int i = 0; i < maxLen; i++) {
            byte ab = i < aBytes.length ? aBytes[i] : 0;
            byte bb = i < bBytes.length ? bBytes[i] : 0;
            result |= ab ^ bb;
        }
        return result == 0;
    }
}