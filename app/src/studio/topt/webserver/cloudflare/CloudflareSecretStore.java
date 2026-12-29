package studio.topt.webserver.cloudflare;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.KeyPairGeneratorSpec;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import android.util.Base64;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Calendar;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.security.auth.x500.X500Principal;

public final class CloudflareSecretStore {
    private static final String LEGACY_PREFS = "cloudflare_secure_credentials";
    private static final String LEGACY_ALIAS = "webserver_android_cloudflare_rsa_v1";
    private static final String OAEP_SHA256_ALIAS = "webserver_android_cloudflare_rsa_oaep_sha256_v2";
    private static final String OAEP_SHA1_ALIAS = "webserver_android_cloudflare_rsa_oaep_sha1_v2";
    private static final String LEGACY_FILE_NAME = "cloudflare_credentials.json";
    private static final int LEGACY_SCHEMA_VERSION = 1;
    private static final int SCHEMA_VERSION = 2;
    private static final String LEGACY_CIPHER_NAME = "AES-128-CBC+HMAC-SHA256/RSA-2048";
    private static final String OAEP_SHA256_CIPHER_NAME = "AES-256-CTR+HMAC-SHA256/RSA-2048-OAEP-SHA256";
    private static final String OAEP_SHA1_CIPHER_NAME = "AES-256-CTR+HMAC-SHA256/RSA-2048-OAEP-SHA1";
    private static final String LEGACY_WRAPPED_KEY = "wrapped_key";
    private static final String LEGACY_IV = "iv";
    private static final String LEGACY_DATA = "data";
    private static final String LEGACY_MAC = "mac";
    private static final int AES_KEY_BYTES = 32;
    private static final int HMAC_KEY_BYTES = 32;
    private static final int KEY_MATERIAL_BYTES = AES_KEY_BYTES + HMAC_KEY_BYTES;
    private static final int IV_BYTES = 16;

    public static final class Credentials {
        public final String apiToken;
        public final String connectorSecret;

        public Credentials(String apiToken, String connectorSecret) {
            this.apiToken = apiToken;
            this.connectorSecret = connectorSecret;
        }
    }

    private CloudflareSecretStore() {}

    public static synchronized void save(Context context, Credentials credentials) throws Exception {
        Context app = appContext(context);
        validate(credentials);

        boolean useSha256Oaep = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M;
        String keyAlias = useSha256Oaep ? OAEP_SHA256_ALIAS : OAEP_SHA1_ALIAS;
        String rsaTransformation = rsaOaepTransformation(useSha256Oaep);
        String cipherName = useSha256Oaep ? OAEP_SHA256_CIPHER_NAME : OAEP_SHA1_CIPHER_NAME;
        ensureOaepKeyPair(app, keyAlias, useSha256Oaep);

        byte[] keyMaterial = new byte[KEY_MATERIAL_BYTES];
        byte[] iv = new byte[IV_BYTES];
        byte[] clearBytes = null;
        try {
            SecureRandom random = new SecureRandom();
            random.nextBytes(keyMaterial);
            random.nextBytes(iv);

            JSONObject payload = new JSONObject();
            payload.put("api_token", credentials.apiToken.trim());
            payload.put("connector_secret", credentials.connectorSecret);
            clearBytes = payload.toString().getBytes(StandardCharsets.UTF_8);

            Cipher aes = Cipher.getInstance("AES/CTR/NoPadding");
            aes.init(
                    Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(slice(keyMaterial, 0, AES_KEY_BYTES), "AES"),
                    new IvParameterSpec(iv)
            );
            byte[] encrypted = aes.doFinal(clearBytes);
            byte[] mac = hmac(
                    slice(keyMaterial, AES_KEY_BYTES, HMAC_KEY_BYTES),
                    concat(iv, encrypted)
            );

            KeyStore store = loadKeyStore();
            java.security.PublicKey publicKey = store.getCertificate(keyAlias).getPublicKey();
            Cipher rsa = Cipher.getInstance(rsaTransformation);
            rsa.init(Cipher.ENCRYPT_MODE, publicKey);
            byte[] wrapped = rsa.doFinal(keyMaterial);

            JSONObject envelope = new JSONObject();
            envelope.put("schema_version", SCHEMA_VERSION);
            envelope.put("cipher", cipherName);
            envelope.put("key_alias", keyAlias);
            envelope.put("wrapped_key", encode(wrapped));
            envelope.put("iv", encode(iv));
            envelope.put("ciphertext", encode(encrypted));
            envelope.put("hmac_sha256", encode(mac));

            CloudflareConfigStore.writeCredentials(app, envelope);
            deleteLegacyCredentialsFile(app);
            clearLegacyPreferences(app);
            deleteKeyIfPresent(loadKeyStore(), LEGACY_ALIAS);
        } finally {
            java.util.Arrays.fill(keyMaterial, (byte) 0);
            java.util.Arrays.fill(iv, (byte) 0);
            if (clearBytes != null) {
                java.util.Arrays.fill(clearBytes, (byte) 0);
            }
        }
    }

