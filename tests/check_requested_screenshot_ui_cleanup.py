#!/usr/bin/env python3
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
JS = (ROOT / 'res/raw/web_ui_script.js').read_text()
HTML = (ROOT / 'src/studio/topt/webserver/web/WebUiHtml.java').read_text()
CSS = (ROOT / 'src/studio/topt/webserver/web/WebUiCss.java').read_text()

class RequestedScreenshotUiCleanup(unittest.TestCase):
    def test_regular_pdf_preview_uses_same_origin_url_not_blob(self):
        start = JS.index('function renderPdfPreview(')
        end = JS.index('\n    function closePreview()', start)
        block = JS[start:end]
        self.assertIn('frame.src = url;', block)
        self.assertIn("frame.className = 'pdf-frame';", block)
        self.assertNotIn('URL.createObjectURL', block)
        self.assertNotIn('fetch(url', block)

    def test_archive_pdf_entry_uses_direct_archive_entry_url(self):
        start = JS.index('function archiveRenderEntry(')
        end = JS.index('\n    function renderArchivePreview(', start)
        block = JS[start:end]
        self.assertIn("if(kind === 'pdf')", block)
        self.assertIn('pdfFrame.src = archiveOpenUrl(archiveState.entryPath);', block)

    def test_preview_modal_uses_scrollable_full_height_archive_body(self):
        self.assertIn("previewModal.classList.toggle('preview-large'", JS)
        self.assertIn("body.classList.toggle('archive-body'", JS)
        self.assertIn('#previewModal.preview-large .modal-content', CSS)
        self.assertIn('.preview-body.archive-body', CSS)
        self.assertIn('max-height:none; min-height:0; overflow:visible', CSS)

    def test_archive_summary_card_and_apk_feature_tags_are_removed(self):
        self.assertNotIn('archive-hero', JS)
        self.assertNotIn('archive-stat-grid', JS)
        self.assertNotIn('archive-structure-chip', JS)
        self.assertNotIn('archiveStats(', JS)
        # Functional archive filters and content browser remain.
        for text in ['archive-filter-row', 'archive-controls', 'archive-list', 'archiveRenderBreadcrumbs']:
            self.assertIn(text, JS)

    def test_duplicate_local_server_banner_is_removed_but_sidebar_address_remains(self):
        self.assertNotIn('headerServerAddress', HTML)
        self.assertNotIn('headerCopyAddress', HTML)
        self.assertNotIn('header-server-status', CSS)
        self.assertNotIn('headerServerAddress', JS)
        self.assertIn('id=\\"connAddr\\"', HTML)

    def test_no_upload_panel_code_was_targeted_by_screenshot_ui_changes(self):
        # The screenshot cleanup is confined to preview/header/archive rendering.
        # Upload panel, retry/error and transfer code must remain present.
        self.assertIn("$('#uploadPanel')", JS)
        self.assertIn("$('#uploadList')", JS)
        self.assertIn('function startUpload', JS)

if __name__ == '__main__':
    unittest.main(verbosity=2)
