#!/usr/bin/env python3
"""Only the ON/OFF badges should toggle Host HTML, HTTPS and High Speed Mode."""
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
LAYOUT = ROOT / "res/layout/activity_settings.xml"
JAVA = ROOT / "src/studio/topt/webserver/ui/SettingsActivity.java"
ANDROID = "{http://schemas.android.com/apk/res/android}"

layout = ET.parse(LAYOUT).getroot()
java = JAVA.read_text(encoding="utf-8")

for row_id, badge_id in (
    ("settingsHostHtmlRow", "settingsHostHtmlState"),
    ("settingsHttpsRow", "settingsHttpsState"),
    ("settingsHighSpeedRow", "settingsHighSpeedState"),
):
    row = next((v for v in layout.iter() if v.attrib.get(ANDROID + "id") == f"@+id/{row_id}"), None)
    badge = next((v for v in layout.iter() if v.attrib.get(ANDROID + "id") == f"@+id/{badge_id}"), None)
    assert row is not None, f"Missing {row_id}"
    assert badge is not None, f"Missing {badge_id}"
    assert row.attrib.get(ANDROID + "clickable") == "false", f"{row_id} must be informational"
    assert row.attrib.get(ANDROID + "focusable") == "false", f"{row_id} must not be a button target"
    assert badge.attrib.get(ANDROID + "clickable") == "true", f"{badge_id} must be clickable"
    assert badge.attrib.get(ANDROID + "focusable") == "true", f"{badge_id} must be accessible"

assert "state.setOnClickListener(v ->" in java, "Toggle listener must be attached to the ON/OFF badge"
assert "row.setOnClickListener(v ->" not in java, "Preference row must not toggle settings"
assert 'bindPreferenceRow(hostHtmlRow, hostHtmlState, "host_html")' in java
assert 'bindPreferenceRow(httpsRow, httpsState, "https_enabled")' in java
assert 'bindPreferenceRow(highSpeedRow, highSpeedState, "high_speed")' in java
print("PASS: only the Host HTML, HTTPS and High Speed Mode ON/OFF badges are action targets")
