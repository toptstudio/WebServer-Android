#!/usr/bin/env python3
"""Regression checks for the in-page Secure Mode unlock flow.

Secure Mode keeps GET/HEAD browsing public. Only mutations require a valid
one-hour browser session. The browser must never receive a Basic-auth challenge.
"""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
SERVER = (ROOT / "src/studio/topt/webserver/server/ServerHandler.java").read_text()
JS = (ROOT / "res/raw/web_ui_script.js").read_text()
HTML = (ROOT / "src/studio/topt/webserver/web/WebUiHtml.java").read_text()


class AuthRegressionTests(unittest.TestCase):
    def test_browser_authentication_never_emits_basic_auth_challenge(self):
        self.assertNotIn("WWW-Authenticate: Basic realm=", SERVER)
        self.assertIn("private void send401Json(", SERVER)
        self.assertIn("web UI has its own Unlock modal", SERVER)

    def test_file_and_static_reads_remain_public(self):
        self.assertIn("GET/HEAD requests: browsing and reading stay public", SERVER)
        self.assertIn("Static website reads are intentionally public", SERVER)
        self.assertNotIn('if (authRequired && !authOk) { send401(); return; }', SERVER)

    def test_mutating_storage_requests_are_gated_by_configured_credentials_and_session(self):
        self.assertIn('if (authRequired && !authOk) { send401Json("Authentication required"); return; }', SERVER)
        self.assertIn('if (hostApiWrite && !authRequired)', SERVER)
        self.assertIn('if (hostApiWrite && !authOk)', SERVER)
        self.assertIn('boolean hostApiWrite = !"GET".equals(method) && !"HEAD".equals(method);', SERVER)

    def test_direct_file_and_zip_downloads_preserve_public_link_behavior(self):
        start = SERVER.index('String downloadType = query.get("download");')
        end = SERVER.index("//  SERVER-SIDE HASH PREFLIGHT", start)
        block = SERVER[start:end]
        self.assertIn("Intentional product behavior", SERVER[max(0, start - 500):end])
        self.assertNotIn("authRequired && !authOk", block)
        self.assertIn("serveFileDirectly(fullPath)", block)
        self.assertIn("serveFolderAsZip(fullPath)", block)

    def test_xhr_and_fetch_calls_carry_same_origin_credentials(self):
        starts = [m.start() for m in re.finditer(r"new XMLHttpRequest\(\)", JS)]
        self.assertGreater(len(starts), 0)
        for pos in starts:
            self.assertRegex(JS[pos:pos + 200], r"withCredentials\s*=\s*true")
        for match in re.finditer(r"\bfetch\(", JS):
            window = JS[match.start():match.start() + 600]
            self.assertIn("credentials:'same-origin'", window)

    def test_unlock_cookie_is_http_only_and_one_hour(self):
        self.assertIn('Max-Age=3600; HttpOnly; SameSite=Strict', SERVER)
        self.assertIn('SESSION_TTL_MILLIS = 60L * 60L * 1000L', (ROOT / "src/studio/topt/webserver/server/WebAuthSessionManager.java").read_text())
        self.assertIn('"auth-unlock".equals(query.get("action"))', SERVER)
        self.assertIn('"auth-lock".equals(query.get("action"))', SERVER)

    def test_unlock_button_and_login_fields_are_present_and_wired(self):
        self.assertIn('id=\\"unlockBtn\\"', HTML)
        self.assertIn('id=\\"authUsername\\"', HTML)
        self.assertIn('id=\\"authPassword\\"', HTML)
        self.assertIn('unlockBtn.onclick = function(){ openAuthInfo(false); }', JS)
        self.assertIn('unlockSubmit.onclick = submitSecureUnlock', JS)
        self.assertIn('lockBtn.onclick = lockSecureMode', JS)

    def test_write_controls_are_available_when_locked_and_open_unlock_flow(self):
        self.assertIn('var canWrite = state.authRequired && !hostHtmlEnabled;', JS)
        self.assertIn('if(!state.secure){', JS)
        self.assertIn('openAuthInfo(true);', JS)
        self.assertIn('pendingSecureAction = typeof afterUnlock === \'function\' ? afterUnlock : null;', JS)
        self.assertIn('credentials:' + "'same-origin'", JS)

    def test_static_site_writes_stay_read_only(self):
        start = SERVER.index('private void serveStaticSite(')
        end = SERVER.index('private void serveFileStream(', start)
        body = SERVER[start:end]
        self.assertIn('sendJsonHttpError(405, "Method Not Allowed"', body)
        self.assertNotIn('WWW-Authenticate', body)


if __name__ == "__main__":
    unittest.main(verbosity=2)
