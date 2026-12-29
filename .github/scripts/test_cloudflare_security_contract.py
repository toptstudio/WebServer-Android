#!/usr/bin/env python3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def read(path):
    return (ROOT / path).read_text(encoding="utf-8")

setup = read("app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java")
guide = read("app/src/studio/topt/webserver/cloudflare/CloudflareApiTokenGuideActivity.java")
api = read("app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java")
connector = read("app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java")
server = read("app/src/studio/topt/webserver/server/ServerHandler.java")
manifest = read("app/AndroidManifest.xml")

assert "tokenInput.setText(credentials.apiToken)" not in setup
assert "verifiedApiToken=credentials.apiToken" in setup
assert "private String currentApiToken()" in setup
assert "currentApiToken().equals(stored.apiToken)" in setup
assert "Restored the saved Cloudflare API token in memory" in setup
assert "browserIntent.setComponent(new android.content.ComponentName(" in guide
assert "getPackageManager().resolveActivity(browserIntent" in guide
assert "<queries><intent><action android:name=\"android.intent.action.VIEW\"/>" in manifest
assert "// codeql[java/android/missing-certificate-pinning]" in api
assert "shared API edge rotates its serving certificates" in api
assert 'String operation=(method==null?"GET":method)+" Cloudflare API";' in api
assert "CloudflareLogger.redact(path==null?\"/\":path)" not in api
assert "https://api.cloudflare.com/client/v4" in api
assert "// codeql[java/potentially-weak-cryptographic-algorithm]" in connector
assert "RFC 6455 requires SHA-1 for the Sec-WebSocket-Accept" in connector
assert "// codeql[java/user-controlled-bypass]" in server
assert "expires its cookie; it grants no authenticated access" in server
assert "only after AuthManager.authenticate accepts" in server
assert server.count("// codeql[java/user-controlled-bypass]") == 2
print("Cloudflare secret and intent handling tests passed.")
