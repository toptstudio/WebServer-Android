#!/usr/bin/env python3
from pathlib import Path
import unittest
ROOT=Path(__file__).resolve().parents[1]
JS=(ROOT/'res/raw/web_ui_script.js').read_text()
HTML=(ROOT/'src/studio/topt/webserver/web/WebUiHtml.java').read_text()
CSS=(ROOT/'src/studio/topt/webserver/web/WebUiCss.java').read_text()
SERVER=(ROOT/'src/studio/topt/webserver/server/ServerHandler.java').read_text()
class WebArchiveUiTests(unittest.TestCase):
    def test_zip_and_apk_keep_separate_archive_detection(self):
        self.assertIn("isApk: ['apk','aab','apks','apkm','xapk']", JS)
        self.assertIn('archiveApkCategory', JS)
    def test_archive_search_filters_and_sort_are_present(self):
        for value in ['Search archive contents', 'Manifest', 'DEX', 'Resources', 'Libraries', 'Sort archive entries']:
            self.assertIn(value, JS)
    def test_apk_binary_components_are_not_rendered_as_plain_text(self):
        self.assertIn('Compiled Android manifest', JS)
        self.assertIn('Dalvik executable (DEX)', JS)
        self.assertIn('Compiled Android resources', JS)
    def test_duplicate_local_server_banner_is_removed_and_sidebar_is_preserved(self):
        self.assertNotIn('headerServerAddress', HTML)
        self.assertNotIn('headerCopyAddress', HTML)
        self.assertIn('id=\\"connAddr\\"', HTML)
    def test_archive_compressed_size_is_additive_metadata(self):
        self.assertGreaterEqual(SERVER.count('obj.put("compressedSize"'), 2)
if __name__=='__main__': unittest.main(verbosity=2)
