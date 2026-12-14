#!/usr/bin/env python3
"""Host HTML file-manager API: reads stay public, writes require Secure Mode."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
SERVER = (ROOT / "src/studio/topt/webserver/server/ServerHandler.java").read_text()


class HostHtmlWriteAccessTests(unittest.TestCase):
    def test_api_classifier_supports_existing_file_manager_requests(self):
        start = SERVER.index("private static boolean isHostHtmlFileManagerApiRequest(")
        end = SERVER.index("private void serveStaticSite(", start)
        helper = SERVER[start:end]
        for value in ['"GET".equals(method)', 'query.containsKey("json")', 'query.containsKey("info")',
                      'query.containsKey("archive")', '"POST".equals(method)',
                      'application/x-www-form-urlencoded', 'application/json',
                      'application/octet-stream', 'multipart/form-data']:
            self.assertIn(value, helper)

    def test_host_html_reads_are_public_and_mutations_require_session(self):
        start = SERVER.index('if (GlobalVars.hostHtmlEnabled) {')
        end = SERVER.index('if (!authRequired && !method.equals("GET")', start)
        block = SERVER[start:end]
        self.assertIn('isHostHtmlFileManagerApiRequest(method, query, contentType)', block)
        self.assertIn('boolean hostApiWrite = !"GET".equals(method) && !"HEAD".equals(method);', block)
        self.assertIn('if (hostApiWrite && !authRequired)', block)
        self.assertIn('if (hostApiWrite && !authOk)', block)
        self.assertIn('send401Json("Unlock Secure Mode to modify stored files")', block)

    def test_static_site_only_routes_remain_get_head(self):
        start = SERVER.index('private void serveStaticSite(')
        end = SERVER.index('private void serveFileStream(', start)
        body = SERVER[start:end]
        self.assertIn('method.equals("GET")', body)
        self.assertIn('method.equals("HEAD")', body)
        self.assertIn('sendJsonHttpError(405, "Method Not Allowed"', body)
        self.assertIn('Static website reads are intentionally public', body)

    def test_direct_file_and_zip_downloads_preserve_public_link_behavior(self):
        download = SERVER.index('String downloadType = query.get("download");')
        host_html = SERVER.index('if (GlobalVars.hostHtmlEnabled) {', download)
        block = SERVER[download:host_html]
        self.assertIn('"file".equals(downloadType)', block)
        self.assertIn('"zip".equals(downloadType)', block)
        self.assertIn('if ("GET".equals(method) && itemName != null', block)
        self.assertNotIn('authRequired && !authOk', block)

    def test_custom_domains_keep_their_isolated_static_site_behavior(self):
        start = SERVER.index('// Custom domains remain isolated static-site roots.')
        end = SERVER.index('String downloadType = query.get("download");', start)
        self.assertIn('serveStaticSite(domainStorage', SERVER[start:end])


if __name__ == "__main__":
    unittest.main(verbosity=2)
