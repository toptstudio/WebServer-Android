from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JS = (ROOT / 'res/raw/web_ui_script.js').read_text()
CSS = (ROOT / 'src/studio/topt/webserver/web/WebUiCss.java').read_text()
SERVER = (ROOT / 'src/studio/topt/webserver/server/ServerHandler.java').read_text()
RANGE = (ROOT / 'src/studio/topt/webserver/server/RangeHelper.java').read_text()
STORAGE = (ROOT / 'src/studio/topt/webserver/storage/StorageHelper.java').read_text()

class Screenshot2ApprovedRefinements(unittest.TestCase):
    def test_archive_list_uses_compact_height_and_entry_uses_full_height(self):
        self.assertIn("classList.add('archive-list-mode')", JS)
        self.assertIn("classList.toggle('archive-entry-mode', !binaryInfo)", JS)
        self.assertIn('#previewModal.archive-list-mode .modal-content { height:auto', CSS)
        self.assertIn('#previewModal.archive-entry-mode .modal-content { height:min', CSS)

    def test_archive_filters_use_neutral_selected_state(self):
        self.assertIn('.archive-filter.active { border-color:hsl(var(--foreground)', CSS)
        self.assertIn('box-shadow:none', CSS[CSS.index('.archive-filter.active'):CSS.index('.archive-filter:focus-visible')])

    def test_archive_entry_title_and_back_control_are_separated(self):
        self.assertIn("back.className = 'archive-back-btn'", JS)
        self.assertIn("title.className = 'archive-entry-title'", JS)
        self.assertIn('.archive-entry-toolbar { display:grid; grid-template-columns:auto minmax(0,1fr)', CSS)

    def test_text_preview_is_top_aligned_and_scrollable(self):
        self.assertIn("body.classList.add('text-preview-body')", JS)
        self.assertIn('.preview-body.text-preview-body { display:block; overflow:auto', CSS)

    def test_pdf_archive_entry_supports_cached_byte_ranges_and_inline_mime(self):
        self.assertIn('rangeHeader, "HEAD".equals(method)', SERVER)
        self.assertIn('materializeArchivePdfEntry', SERVER)
        self.assertIn('HTTP/1.1 206 Partial Content', SERVER)
        self.assertIn('Content-Range: bytes ', SERVER)
        self.assertIn('String responseMime = getMimeType(entryName);', SERVER)
        self.assertIn('header.append("Content-Type: ").append(responseMime)', SERVER)
        self.assertIn('Content-Disposition: ").append(download ? "attachment" : "inline")', SERVER)

    def test_pdf_direct_response_allows_chrome_embedded_viewer_and_ranges(self):
        self.assertIn("frame-src 'self' blob: data: chrome-extension:", SERVER)
        self.assertIn("object-src 'self' blob: data: chrome-extension:", SERVER)
        self.assertIn('"application/pdf".equals(mime)', SERVER)
        self.assertIn('Content-Disposition: inline', RANGE)
        self.assertIn('Failed to seek to requested byte range', RANGE)

    def test_saf_cache_invalidation_uses_archive_metadata(self):
        self.assertIn('public long lastModified(String relativePath)', STORAGE)
        self.assertIn('long archiveSize = storage.length(archivePath)', SERVER)
        self.assertIn('long archiveModified = storage.lastModified(archivePath)', SERVER)

    def test_protected_upload_identity_and_handlers_are_not_mentioned_in_ui_patch(self):
        self.assertNotIn('UUID.randomUUID', SERVER)

if __name__ == '__main__':
    unittest.main(verbosity=2)
