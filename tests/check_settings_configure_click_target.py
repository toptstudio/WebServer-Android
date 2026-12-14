#!/usr/bin/env python3
"""Regression check: only the Configure control opens Settings."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
MAIN_XML = ROOT / "res/layout/main.xml"
MAIN_JAVA = ROOT / "src/studio/topt/webserver/ui/MainActivity.java"
ANDROID = "{http://schemas.android.com/apk/res/android}"

layout = ET.parse(MAIN_XML).getroot()
card = next((node for node in layout.iter()
             if node.attrib.get(ANDROID + "id") == "@+id/settingsEntryCard"), None)
assert card is not None, "Settings entry card was not found in main.xml"
assert card.attrib.get(ANDROID + "clickable") != "true", "Settings card must not be clickable"
assert card.attrib.get(ANDROID + "focusable") != "true", "Settings card must not be focusable as a button"
assert ANDROID + "foreground" not in card.attrib, "Settings card must not have a card-wide pressed/ripple foreground"

configure = next((node for node in card.iter()
                  if node.attrib.get(ANDROID + "id") == "@+id/settingsConfigureButton"), None)
assert configure is not None, "Dedicated Configure control was not found"
assert configure.attrib.get(ANDROID + "clickable") == "true", "Configure control must be clickable"
assert configure.attrib.get(ANDROID + "focusable") == "true", "Configure control must be keyboard/accessibility focusable"
assert configure.attrib.get(ANDROID + "contentDescription") == "Configure settings and preferences", \
    "Configure control needs an accessible description"

java = MAIN_JAVA.read_text(encoding="utf-8")
assert "findViewById(R.id.settingsConfigureButton)" in java, \
    "MainActivity must attach the Settings action to the Configure control"
assert re.search(
    r"settingsConfigureButton\.setOnClickListener\(v\s*->\s*\n\s*startActivity\(new Intent\(MainActivity\.this, SettingsActivity\.class\)\)\);",
    java,
), "Configure control must open Settings"
assert "settingsEntry.setOnClickListener" not in java, \
    "No Settings navigation listener may be attached to the parent card"

print("PASS: only Configure is clickable and opens Settings")