    public static synchronized Credentials load(Context context) throws Exception {
        Context app = appContext(context);
        JSONObject envelope = CloudflareConfigStore.readCredentials(app);
        if (envelope != null) {
            int version = envelope.optInt("schema_version", -1);
            Credentials credentials = decryptEnvelope(envelope);
            if (version == LEGACY_SCHEMA_VERSION) {
                // Re-encrypt schema-v1 credentials with the current authenticated format.
                save(app, credentials);
            }
            deleteLegacyCredentialsFile(app);
            clearLegacyPreferences(app);
            return credentials;
        }

        File legacyFile = new File(app.getFilesDir(), LEGACY_FILE_NAME);
        if (legacyFile.isFile()) {
            JSONObject legacyEnvelope = readLegacyCredentialFile(legacyFile);
            Credentials migrated = decryptEnvelope(legacyEnvelope);
            save(app, migrated);
            deleteLegacyCredentialsFile(app);
            return migrated;
        }

        SharedPreferences legacy = app.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE);
        String wrappedText = legacy.getString(LEGACY_WRAPPED_KEY, null);
        if (wrappedText == null) {
            return null;
        }

        Credentials migrated = decryptLegacyV1(
                decode(wrappedText),
                decode(required(legacy.getString(LEGACY_IV, null))),
                decode(required(legacy.getString(LEGACY_DATA, null))),
                decode(required(legacy.getString(LEGACY_MAC, null))),
                true
        );
        save(app, migrated);
        return migrated;
    }

    public static synchronized void clear(Context context) throws Exception {
        Context app = appContext(context);
        if (!CloudflareConfigStore.removeCredentials(app)) {
            throw new IOException("Android could not remove Cloudflare credentials from cloudflare_settings.json");
        }
        deleteLegacyCredentialsFile(app);
        boolean cleared = app.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
                .edit().clear().commit();
        if (!cleared) {
            throw new IOException("Android could not remove legacy Cloudflare credentials");
        }

        KeyStore store = loadKeyStore();
        deleteKeyIfPresent(store, LEGACY_ALIAS);
        deleteKeyIfPresent(store, OAEP_SHA256_ALIAS);
        deleteKeyIfPresent(store, OAEP_SHA1_ALIAS);
    }

    public static synchronized boolean hasCredentials(Context context) {
        Context app = appContext(context);
        return CloudflareConfigStore.hasCredentials(app) || hasLegacyStorage(app);
    }

    public static synchronized boolean hasLegacyStorage(Context context) {
        Context app = appContext(context);
        return new File(app.getFilesDir(), LEGACY_FILE_NAME).isFile()
                || app.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
                .contains(LEGACY_WRAPPED_KEY);
    }

    public static synchronized void migrateLegacyStorage(Context context) throws Exception {
        if (hasLegacyStorage(context)) {
            load(context);
        }
    }

    public static String generateConnectorSecret() {
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        return Base64.encodeToString(
                secret,
                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING
        );
    }

    private static Credentials decryptEnvelope(JSONObject envelope) throws Exception {
        int version = envelope.optInt("schema_version", -1);
        if (version == LEGACY_SCHEMA_VERSION) {
            if (!LEGACY_CIPHER_NAME.equals(envelope.optString("cipher", ""))) {
                throw new SecurityException("Legacy Cloudflare credentials use an unsupported cipher format");
            }
            if (!LEGACY_ALIAS.equals(envelope.optString("key_alias", ""))) {
                throw new SecurityException("Legacy Cloudflare credential key alias does not match this app");
            }
            return decryptLegacyV1(
                    decode(required(envelope.optString("wrapped_key", null))),
                    decode(required(envelope.optString("iv", null))),
                    decode(required(envelope.optString("ciphertext", null))),
                    decode(required(envelope.optString("hmac_sha256", null))),
                    false
            );
        }
        if (version != SCHEMA_VERSION) {
            throw new SecurityException("Unsupported Cloudflare credential JSON version: " + version);
        }

        String cipherName = envelope.optString("cipher", "");
        String keyAlias;
        String rsaTransformation;
        if (OAEP_SHA256_CIPHER_NAME.equals(cipherName)) {
            keyAlias = OAEP_SHA256_ALIAS;
            rsaTransformation = rsaOaepTransformation(true);
        } else if (OAEP_SHA1_CIPHER_NAME.equals(cipherName)) {
            keyAlias = OAEP_SHA1_ALIAS;
            rsaTransformation = rsaOaepTransformation(false);
        } else {
            throw new SecurityException("Cloudflare credential JSON uses an unsupported cipher format");
        }
        if (!keyAlias.equals(envelope.optString("key_alias", ""))) {
            throw new SecurityException("Cloudflare credential JSON key alias does not match this app");
        }

        KeyStore store = loadKeyStore();
        java.security.PrivateKey privateKey =
                (java.security.PrivateKey) store.getKey(keyAlias, null);
        if (privateKey == null) {
            throw new IllegalStateException("Cloudflare credential key is unavailable; reconnect the account");
        }

        Cipher rsa = Cipher.getInstance(rsaTransformation);
        rsa.init(Cipher.DECRYPT_MODE, privateKey);
        byte[] keyMaterial = rsa.doFinal(
                decode(required(envelope.optString("wrapped_key", null)))
        );
        byte[] clearBytes = null;
        try {
            byte[] iv = decode(required(envelope.optString("iv", null)));
            byte[] encrypted = decode(required(envelope.optString("ciphertext", null)));
            byte[] expectedMac = decode(required(envelope.optString("hmac_sha256", null)));
            if (keyMaterial.length != KEY_MATERIAL_BYTES || iv.length != IV_BYTES) {
                throw new SecurityException("Stored Cloudflare credentials have invalid encryption metadata");
            }

            // Authenticate the complete ciphertext before decrypting it.
            byte[] actualMac = hmac(
                    slice(keyMaterial, AES_KEY_BYTES, HMAC_KEY_BYTES),
                    concat(iv, encrypted)
            );
            if (!MessageDigest.isEqual(expectedMac, actualMac)) {
                throw new SecurityException("Stored Cloudflare credentials failed integrity verification");
            }

            Cipher aes = Cipher.getInstance("AES/CTR/NoPadding");
            aes.init(
                    Cipher.DECRYPT_MODE,
                    new SecretKeySpec(slice(keyMaterial, 0, AES_KEY_BYTES), "AES"),
                    new IvParameterSpec(iv)
            );
            clearBytes = aes.doFinal(encrypted);
            JSONObject payload = new JSONObject(new String(clearBytes, StandardCharsets.UTF_8));
            Credentials credentials = new Credentials(
                    payload.optString("api_token", ""),
                    payload.optString("connector_secret", "")
            );
            validate(credentials);
            return credentials;
        } finally {
            java.util.Arrays.fill(keyMaterial, (byte) 0);
            if (clearBytes != null) {
                java.util.Arrays.fill(clearBytes, (byte) 0);
            }
        }
    }

    private static Credentials decryptLegacyV1(
            byte[] wrapped,
            byte[] iv,
            byte[] encrypted,
            byte[] expectedMac,
            boolean legacyPlaintext
    ) throws Exception {
        KeyStore store = loadKeyStore();
        java.security.PrivateKey privateKey =
                (java.security.PrivateKey) store.getKey(LEGACY_ALIAS, null);
        if (privateKey == null) {
            throw new IllegalStateException("Legacy Cloudflare credential key is unavailable; reconnect the account");
        }

        byte[] aesMaterial;
        try {
            Cipher rsaOaep = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
            rsaOaep.init(Cipher.DECRYPT_MODE, privateKey);
            aesMaterial = rsaOaep.doFinal(wrapped);
        } catch (GeneralSecurityException oaepFailure) {
            // Only schema-v1 credentials reach this read-only compatibility fallback.
            aesMaterial = unwrapLegacyPkcs1(wrapped, privateKey);
        }
        byte[] clearBytes = null;
        try {
            if (aesMaterial.length != 32 || iv.length != 16) {
                throw new SecurityException("Legacy Cloudflare credentials have invalid encryption metadata");
            }

            // Authenticate the legacy ciphertext before any CBC decryption.
            byte[] actualMac = hmac(slice(aesMaterial, 16, 16), concat(iv, encrypted));
            if (!MessageDigest.isEqual(expectedMac, actualMac)) {
                throw new SecurityException("Legacy Cloudflare credentials failed integrity verification");
            }

            clearBytes = decryptLegacyAesCbc(aesMaterial, iv, encrypted);
            String clear = new String(clearBytes, StandardCharsets.UTF_8);
            if (legacyPlaintext) {
                int separator = clear.indexOf('\n');
                if (separator <= 0 || separator == clear.length() - 1) {
                    throw new SecurityException("Legacy Cloudflare credentials are invalid");
                }
                return new Credentials(clear.substring(0, separator), clear.substring(separator + 1));
            }

            JSONObject payload = new JSONObject(clear);
            Credentials credentials = new Credentials(
                    payload.optString("api_token", ""),
                    payload.optString("connector_secret", "")
            );
            validate(credentials);
            return credentials;
        } finally {
            java.util.Arrays.fill(aesMaterial, (byte) 0);
            if (clearBytes != null) {
                java.util.Arrays.fill(clearBytes, (byte) 0);
            }
        }
    }

    // Read-only schema-v1 compatibility. New credentials are always written with schema-v2 encryption.
    private static byte[] unwrapLegacyPkcs1(
            byte[] wrapped,
            java.security.PrivateKey privateKey
    ) throws GeneralSecurityException {
        // codeql[java/rsa-without-oaep]
        Cipher legacyRsa = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        legacyRsa.init(Cipher.DECRYPT_MODE, privateKey);
        return legacyRsa.doFinal(wrapped);
    }

    // Schema-v1 ciphertext is authenticated with HMAC before this CBC-only legacy reader is called.
    private static byte[] decryptLegacyAesCbc(
            byte[] aesMaterial,
            byte[] iv,
            byte[] encrypted
    ) throws GeneralSecurityException {
        // codeql[java/weak-cryptographic-algorithm]
        Cipher aes = Cipher.getInstance("AES/CBC/PKCS5Padding");
        aes.init(
                Cipher.DECRYPT_MODE,
                new SecretKeySpec(slice(aesMaterial, 0, 16), "AES"),
                new IvParameterSpec(iv)
        );
        return aes.doFinal(encrypted);
    }

    private static void validate(Credentials credentials) {
        if (credentials == null || credentials.apiToken == null
                || credentials.apiToken.trim().isEmpty()) {
            throw new IllegalArgumentException("Cloudflare API token is required");
        }
        if (credentials.connectorSecret == null || credentials.connectorSecret.length() < 24) {
            throw new IllegalArgumentException("Connector secret is too short");
        }
    }

    private static JSONObject readLegacyCredentialFile(File file) throws Exception {
        try (FileInputStream input = new FileInputStream(file)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            try {
                return new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
            } catch (JSONException e) {
                throw new SecurityException("Legacy Cloudflare credential JSON is damaged", e);
            }
        }
    }

    private static void deleteLegacyCredentialsFile(Context context) throws IOException {
        File legacy = new File(context.getFilesDir(), LEGACY_FILE_NAME);
        if (legacy.exists()) {
            new AtomicFile(legacy).delete();
            if (legacy.exists()) {
                throw new IOException("Unified Cloudflare settings were saved, but legacy credentials could not be removed");
            }
        }
    }

    private static Context appContext(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context is required");
        }
        Context app = context.getApplicationContext();
        return app == null ? context : app;
    }

    private static void clearLegacyPreferences(Context context) throws IOException {
        boolean cleared = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
                .edit().clear().commit();
        if (!cleared) {
            throw new IOException("Encrypted JSON was saved, but legacy credentials could not be cleared");
        }
    }

    private static void ensureOaepKeyPair(
            Context context,
            String alias,
            boolean useSha256
    ) throws Exception {
        KeyStore store = loadKeyStore();
        if (store.containsAlias(alias)) {
            return;
        }

        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA", "AndroidKeyStore");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_DECRYPT
            )
                    .setDigests(useSha256
                            ? new String[]{KeyProperties.DIGEST_SHA256}
                            : new String[]{KeyProperties.DIGEST_SHA1})
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                    .setKeySize(2048)
                    .build();
            generator.initialize(spec);
        } else {
            Calendar start = Calendar.getInstance();
            Calendar end = Calendar.getInstance();
            end.add(Calendar.YEAR, 25);
            KeyPairGeneratorSpec spec = new KeyPairGeneratorSpec.Builder(context)
                    .setAlias(alias)
                    .setSubject(new X500Principal("CN=WebServer Android Cloudflare Credentials OAEP"))
                    .setSerialNumber(BigInteger.ONE)
                    .setStartDate(start.getTime())
                    .setEndDate(end.getTime())
                    .setKeySize(2048)
                    .build();
            generator.initialize(spec);
        }
        generator.generateKeyPair();
    }

    private static String rsaOaepTransformation(boolean useSha256) {
        return useSha256
                ? "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"
                : "RSA/ECB/OAEPWithSHA-1AndMGF1Padding";
    }

    private static void deleteKeyIfPresent(KeyStore store, String alias) throws Exception {
        if (store.containsAlias(alias)) {
            store.deleteEntry(alias);
        }
    }

    private static KeyStore loadKeyStore() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        return store;
    }

    private static byte[] hmac(byte[] key, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] output = new byte[first.length + second.length];
        System.arraycopy(first, 0, output, 0, first.length);
        System.arraycopy(second, 0, output, first.length, second.length);
        return output;
    }

    private static byte[] slice(byte[] input, int offset, int length) {
        byte[] output = new byte[length];
        System.arraycopy(input, offset, output, 0, length);
        return output;
    }

    private static String encode(byte[] data) {
        return Base64.encodeToString(data, Base64.NO_WRAP);
    }

    private static byte[] decode(String data) {
        return Base64.decode(data, Base64.NO_WRAP);
    }

    private static String required(String value) {
        if (value == null || value.isEmpty()) {
            throw new SecurityException("Saved Cloudflare credential JSON is incomplete");
        }
        return value;
    }
}
