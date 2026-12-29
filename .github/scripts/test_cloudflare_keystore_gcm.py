#!/usr/bin/env python3
"""Regression tests for Android Keystore AES-GCM encryption parameters."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java"
TEXT = SOURCE.read_text(encoding="utf-8")
PROGUARD = (ROOT / "app/proguard-rules.pro").read_text(encoding="utf-8")
BUILD_WORKFLOW = (ROOT / ".github/workflows/android-apk-build.yml").read_text(encoding="utf-8")
SERVER_SERVICE = (ROOT / "app/src/studio/topt/webserver/server/ServerService.java").read_text(encoding="utf-8")
HOSTING_SERVICE = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareHostingService.java").read_text(encoding="utf-8")


def method_body(source: str, signature: str, next_signature: str) -> str:
    start = source.index(signature)
    end = source.index(next_signature, start + len(signature))
    return source[start:end]


class AndroidKeystoreGcmTests(unittest.TestCase):
    def test_cloudflare_hosting_service_is_declared_as_foreground_service(self):
        manifest = (ROOT / "app/AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn('android:name="studio.topt.webserver.cloudflare.CloudflareHostingService"', manifest)
        self.assertIn('android:foregroundServiceType="specialUse"', manifest)
        self.assertIn('android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE', manifest)
        self.assertIn('android.permission.FOREGROUND_SERVICE_SPECIAL_USE', manifest)

    def test_r8_preserves_cloudflare_hosting_service_class_name_and_callbacks(self):
        start = PROGUARD.index("-keep,allowoptimization class studio.topt.webserver.cloudflare.CloudflareHostingService")
        end = PROGUARD.index("\n}", start)
        rule = PROGUARD[start:end]
        self.assertIn("public <init>();", rule)
        self.assertIn("*** on*(...);", rule)

    def test_release_verifier_checks_cloudflare_service_manifest_and_dex(self):
        self.assertIn("studio.topt.webserver.cloudflare.CloudflareHostingService", BUILD_WORKFLOW)
        self.assertIn("DEX_SERVICE_FOUND", BUILD_WORKFLOW)
        self.assertIn("CloudflareHostingService bytecode", BUILD_WORKFLOW)

    def test_cloudflare_loopback_origin_stays_plain_http_when_public_https_is_on(self):
        connector = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java").read_text(encoding="utf-8")
        self.assertIn('new Server("127.0.0.1",port,false)', SERVER_SERVICE)
        self.assertNotIn("localhostHttpsEnabled", SERVER_SERVICE)
        self.assertIn('Socket local=new Socket();local.connect(new InetSocketAddress("127.0.0.1",localPort)', connector)

    def test_cloudflare_hosting_does_not_require_https_or_secure_mode(self):
        activity = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java").read_text(encoding="utf-8")
        self.assertNotIn("Host HTML is OFF. Set a Secure Mode password", activity)
        self.assertNotIn('setStatus("Host HTML is OFF', activity)
        self.assertIn("Secure Mode is disabled while Host HTML is off", activity)
        self.assertIn("your HTML, PHP, and HTTPS preferences will be preserved", activity)
        self.assertNotIn("AuthManager", HOSTING_SERVICE)
        self.assertIn('GlobalVars.httpsEnabled=settings.optBoolean("https_enabled",false)', HOSTING_SERVICE)
        self.assertNotIn('SettingsManager.updateSetting(this,"https_enabled",true)', HOSTING_SERVICE)
        self.assertNotIn("Restarting the local server to enable HTTPS", HOSTING_SERVICE)
        self.assertIn('GlobalVars.httpsEnabled=settings.optBoolean("https_enabled",false)', HOSTING_SERVICE)
        self.assertIn("Reusing the existing Android server", HOSTING_SERVICE)

    def test_hosting_waits_for_a_real_http_status_line_not_only_a_tcp_port(self):
        self.assertIn("HEAD / HTTP/1.1", HOSTING_SERVICE)
        self.assertIn("readHttpStatusLine(test.getInputStream())", HOSTING_SERVICE)
        self.assertIn('statusLine.matches("HTTP/1', HOSTING_SERVICE)
        self.assertIn('[01] [1-5][0-9]{2}(?: .*|$)', HOSTING_SERVICE)
        self.assertIn("Local Android HTTP origin preflight succeeded:", HOSTING_SERVICE)

    def test_hosting_requests_notification_permission_before_server_start(self):
        activity = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java").read_text(encoding="utf-8")
        self.assertIn("REQUEST_CLOUDFLARE_NOTIFICATIONS", activity)
        self.assertIn('requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}', activity)
        self.assertIn("onCloudflareHostingPermissionResult(grantResults)", activity)

    def test_service_logs_all_startup_stages(self):
        service = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareHostingService.java").read_text(encoding="utf-8")
        self.assertIn("CloudflareHostingService onCreate entered", service)
        self.assertIn("CloudflareHostingService received action:", service)
        self.assertIn("Requested the local ServerService", service)
        self.assertIn("Local Android origin passed an HTTP status-line preflight", service)
        self.assertIn("Starting authenticated Cloudflare WebSocket connector", service)
        self.assertIn('CloudflareLogger.log(this,"Hosting","Hosting startup failed",e)', service)

    def test_encryption_lets_android_keystore_generate_the_iv(self):
        body = method_body(
            TEXT,
            "private static void saveAesGcm(",
            "private static void saveLegacyRsa(",
        )
        self.assertIn("cipher.init(Cipher.ENCRYPT_MODE,key);", body)
        self.assertIn("iv=cipher.getIV();", body)
        self.assertIn("iv==null||iv.length!=GCM_IV_BYTES", body)
        self.assertNotIn("GCMParameterSpec(128,iv)", body)
        self.assertNotIn("new SecureRandom().nextBytes(iv)", body)

    def test_decryption_uses_the_iv_saved_with_the_ciphertext(self):
        body = method_body(
            TEXT,
            "private static Credentials decryptAesGcmEnvelope(",
            "private static synchronized void ensureAesGcmKey(",
        )
        self.assertIn("new GCMParameterSpec(128,iv)", body)
        self.assertIn("cipher.init(Cipher.DECRYPT_MODE,key,", body)

    def test_keystore_key_requires_randomized_encryption(self):
        body = method_body(
            TEXT,
            "private static synchronized void ensureAesGcmKey(",
            "private static void writeCredentialBackup(",
        )
        self.assertIn("setRandomizedEncryptionRequired(true)", body)
        self.assertIn("BLOCK_MODE_GCM", body)
        self.assertIn("ENCRYPTION_PADDING_NONE", body)

    def test_encrypted_credential_readback_is_still_verified(self):
        body = method_body(
            TEXT,
            "private static void saveAesGcm(",
            "private static void saveLegacyRsa(",
        )
        self.assertIn("Credentials restored=load(context)", body)
        self.assertIn("save-and-restore verification", body)

    def test_cloudflare_stop_shuts_down_an_active_local_server(self):
        body = method_body(
            HOSTING_SERVICE,
            "private void stopLocalServerService()",
            "private void createNotificationChannel()",
        )
        self.assertIn("boolean serverWasRunning=ServerService.isRunning();", body)
        self.assertIn('SettingsManager.updateSetting(this,"server_running",false);', body)
        self.assertIn('stopService(new Intent(this,ServerService.class));', body)
        self.assertIn("because Cloudflare hosting stopped", body)
        self.assertNotIn("startedServerServiceForHosting", HOSTING_SERVICE)

    def test_cloudflare_stop_removes_foreground_notification(self):
        self.assertIn("private void removeHostingNotification()", HOSTING_SERVICE)
        self.assertIn("manager.cancel(NOTIFICATION_ID)", HOSTING_SERVICE)
        self.assertIn("stopForeground(STOP_FOREGROUND_REMOVE)", HOSTING_SERVICE)
        action = method_body(HOSTING_SERVICE, "public int onStartCommand(", "private void startHosting()")
        self.assertIn("stopHosting();removeHostingNotification();stopSelf();", action)
        self.assertIn("onDestroy(){stopHosting();removeHostingNotification();super.onDestroy();}", HOSTING_SERVICE)

    def test_cloudflare_success_status_uses_cloudflare_and_website_wording(self):
        activity = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java").read_text(encoding="utf-8")
        self.assertIn('addStatusRow(statusPanel,"Cloudflare & website",websiteStateText)', activity)
        self.assertNotIn('addStatusRow(statusPanel,"Android Origin"', activity)
        self.assertNotIn('addStatusRow(statusPanel,"Android HTTPS"', activity)
        self.assertIn('hostingActionButton.setText("Stop Cloudflare tunnel")', activity)
        self.assertIn('notifyStatus("Cloudflare and website reachable",true)', HOSTING_SERVICE)

    def test_cloudflare_api_token_guide_has_dedicated_activity_and_layout(self):
        activity = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java").read_text(encoding="utf-8")
        guide_activity = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareApiTokenGuideActivity.java").read_text(encoding="utf-8")
        guide_layout = (ROOT / "app/res/layout/activity_cloudflare_api_token_guide.xml").read_text(encoding="utf-8")
        manifest = (ROOT / "app/AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn("CloudflareApiTokenGuideActivity.class", activity)
        self.assertIn("android:name=\"studio.topt.webserver.cloudflare.CloudflareApiTokenGuideActivity\"", manifest)
        self.assertIn("setContentView(R.layout.activity_cloudflare_api_token_guide)", guide_activity)
        for expected in (
            "Start from scratch",
            "Account Settings: Read",
            "Workers Scripts: Read",
            "Workers Scripts: Edit",
            "Zone: Read",
            "Workers Routes: Edit",
            "Global API Key",
            "Copy the token secret immediately",
            "All Zones from an account",
            "All accounts",
            "yourname@gmail.com's Account",
        ):
            self.assertIn(expected, guide_layout)
        self.assertIn("API tokens", guide_layout)
        self.assertNotIn("User settings", guide_layout)
        self.assertNotIn("API credentials", guide_layout)
        self.assertNotIn("User API Tokens page", guide_layout)
        self.assertNotIn("WebServer Android Hosting", guide_layout)
        self.assertIn("such as WebServer API", guide_layout)
        self.assertNotIn("All zones across all accounts", guide_layout)
        self.assertNotIn("Memberships", guide_layout)
        self.assertNotIn("Back to Cloudflare setup", guide_layout)
        self.assertNotIn("tokenGuideDone", guide_activity)
        self.assertIn("openCloudflareTokenPage", guide_activity)
        self.assertIn("scroll.setClipToPadding(true)", guide_activity)
        self.assertNotIn("→", guide_layout)


if __name__ == "__main__":
    unittest.main()
