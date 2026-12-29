#!/usr/bin/env python3
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
setup = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java").read_text(encoding="utf-8")
guide_activity = (ROOT / "app/src/studio/topt/webserver/cloudflare/CloudflareApiTokenGuideActivity.java").read_text(encoding="utf-8")
guide_xml = (ROOT / "app/res/layout/activity_cloudflare_api_token_guide.xml").read_text(encoding="utf-8")

ET.fromstring(guide_xml)
assert 'button("Create API token"' not in setup
assert "createTokenButton" not in setup
assert "openCloudflareApiTokenPage" not in setup
assert "API token setup guide" in setup
assert "Need help choosing the right permissions?" not in setup
assert "step-by-step Cloudflare API token" not in setup
assert "Folow these steps to create a token." in guide_xml
assert "Follow these steps to create a token for WebServer Android." not in guide_xml
assert "choose API tokens. This takes you to the API Tokens page." in guide_xml
assert "User settings" not in guide_xml
assert "API credentials" not in guide_xml
assert "User API Tokens page" not in guide_xml
assert "This button opens the Cloudflare API Tokens page directly." not in guide_xml
assert "such as WebServer API" in guide_xml
assert "WebServer Android Hosting" not in guide_xml
assert "With Host HTML OFF" not in setup
assert 'Start hosting' in setup
assert 'Deployment is automatic' in setup
assert 'when needed.' in setup
assert "scroll.setClipToPadding(true)" in setup
assert "WindowInsets.Type.systemBars()" in setup
assert "WindowInsets.Type.displayCutout()" in setup
assert "tokenGuideBack" in guide_activity and "openCloudflareTokenPage" in guide_activity
assert "tokenGuideDone" not in guide_activity
assert "Back to Cloudflare setup" not in guide_xml
assert "Create API token" in guide_xml
assert "Account Settings: Read" in guide_xml
assert "Workers Scripts: Read" in guide_xml
assert "Workers Scripts: Edit" in guide_xml
assert "Zone: Read" in guide_xml
assert "Workers Routes: Edit" in guide_xml
assert "All accounts" in guide_xml
assert "All Zones from an account" in guide_xml
assert "yourname@gmail.com's Account" in guide_xml
assert "Specific zone" in guide_xml
assert "Memberships" not in guide_xml
assert "→" not in guide_xml
assert "->" not in guide_xml
assert 'android:clipToPadding="true"' in guide_xml
assert guide_xml.index("1. Open API Tokens") < guide_xml.index('android:text="Create API token"') < guide_xml.index("2. Start creating your token")
print("Cloudflare guide and edge-to-edge UI contract checks passed.")
