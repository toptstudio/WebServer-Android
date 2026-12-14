#!/usr/bin/env python3
"""Regression checks for one-hour in-page Secure Mode and read-only .deb browsing."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
SERVER = (ROOT / 'src/studio/topt/webserver/server/ServerHandler.java').read_text()
AUTH = (ROOT / 'src/studio/topt/webserver/server/AuthManager.java').read_text()
SESSIONS = (ROOT / 'src/studio/topt/webserver/server/WebAuthSessionManager.java').read_text()
DEB = (ROOT / 'src/studio/topt/webserver/server/DebArchiveReader.java').read_text()
JS = (ROOT / 'res/raw/web_ui_script.js').read_text()
HTML = (ROOT / 'src/studio/topt/webserver/web/WebUiHtml.java').read_text()
MIME = (ROOT / 'src/studio/topt/webserver/server/MimeMap.java').read_text()

class SecureModeAndDebViewerTests(unittest.TestCase):
    def test_get_and_head_reads_remain_public_when_secure_mode_is_locked(self):
        self.assertIn('GET/HEAD requests: browsing and reading stay public', SERVER)
        self.assertNotIn('if (authRequired && !authOk) { send401(); return; }', SERVER)
        self.assertIn('serveStaticSite(domainStorage, requestedPath, method, rangeHeader, authRequired, authOk)', SERVER)

    def test_mutations_require_a_valid_unlock_session(self):
        self.assertIn('if (authRequired && !authOk) { send401Json("Authentication required"); return; }', SERVER)
        self.assertIn('if (hostApiWrite && !authOk)', SERVER)
        self.assertIn('boolean hostApiWrite = !"GET".equals(method) && !"HEAD".equals(method);', SERVER)
        self.assertIn('constantTimeEquals(creds[0]', AUTH)

    def test_unlock_creates_http_only_one_hour_cookie_and_lock_revokes_it(self):
        self.assertIn('SESSION_TTL_MILLIS = 60L * 60L * 1000L', SESSIONS)
        self.assertIn('Max-Age=3600; HttpOnly; SameSite=Strict', SERVER)
        self.assertIn('WebAuthSessionManager.createSession()', SERVER)
        self.assertIn('WebAuthSessionManager.revoke(browserSessionToken)', SERVER)
        self.assertIn("fetch((state.cwd || '/') + '?action=auth-unlock'", JS)
        self.assertIn("fetch((state.cwd || '/') + '?action=auth-lock'", JS)

    def test_unlock_is_an_in_page_modal_not_a_native_basic_auth_prompt(self):
        self.assertIn('id=\\"unlockBtn\\"', HTML)
        self.assertIn('id=\\"authUsername\\"', HTML)
        self.assertIn('id=\\"authPassword\\"', HTML)
        self.assertIn('unlockSubmit.onclick = submitSecureUnlock', JS)
        self.assertIn('openAuthInfo(true)', JS)
        self.assertNotIn('WWW-Authenticate: Basic realm=', SERVER)

    def test_deb_is_routed_to_read_only_archive_viewer(self):
        self.assertIn("deb:['deb']", JS)
        self.assertIn("archiveExt === 'deb'", JS)
        self.assertIn('isDeb: isDebPackage', JS)
        self.assertIn("var isArchivePreview = kind === 'zip' || kind === 'apk' || kind === 'deb';", JS)
        self.assertIn('canWrite: !isDebPackage && state.authRequired && !hostHtmlEnabled', JS)
        self.assertIn('sendJsonDebArchive(storage, relPath)', SERVER)
        self.assertIn('sendJsonDebArchiveEntry(storage, archivePath, entryName, download, rangeHeader, headOnly)', SERVER)
        self.assertIn('application/vnd.debian.binary-package', MIME)

    def test_deb_reader_checks_ar_and_safe_tar_paths(self):
        self.assertIn("new byte[]{'!','<','a','r','c','h','>','\\n'}", DEB)
        self.assertIn('new GZIPInputStream', DEB)
        self.assertIn('readTarEntries', DEB)
        self.assertIn('safeName', DEB)
        self.assertIn('MAX_TAR_CACHE_BYTES', DEB)

if __name__ == '__main__':
    unittest.main(verbosity=2)
